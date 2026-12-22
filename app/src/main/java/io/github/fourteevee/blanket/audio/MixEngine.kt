// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import io.github.fourteevee.blanket.data.AppState
import io.github.fourteevee.blanket.data.Catalog
import io.github.fourteevee.blanket.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Mixes every active sound. Each playing sound is its own looping ExoPlayer;
 * players exist only while playback is on, so a paused app holds no decoders,
 * audio tracks or wake locks.
 *
 * All methods must be called on the main thread.
 */
class MixEngine(
    private val context: Context,
    private val store: Store,
    scope: CoroutineScope,
) {
    private class Slot(val uri: String, val player: ExoPlayer)

    private val main = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val slots = mutableMapOf<String, Slot>()
    private val failed = mutableSetOf<String>() // uris that could not be played

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    /** Elapsed-realtime deadline of the sleep timer, or null. */
    private val _sleepAt = MutableStateFlow<Long?>(null)
    val sleepAt: StateFlow<Long?> = _sleepAt.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    // Gain multipliers on top of the user's volumes.
    private var duck = 1f
    private var fade = 1f

    val powerGuard = PowerGuard(context, store, this)

    init {
        scope.launch {
            combine(store.state, _playing) { s, p -> s to p }.collect { (s, p) ->
                reconcile(s, p)
                notifyListeners()
            }
        }
    }

    /** Show a short message in the app (snackbar). */
    fun post(message: String) {
        _messages.tryEmit(message)
    }

    fun addListener(l: () -> Unit) = listeners.add(l)
    fun removeListener(l: () -> Unit) = listeners.remove(l)
    private fun notifyListeners() = listeners.forEach { it() }

    /** Human-readable list of what is playing, for the media notification. */
    fun summary(): String {
        val s = store.state.value
        val names = Catalog.soundTypes(s)
            .filter { s.soundState(it.id).let { st -> st.active && st.volume > 0f } }
            .map { it.name }
        return when {
            names.isEmpty() -> "No sounds selected"
            names.size <= 3 -> names.joinToString(" · ")
            else -> names.take(3).joinToString(" · ") + " +${names.size - 3}"
        }
    }

    fun presetName(): String = store.state.value.activePreset.name

    fun toggle() = setPlaying(!_playing.value)

    fun setPlaying(play: Boolean, reason: String? = null) {
        if (play == _playing.value) return
        if (play) {
            if (!requestFocus()) {
                _messages.tryEmit("Another app is holding audio focus")
                return
            }
            powerGuard.onUserPlay()
            registerNoisy()
            startService()
        } else {
            abandonFocus()
            unregisterNoisy()
            cancelSleepTimer()
            fade = 1f
        }
        _playing.value = play
        powerGuard.setActive(play)
        reason?.let { _messages.tryEmit(it) }
    }

    private fun startService() {
        try {
            context.startService(Intent(context, PlaybackService::class.java))
        } catch (e: IllegalStateException) {
            // Started from the background; the media session will start it.
            Log.w(TAG, "Could not start playback service", e)
        }
    }

    private fun reconcile(s: AppState, playing: Boolean) {
        val wanted = mutableMapOf<String, Pair<String, Float>>() // typeId -> uri, gain
        if (playing) {
            val master = s.masterVolume * s.masterVolume
            for (type in Catalog.soundTypes(s)) {
                val st = s.soundState(type.id)
                if (!st.active || st.volume <= 0f) continue
                val variant = type.resolve(st.variant) ?: continue
                if (variant.uri in failed) continue
                wanted[type.id] = variant.uri to st.volume * st.volume * master
            }
        }
        // Drop players that are no longer wanted or whose loop changed.
        val it = slots.entries.iterator()
        while (it.hasNext()) {
            val (id, slot) = it.next()
            if (wanted[id]?.first != slot.uri) {
                slot.player.release()
                it.remove()
            }
        }
        for ((id, pair) in wanted) {
            val (uri, gain) = pair
            val slot = slots.getOrPut(id) { Slot(uri, createPlayer(uri)) }
            slot.player.volume = (gain * duck * fade).coerceIn(0f, 1f)
            slot.player.playWhenReady = true
        }
    }

    private fun createPlayer(uri: String): ExoPlayer {
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        return ExoPlayer.Builder(context)
            // Focus is handled once for the whole mix, not per sound.
            .setAudioAttributes(attrs, false)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setHandleAudioBecomingNoisy(false)
            .build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(MediaItem.fromUri(uri))
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        Log.w(TAG, "Playback failed for $uri", error)
                        failed += uri
                        _messages.tryEmit("Could not play a sound file; it may have been moved or deleted")
                        reconcile(store.state.value, _playing.value)
                    }
                })
                prepare()
            }
    }

    private fun applyGains() = reconcile(store.state.value, _playing.value)

    /** Lets a sound retry after the user picked a new file or loop. */
    fun clearFailures() {
        failed.clear()
        applyGains()
    }

    // ---- Sleep timer ----------------------------------------------------

    private val fadeSteps = 30
    private val fadeMillis = 15_000L
    private val sleepRunnable = object : Runnable {
        var step = 0
        override fun run() {
            step++
            fade = 1f - step.toFloat() / fadeSteps
            if (step >= fadeSteps) {
                step = 0
                setPlaying(false, "Sleep timer finished")
            } else {
                applyGains()
                main.postDelayed(this, fadeMillis / fadeSteps)
            }
        }
    }

    fun setSleepTimer(minutes: Int) {
        cancelSleepTimer()
        val delay = minutes * 60_000L
        _sleepAt.value = SystemClock.elapsedRealtime() + delay
        // Start fading out shortly before the deadline.
        main.postDelayed(sleepRunnable, (delay - fadeMillis).coerceAtLeast(0))
        if (!_playing.value) setPlaying(true)
        notifyListeners()
    }

    fun cancelSleepTimer() {
        main.removeCallbacks(sleepRunnable)
        sleepRunnable.step = 0
        if (fade != 1f) {
            fade = 1f
            applyGains()
        }
        _sleepAt.value = null
    }

    // ---- Audio focus ----------------------------------------------------

    private var focusRequest: AudioFocusRequest? = null
    private var resumeOnGain = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnGain = false
                setPlaying(false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                // Set first so setPlaying keeps the focus request alive.
                resumeOnGain = _playing.value
                setPlaying(false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                duck = 0.3f
                applyGains()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                duck = 1f
                applyGains()
                if (resumeOnGain) {
                    resumeOnGain = false
                    setPlaying(true)
                }
            }
        }
    }

    private fun requestFocus(): Boolean {
        if (store.state.value.mixWithOthers) return true
        val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setWillPauseWhenDucked(false)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(focusListener, main)
            .build().also { focusRequest = it }
        return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        // A transient loss keeps the request so focus can come back to us.
        if (resumeOnGain) return
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        duck = 1f
    }

    // ---- Headphones unplugged --------------------------------------------

    private var noisyRegistered = false
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && store.state.value.pauseOnNoisy) {
                setPlaying(false, "Paused: headphones disconnected")
            }
        }
    }

    private fun registerNoisy() {
        if (noisyRegistered) return
        ContextCompat.registerReceiver(
            context, noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        noisyRegistered = true
    }

    private fun unregisterNoisy() {
        if (!noisyRegistered) return
        context.unregisterReceiver(noisyReceiver)
        noisyRegistered = false
    }

    private companion object {
        const val TAG = "BlanketMix"
    }
}
