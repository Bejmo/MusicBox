package com.musicbox.app.player

import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * The player as notification, headsets and car see it: next and previous are always available and
 * follow the app's own rules, not the two items ExoPlayer holds.
 */
@UnstableApi
internal open class SessionPlayer(private val playback: LocalAudioPlayer) :
    ForwardingSimpleBasePlayer(playback.mediaSessionPlayer()) {

    init {
        playback.followSessionPlayer(::setPlayer)
    }

    override fun getState(): State {
        val state = super.getState()
        val commands = state.availableCommands.buildUpon()
            .addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS)
            // The second item is only a preload: nobody may see it, skip to it or change the items, the
            // repeat mode or the shuffle mode past the app's own rules. Limited here and not per
            // controller, because Android would publish it as a queue until the first song plays.
            .removeAll(
                Player.COMMAND_GET_TIMELINE,
                Player.COMMAND_CHANGE_MEDIA_ITEMS,
                Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SET_REPEAT_MODE,
                Player.COMMAND_SET_SHUFFLE_MODE,
            )
            .build()
        // The volume only moves within a transition, which is nobody else's business.
        return state.buildUpon().setAvailableCommands(commands).setVolume(1f).build()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT -> playback.skipToNext()
            Player.COMMAND_SEEK_TO_PREVIOUS -> playback.skipToPrevious()
            else -> return super.handleSeek(mediaItemIndex, positionMs, seekCommand)
        }
        return Futures.immediateVoidFuture()
    }
}
