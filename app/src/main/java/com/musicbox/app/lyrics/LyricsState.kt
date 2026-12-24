package com.musicbox.app.lyrics

import com.musicbox.app.data.TrackLyrics

sealed interface LyricsContent {
    data object Searching : LyricsContent

    /** The search has not been possible yet, usually for lack of connection. */
    data object Unavailable : LyricsContent
    data object NotFound : LyricsContent
    data object Instrumental : LyricsContent
    data class Plain(val text: String) : LyricsContent
    data class Synced(val lines: List<LyricLine>) : LyricsContent
}

/** Lyrics of the current track, ready to show. */
data class LyricsState(
    val trackId: String? = null,
    val content: LyricsContent = LyricsContent.Unavailable,
    val offsetMs: Long = 0L,
) {
    companion object {
        fun of(trackId: String, stored: TrackLyrics?, searching: Boolean): LyricsState {
            val lines = stored?.synced?.let(LrcParser::parse).orEmpty()
            val content = when {
                lines.any { it.text.isNotEmpty() } -> LyricsContent.Synced(lines)
                stored?.plain != null -> LyricsContent.Plain(stored.plain)
                stored?.instrumental == true -> LyricsContent.Instrumental
                searching -> LyricsContent.Searching
                stored != null -> LyricsContent.NotFound
                else -> LyricsContent.Unavailable
            }
            return LyricsState(trackId, content, stored?.offsetMs ?: 0L)
        }
    }
}
