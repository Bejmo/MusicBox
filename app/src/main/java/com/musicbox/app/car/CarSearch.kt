package com.musicbox.app.car

import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import java.text.Normalizer

/** Finds what was asked for by voice or typed in the car, ignoring case, accents and word order. */
internal object CarSearch {
    private val MARKS = Regex("\\p{Mn}+")
    private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")
    private val PLAYLIST_PREFIX = Regex("^(la |mi )?(playlist|lista)( de reproduccion)? ")

    /** Tracks with every word of [query] in their title, artist or album; those closest by title first. */
    fun tracks(query: String, tracks: List<MusicTrack>): List<MusicTrack> {
        val wanted = normalize(query)
        if (wanted.isEmpty()) return emptyList()
        val words = wanted.split(" ")
        return tracks
            .filter { track ->
                val text = normalize("${track.title} ${track.artist} ${track.album}")
                words.all { it in text }
            }
            .sortedBy { track ->
                val title = normalize(track.title)
                when {
                    title == wanted -> 0
                    title.startsWith(wanted) -> 1
                    wanted in title -> 2
                    else -> 3
                }
            }
    }

    /** The playlist called [query], which may start with "playlist" or "lista". */
    fun playlist(query: String, playlists: List<MusicPlaylist>): MusicPlaylist? {
        val wanted = normalize(query)
        if (wanted.isEmpty()) return null
        val name = wanted.replace(PLAYLIST_PREFIX, "")
        return playlists.firstOrNull { normalize(it.name) == wanted } ?: playlists.firstOrNull { normalize(it.name) == name }
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(MARKS, "").replace(SEPARATORS, " ").trim()
}
