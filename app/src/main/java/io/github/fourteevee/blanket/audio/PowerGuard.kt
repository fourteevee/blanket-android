// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket.audio

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.fourteevee.blanket.R
import io.github.fourteevee.blanket.data.Store
import io.github.fourteevee.blanket.ui.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Power saving mode: stops playback when the battery drops to the user's
 * threshold (while not charging), and optionally when Android's own Battery
 * Saver turns on.
 *
 * It only listens while something is playing.
 */
class PowerGuard(
    private val context: Context,
    private val store: Store,
    private val engine: MixEngine,
) {
    data class Battery(val percent: Int, val charging: Boolean)

    private val _battery = MutableStateFlow(readBattery())
    val battery: StateFlow<Battery> = _battery.asStateFlow()

    /**
     * False after the guard fired, or when the user started playback while
     * already below the threshold: it re-arms once the battery is charged
     * above the threshold, so it never fights the user.
     */
    private var armed = true
    private var registered = false
    private val power = context.getSystemService(PowerManager::class.java)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> onBattery(parse(intent))
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> onPowerSaveChanged()
            }
        }
    }

    fun readBattery(): Battery {
        val sticky = ContextCompat.registerReceiver(
            context, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        return sticky?.let(::parse) ?: Battery(100, true)
    }

    fun refresh() {
        _battery.value = readBattery()
    }

    private fun parse(intent: Intent): Battery {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level < 0 || scale <= 0) 100 else level * 100 / scale
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        return Battery(pct, plugged)
    }

    /** Called when the user starts playback. */
    fun onUserPlay() {
        val s = store.state.value
        val b = readBattery().also { _battery.value = it }
        armed = !(s.batterySaver && !b.charging && b.percent <= s.batteryThreshold)
        if (!armed) {
            // Do not silently refuse; tell the user what will happen.
            engine.post("Battery is at ${b.percent}%. Power saving mode will stop playback again once it has charged above ${s.batteryThreshold}%.")
        }
    }

    fun setActive(active: Boolean) {
        if (active && !registered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            registered = true
        } else if (!active && registered) {
            context.unregisterReceiver(receiver)
            registered = false
        }
    }

    private fun onBattery(b: Battery) {
        _battery.value = b
        val s = store.state.value
        if (b.charging || b.percent > s.batteryThreshold) {
            armed = true
            return
        }
        if (s.batterySaver && armed && engine.playing.value) {
            armed = false
            stop("Battery at ${b.percent}%", "Power saving mode stopped playback at ${s.batteryThreshold}% battery.")
        }
    }

    private fun onPowerSaveChanged() {
        if (store.state.value.stopOnSystemSaver && power.isPowerSaveMode && engine.playing.value) {
            stop("Battery Saver turned on", "Playback stopped because Android's Battery Saver turned on.")
        }
    }

    private fun stop(title: String, text: String) {
        engine.setPlaying(false, text)
        notify(title, text)
    }

    private fun notify(title: String, text: String) {
        val nm = NotificationManagerCompat.from(context)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Power saving", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown when power saving mode stops playback"
            }
        )
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIFICATION_ID, n)
    }

    private companion object {
        const val CHANNEL = "power"
        const val NOTIFICATION_ID = 2
    }
}
