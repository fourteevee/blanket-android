// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket.audio

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import io.github.fourteevee.blanket.BlanketApp
import io.github.fourteevee.blanket.R
import io.github.fourteevee.blanket.ui.MainActivity

/**
 * Keeps Blanket playing in the background. Media3 promotes this service to
 * the foreground (with a media notification) whenever the mix is playing.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val engine = (application as BlanketApp).engine
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_notification)
            }
        )
        session = MediaSession.Builder(this, MixPlayer(engine))
            .setSessionActivity(open)
            .build()
            // The app drives the engine directly rather than through a
            // MediaController, so register the session ourselves; this is
            // what lets Media3 post the notification and go foreground.
            .also { addSession(it) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing after the app is swiped away; otherwise go.
        val player = session?.player
        if (player == null || !player.playWhenReady) stopSelf()
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
