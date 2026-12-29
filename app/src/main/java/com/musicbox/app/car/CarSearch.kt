package com.musicbox.app.car

import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.SearchIndex
import com.musicbox.app.data.songIndex

/** Finds what was asked for by voice or typed in the car, ignoring case, accents and word order. */
internal object CarSearch {
    private val PLAYLIST_PREFIX = Regex("^(la |mi )?(playlist|lista)( de reproduccion)? ")

    /** Tracks with every word of [query]; those closest by title first. @param tolerant also takes misspelled words. */
    fun tracks(query: String, tracks: List<MusicTrack>, tolerant: Boolean = false): List<MusicTrack> =
        if (query.isBlank()) emptyList() else songIndex(tracks).find(query, tolerant)

    /** The playlist called [query], which may start with "playlist" or "lista". */
    fun playlist(query: String, playlists: List<MusicPlaylist>): MusicPlaylist? {
        val wanted = normalize(query)
        if (wanted.isEmpty()) return null
        val name = wanted.replace(PLAYLIST_PREFIX, "")
        return playlists.firstOrNull { normalize(it.name) == wanted } ?: playlists.firstOrNull { normalize(it.name) == name }
    }

    private fun normalize(text: String): String = SearchIndex.normalize(text)
}
