package com.musicbox.app.data

import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackCollectionsTest {
    private val tracks = listOf(
        track("1", artist = "Zeta", album = "Uno"),
        track("2", artist = "alfa", album = "Dos"),
        track("3", artist = "Alfa", album = ""),
        track("4", artist = "", album = "Dos"),
    )

    @Test
    fun `the same name in another case is the same artist`() {
        val alfa = TrackCollections.all(CollectionKind.ARTIST, tracks).first()

        assertEquals(setOf("2", "3"), alfa.tracks.map { it.id }.toSet())
    }

    @Test
    fun `songs without artist go last and can be opened`() {
        val last = TrackCollections.all(CollectionKind.ARTIST, tracks).last()

        assertEquals(listOf("4"), last.tracks.map { it.id })
        assertEquals(last.tracks, TrackCollections.tracks(CollectionKind.ARTIST, last.name, tracks))
    }

    @Test
    fun `a song leads to the collection that contains it`() {
        CollectionKind.entries.forEach { kind ->
            tracks.forEach { song ->
                TrackCollections.namesOf(kind, song).forEach { assertEquals(true, song in TrackCollections.tracks(kind, it, tracks)) }
            }
        }
    }

    @Test
    fun `a song with several artists belongs to each of them`() {
        val both = track("6", artist = "Alfa, Beta feat. Gamma")
        val artists = TrackCollections.all(CollectionKind.ARTIST, listOf(track("2", artist = "alfa"), both))

        assertEquals(listOf("alfa", "beta", "gamma"), artists.map { it.name.lowercase() })
        assertEquals(setOf("2", "6"), artists.first().tracks.map { it.id }.toSet())
    }

    @Test
    fun `a year has its songs, the latest first`() {
        val dated = listOf(track("1", year = 2001, addedAt = 1), track("2", year = 2001, addedAt = 2), track("3", year = 2002), track("4"))

        assertEquals(listOf("2", "1"), TrackCollections.tracks(CollectionKind.YEAR, "2001", dated).map { it.id })
    }

    @Test
    fun `the names of groups are not split`() {
        assertEquals(listOf("Simon & Garfunkel"), ArtistNames.split("Simon & Garfunkel"))
        assertEquals(listOf("Lafto", "Ftampa"), ArtistNames.split("Lafto; Ftampa, lafto"))
        assertEquals(emptyList<String>(), ArtistNames.split(" "))
    }

    @Test
    fun `a playlist takes the cover of its first song with one`() {
        val covered = track("5").copy(artworkUri = "content://cover")
        val links = listOf(PlaylistTrack("p", "5", 1), PlaylistTrack("p", "1", 0), PlaylistTrack("p", "gone", 2))

        assertEquals(mapOf("p" to PlaylistSummary(2, covered)), playlistSummaries(tracks + covered, links))
    }
}
