package com.musicbox.app.ui.tracklist

import com.musicbox.app.data.MissingTrack
import com.musicbox.app.data.PlaylistGap
import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackListOrganizerTest {
    private val tracks = listOf(
        track("1", title = "Zeta", artist = "Ana", album = "Sol", year = 2001, durationMs = 300, addedAt = 1),
        track("2", title = "alfa", artist = "Bea", year = null, durationMs = 100, addedAt = 2),
    )

    private fun ids(query: String = "", sort: TrackSort = TrackSort.ORIGINAL) =
        TrackListOrganizer.visibleTracks(tracks, query, sort).map { it.id }

    @Test
    fun `search ignores case and covers title, artist, album and year`() {
        assertEquals(listOf("1"), ids("ZET"))
        assertEquals(listOf("2"), ids(" bea "))
        assertEquals(listOf("1"), ids("sol"))
        assertEquals(listOf("1"), ids("2001"))
    }

    @Test
    fun `sorting`() {
        assertEquals(listOf("2", "1"), ids(sort = TrackSort.TITLE))
        assertEquals(listOf("1", "2"), ids(sort = TrackSort.YEAR))
        assertEquals(listOf("2", "1"), ids(sort = TrackSort.DURATION))
        assertEquals(listOf("2", "1"), ids(sort = TrackSort.RECENT))
    }

    @Test
    fun `grouping names the missing values`() {
        assertEquals(listOf("Sol", "Álbum desconocido"), TrackListOrganizer.groups(tracks, TrackGroup.ALBUM).map { it.first })
        assertEquals(listOf(""), TrackListOrganizer.groups(tracks, TrackGroup.NONE).map { it.first })
    }

    @Test
    fun `row index counts the group titles`() {
        val plain = TrackListOrganizer.rows(TrackListOrganizer.groups(tracks, TrackGroup.NONE))
        val grouped = TrackListOrganizer.rows(TrackListOrganizer.groups(tracks, TrackGroup.ALBUM))
        assertEquals(1, TrackListOrganizer.rowIndex(plain, "2"))
        assertEquals(1, TrackListOrganizer.rowIndex(grouped, "1"))
        assertEquals(3, TrackListOrganizer.rowIndex(grouped, "2"))
        assertEquals(null, TrackListOrganizer.rowIndex(plain, "missing"))
    }

    @Test
    fun `missing songs keep their place only in the order of the playlist`() {
        val songs = listOf("" to listOf(track("1"), track("2")))
        val gaps = listOf("a" to 0, "b" to 1, "c" to 1, "d" to 2).map { (id, songsBefore) ->
            PlaylistGap(MissingTrack(id, "p", id, "", 0L, 0), songsBefore)
        }
        assertEquals(listOf("a", "1", "b", "c", "2", "d"), TrackListOrganizer.rows(songs, gaps, gapsInPlace = true).map { it.key })
        assertEquals(listOf("1", "2", "a", "b", "c", "d"), TrackListOrganizer.rows(songs, gaps).map { it.key })
        assertEquals(listOf("a", "b", "c", "d"), TrackListOrganizer.rows(emptyList(), gaps, gapsInPlace = true).map { it.key })
    }
}
