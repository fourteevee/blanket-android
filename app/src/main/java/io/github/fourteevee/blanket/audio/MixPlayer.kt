// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket.audio

import android.os.Looper
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * A facade that presents the whole mix as a single "track" to the media
 * session, so the system notification, lock screen, headset buttons and
 * Bluetooth controls can play/pause Blanket.
 */
@UnstableApi
class MixPlayer(private val engine: MixEngine) : SimpleBasePlayer(Looper.getMainLooper()) {

    private val listener: () -> Unit = { invalidateState() }

    init {
        engine.addListener(listener)
    }

    override fun getState(): State {
        val metadata = MediaMetadata.Builder()
            .setTitle(engine.presetName())
            .setArtist(engine.summary())
            .setDisplayTitle(engine.presetName())
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .build()
        val item = MediaItemData.Builder("blanket-mix")
            .setMediaMetadata(metadata)
            .setIsSeekable(false)
            .build()
        val commands = Player.Commands.Builder()
            .addAll(
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_STOP,
                Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                Player.COMMAND_GET_METADATA,
                Player.COMMAND_GET_TIMELINE,
            )
            .build()
        return State.Builder()
            .setAvailableCommands(commands)
            .setPlaylist(listOf(item))
            .setCurrentMediaItemIndex(0)
            .setPlaybackState(Player.STATE_READY)
            .setPlayWhenReady(engine.playing.value, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        engine.setPlaying(playWhenReady)
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        engine.setPlaying(false)
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> {
        engine.removeListener(listener)
        return Futures.immediateVoidFuture()
    }
}
