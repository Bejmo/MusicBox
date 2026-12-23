package com.musicbox.app.player

import com.musicbox.app.data.MusicTrack

/** In-order navigation through a playback source (library, favorites or playlist). */
internal object SourceOrder {
    fun next(source: List<MusicTrack>, anchorId: String?, repeatAll: Boolean): MusicTrack? {
        val anchorIndex = source.indexOfFirst { it.id == anchorId }
        return source.getOrNull((anchorIndex + 1).coerceAtLeast(0))
            ?: if (repeatAll) source.firstOrNull() else null
    }

    fun previous(source: List<MusicTrack>, trackId: String?, repeatAll: Boolean): MusicTrack? {
        val index = source.indexOfFirst { it.id == trackId }
        return when {
            index > 0 -> source[index - 1]
            index == 0 && repeatAll -> source.lastOrNull()
            else -> null
        }
    }
}
