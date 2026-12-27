package com.musicbox.app.playlistfile

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.lyrics.LyricsMatcher
import com.musicbox.app.lyrics.LyricsQuery
import kotlin.math.abs

/** Finds in the library the songs that a playlist file names. */
class LibraryMatcher(tracks: List<MusicTrack>) {
    /** A way to read the title and artist of [track], which may be those of a YouTube video. */
    private class Candidate(val track: MusicTrack, val query: LyricsQuery, val title: String)

    private val candidates = tracks.flatMap { track ->
        LyricsMatcher.queries(track).ifEmpty { listOf(LyricsQuery(LyricsMatcher.cleanTitle(track.title), "", "", 0)) }
            .map { Candidate(track, it, LyricsMatcher.normalize(it.title)) }
    }
    private val byTitle = candidates.groupBy { it.title }

    /** The same song, or null: a wrong one would go unnoticed, while a missing one is shown to the user. */
    fun find(song: ListedSong): MusicTrack? {
        val query = LyricsQuery(LyricsMatcher.cleanTitle(song.title), song.artist, "", 0)
        val sameTitle = byTitle[LyricsMatcher.normalize(query.title)].orEmpty().filter {
            if (query.artist.isBlank() || it.query.artist.isBlank()) sameLength(song, it.track) else LyricsMatcher.sameArtist(query, it.query.artist)
        }
        val found = sameTitle.ifEmpty {
            // One title may only contain the other, so the length has to agree too.
            candidates.filter {
                sameLength(song, it.track) && LyricsMatcher.sameArtist(query, it.query.artist) && LyricsMatcher.sameTitle(query.title, it.query.title)
            }
        }
        return found.minByOrNull { abs(it.track.durationMs - song.durationMs) }?.track
    }

    private fun sameLength(song: ListedSong, track: MusicTrack) =
        song.durationMs > 0L && track.durationMs > 0L && abs(song.durationMs - track.durationMs) <= SAME_LENGTH_MS

    companion object {
        private const val SAME_LENGTH_MS = 3_000L
        private const val MAX_SUGGESTIONS = 5

        /** The songs with most words of [query], and at least half of them, in their title, artist or album. */
        fun suggestions(query: String, tracks: List<MusicTrack>): List<MusicTrack> {
            val words = LyricsMatcher.normalize(query).split(' ').filter { it.isNotEmpty() }.toSet()
            if (words.isEmpty()) return emptyList()
            return tracks.map { track ->
                val known = LyricsMatcher.normalize("${track.title} ${track.artist} ${track.album}").split(' ').toSet()
                track to words.count { it in known }
            }.filter { (_, count) -> count * 2 >= words.size }.sortedByDescending { it.second }.take(MAX_SUGGESTIONS).map { it.first }
        }
    }
}
