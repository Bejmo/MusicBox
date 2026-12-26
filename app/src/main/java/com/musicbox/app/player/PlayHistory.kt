package com.musicbox.app.player

import com.musicbox.app.data.MusicLibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Remembers the songs that are listened to, not the ones that are only skipped through. */
class PlayHistory(private val repository: MusicLibraryRepository, private val scope: CoroutineScope) {
    fun follow(playback: Flow<PlaybackState>) {
        scope.launch {
            playback.map { state -> state.track?.id?.takeIf { state.isPlaying } }.distinctUntilChanged().collectLatest { trackId ->
                if (trackId == null) return@collectLatest
                delay(LISTENED_MS)
                repository.recordPlay(trackId)
            }
        }
    }

    private companion object {
        const val LISTENED_MS = 10_000L
    }
}
