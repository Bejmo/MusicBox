package com.musicbox.app.ui.tracklist

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistGap
import com.musicbox.app.data.SearchIndex
import com.musicbox.app.data.songIndex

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

/** What a list shows, from top to bottom. */
internal sealed interface TrackListRow {
    val key: String

    data class GroupTitle(val title: String) : TrackListRow {
        override val key get() = "group-$title"
    }

    data class Song(val track: MusicTrack) : TrackListRow {
        override val key get() = track.id
    }

    /** A song of the playlist that is not in the library. */
    data class Gap(val gap: PlaylistGap) : TrackListRow {
        override val key get() = gap.track.id
    }
}

/** Searching, sorting and grouping of track lists. */
internal object TrackListOrganizer {
    /** @param index of [tracks], to keep it between searches. */
    fun visibleTracks(
        tracks: List<MusicTrack>,
        query: String,
        sort: TrackSort,
        index: SearchIndex<MusicTrack> = songIndex(tracks),
    ): List<MusicTrack> {
        val filtered = if (query.isBlank()) tracks else {
            val found = index.find(query).mapTo(HashSet()) { it.id }
            tracks.filter { it.id in found }
        }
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

    fun matchingGaps(gaps: List<PlaylistGap>, query: String): List<PlaylistGap> {
        if (query.isBlank()) return gaps
        val found = SearchIndex(gaps) { listOf(it.track.title, it.track.artist) }.find(query).toSet()
        return gaps.filter { it in found }
    }

    /** @param gapsInPlace the songs are in the order of the playlist, so the gaps go among them and not at the end. */
    fun rows(groups: List<Pair<String, List<MusicTrack>>>, gaps: List<PlaylistGap> = emptyList(), gapsInPlace: Boolean = false): List<TrackListRow> = buildList {
        val pending = ArrayDeque(gaps)
        var songs = 0
        groups.forEach { (title, tracks) ->
            if (title.isNotBlank()) add(TrackListRow.GroupTitle(title))
            tracks.forEach { track ->
                while (gapsInPlace && pending.isNotEmpty() && pending.first().songsBefore <= songs) add(TrackListRow.Gap(pending.removeFirst()))
                add(TrackListRow.Song(track))
                songs++
            }
        }
        pending.forEach { add(TrackListRow.Gap(it)) }
    }

    /** Position of a track among the rows. Null if it is not listed. */
    fun rowIndex(rows: List<TrackListRow>, trackId: String): Int? =
        rows.indexOfFirst { it is TrackListRow.Song && it.track.id == trackId }.takeIf { it >= 0 }
}
