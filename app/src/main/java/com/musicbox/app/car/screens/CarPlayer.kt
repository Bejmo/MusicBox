package com.musicbox.app.car.screens

import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import com.musicbox.app.player.LocalAudioPlayer
import com.musicbox.app.player.SessionPlayer

/**
 * The player as the car screens see it. With [lyrics], the verses take the place of the title and the
 * artist, which go in the cover.
 */
@OptIn(UnstableApi::class)
internal class CarPlayer(playback: LocalAudioPlayer) : SessionPlayer(playback) {
    var lyrics: CarLyrics? = null
        set(value) {
            field = value
            invalidateState()
        }

    override fun getState(): State {
        val state = super.getState()
        val shown = lyrics ?: return state
        if (state.timeline.isEmpty) return state
        val item = state.timeline.getWindow(state.currentMediaItemIndex.coerceAtLeast(0), Timeline.Window()).mediaItem
        // The next song may already sound while its lyrics load.
        if (item.mediaId != shown.trackId) return state
        val metadata = state.currentMetadata.buildUpon()
            .setDisplayTitle(shown.verse.current)
            .setSubtitle(shown.verse.next)
            .setArtworkUri(null)
            .setArtworkData(shown.card, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            .build()
        return state.buildUpon().setPlaylist(state.timeline, state.currentTracks, metadata).build()
    }
}
