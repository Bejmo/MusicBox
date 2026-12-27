package com.musicbox.app.spotify

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.lyrics.LyricsMatcher
import com.musicbox.app.lyrics.LyricsQuery
import com.musicbox.app.playlistfile.LibraryMatcher
import com.musicbox.app.playlistfile.ListedSong
import com.musicbox.app.youtube.YouTubeResult
import com.musicbox.app.youtube.durationMs
import kotlin.math.abs

/** Tells which song is the one of Spotify. When in doubt it is none: a wrong one would go unnoticed. */
object SpotifyMatcher {
    private const val SAME_TITLE_MS = 5_000L

    /** One title may only contain the other, so the length has to be closer. */
    private const val SIMILAR_TITLE_MS = 3_000L

    /** The song of the library may come from a video, which often lasts a little longer. */
    private const val LIBRARY_MS = 10_000L

    /** "Song - Remastered 2011" or "Song - 2011 Remaster": YouTube Music does not always tell them apart. */
    private val REMASTER = Regex("""\s+-\s+[^-]*\bremaster(?:ed|izado)?\b[^-]*$""", RegexOption.IGNORE_CASE)

    fun searchText(song: SpotifySong): String = "${title(song)} ${song.artist}".trim()

    fun inLibrary(song: SpotifySong, library: LibraryMatcher): MusicTrack? =
        library.find(ListedSong(title(song), song.artist, song.durationMs))?.takeIf { abs(it.durationMs - song.durationMs) <= LIBRARY_MS }

    fun choose(song: SpotifySong, results: List<YouTubeResult>): YouTubeResult? {
        val query = LyricsQuery(title(song), song.artist, "", 0)
        val wanted = LyricsMatcher.normalize(query.title)
        fun hasSameTitle(result: YouTubeResult) = LyricsMatcher.normalize(LyricsMatcher.cleanTitle(result.title)) == wanted
        fun distance(result: YouTubeResult) = abs(durationMs(result.detail) - song.durationMs)
        return results
            .filter { !it.isPlaylist && LyricsMatcher.sameArtist(query, it.author) && LyricsMatcher.sameTitle(query.title, it.title) }
            .filter { distance(it) <= if (hasSameTitle(it)) SAME_TITLE_MS else SIMILAR_TITLE_MS }
            .minWithOrNull(compareBy({ !hasSameTitle(it) }, { distance(it) }))
    }

    private fun title(song: SpotifySong) = LyricsMatcher.cleanTitle(song.title.replace(REMASTER, ""))
}
