package com.musicbox.app.lyrics

import com.musicbox.app.data.TrackLyrics

sealed interface LyricsContent {
    data object Searching : LyricsContent

    /** The search has not been possible yet, usually for lack of connection. */
    data object Unavailable : LyricsContent
    data object NotFound : LyricsContent
    data object Instrumental : LyricsContent
    data class Synced(val lines: List<LyricLine>) : LyricsContent
}

/** Lyrics of the current track, ready to show. */
data class LyricsState(
    val trackId: String? = null,
    val content: LyricsContent = LyricsContent.Unavailable,
    val offsetMs: Long = 0L,
    /** Whether the offset is its own, not the one in the settings. */
    val adjusted: Boolean = false,
) {
    companion object {
        fun of(trackId: String, stored: TrackLyrics?, searching: Boolean, defaultOffsetMs: Long): LyricsState {
            val lines = stored?.synced?.let(LrcParser::parse).orEmpty()
            val content = when {
                lines.any { it.text.isNotEmpty() } -> LyricsContent.Synced(lines)
                stored?.instrumental == true -> LyricsContent.Instrumental
                searching -> LyricsContent.Searching
                stored != null -> LyricsContent.NotFound
                else -> LyricsContent.Unavailable
            }
            return LyricsState(trackId, content, stored?.offsetMs ?: defaultOffsetMs, adjusted = stored?.offsetMs != null)
        }
    }
}
