package com.musicbox.app.ui.tracklist

import com.musicbox.app.data.MusicTrack

internal enum class TrackSort(val label: String) {
    ORIGINAL("Orden actual"),
    TITLE("Título"),
    ARTIST("Artista"),
    ALBUM("Álbum"),
    YEAR("Año"),
    DURATION("Duración"),
    RECENT("Añadidas recientemente"),
}

internal enum class TrackGroup(val label: String) {
    NONE("Sin agrupar"),
    ARTIST("Artista"),
    ALBUM("Álbum"),
    YEAR("Año"),
}

/** Searching, sorting and grouping of track lists. */
internal object TrackListOrganizer {
    /** Case-insensitive match against title, artist, album or year. */
    fun matches(track: MusicTrack, query: String): Boolean {
        val term = query.trim().lowercase()
        return term.isEmpty() || listOf(track.title, track.artist, track.album, track.year?.toString().orEmpty())
            .any { it.lowercase().contains(term) }
    }

    fun visibleTracks(tracks: List<MusicTrack>, query: String, sort: TrackSort): List<MusicTrack> {
        val filtered = tracks.filter { matches(it, query) }
        return when (sort) {
            TrackSort.ORIGINAL -> filtered
            TrackSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            TrackSort.ARTIST -> filtered.sortedWith(compareBy<MusicTrack> { it.artist.lowercase() }.thenBy { it.title.lowercase() })
            TrackSort.ALBUM -> filtered.sortedWith(compareBy<MusicTrack> { it.album.lowercase() }.thenBy { it.title.lowercase() })
            TrackSort.YEAR -> filtered.sortedWith(compareBy<MusicTrack> { it.year ?: Int.MAX_VALUE }.thenBy { it.title.lowercase() })
            TrackSort.DURATION -> filtered.sortedBy { it.durationMs }
            TrackSort.RECENT -> filtered.sortedByDescending { it.addedAt }
        }
    }

    /** Pairs of group title and tracks. Without grouping there is a single untitled group. */
    fun groups(tracks: List<MusicTrack>, group: TrackGroup): List<Pair<String, List<MusicTrack>>> = when (group) {
        TrackGroup.NONE -> listOf("" to tracks)
        TrackGroup.ARTIST -> tracks.groupBy { it.artist.ifBlank { "Artista desconocido" } }.toList()
        TrackGroup.ALBUM -> tracks.groupBy { it.album.ifBlank { "Álbum desconocido" } }.toList()
        TrackGroup.YEAR -> tracks.groupBy { it.year?.toString() ?: "Año desconocido" }.toList()
    }

    /** Position of a track among the rows, where each titled group takes one more row. Null if it is not listed. */
    fun rowIndex(groups: List<Pair<String, List<MusicTrack>>>, trackId: String): Int? {
        var row = 0
        groups.forEach { (title, tracks) ->
            if (title.isNotBlank()) row++
            val index = tracks.indexOfFirst { it.id == trackId }
            if (index >= 0) return row + index
            row += tracks.size
        }
        return null
    }
}
