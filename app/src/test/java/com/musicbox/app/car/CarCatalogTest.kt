package com.musicbox.app.car

import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarCatalogTest {
    private val playlist = MusicPlaylist(id = "youtube:PL_1-a", name = "Viaje")

    private fun catalog(tracks: List<MusicTrack>) = CarCatalog({ listOf(playlist) }) { type, id ->
        if (type == PlaybackSource.PLAYLIST && id != playlist.id) emptyList() else tracks
    }

    @Test
    fun `every node survives the trip to the car and back`() {
        val nodes = listOf(
            CarNode.Root,
            CarNode.Playlists,
            CarNode.LIBRARY,
            CarNode.Songs(PlaybackSource.PLAYLIST, "a/b", part = 3),
            CarNode.Song(PlaybackSource.PLAYLIST, playlist.id, "dQw4w9WgXcQ"),
            CarNode.Song(PlaybackSource.LIBRARY, null, "x"),
        )
        nodes.forEach { assertEquals(it, CarNode.parse(it.id)) }
        assertNull(CarNode.parse("dQw4w9WgXcQ"))
        assertNull(CarNode.parse(""))
    }

    @Test
    fun `the root has songs, favorites and playlists`() = runBlocking {
        val root = catalog(emptyList()).children(CarNode.Root)
        assertEquals(listOf("Canciones", "Favoritas", "Playlists"), root.map { it.title })
    }

    @Test
    fun `songs remember the list they were opened from`() = runBlocking {
        val catalog = catalog(listOf(track("b"), track("a")))
        val list = catalog.children(CarNode.Playlists).single()
        assertEquals("Viaje", list.title)
        assertEquals(
            listOf("b", "a").map { CarNode.Song(PlaybackSource.PLAYLIST, playlist.id, it) },
            catalog.children(list.node).map { it.node },
        )
    }

    @Test
    fun `long lists are split without losing songs`() = runBlocking {
        val tracks = List(CarCatalog.PART_SIZE * 2 + 1) { track("t$it") }
        val catalog = catalog(tracks)
        val parts = catalog.children(CarNode.LIBRARY)
        assertEquals(listOf("Canciones 1–200", "Canciones 201–400", "Canciones 401–401"), parts.map { it.title })
        assertEquals(tracks.map { it.id }, parts.flatMap { catalog.children(it.node) }.map { (it.node as CarNode.Song).trackId })
        assertEquals(parts[1], catalog.entry(parts[1].node))
    }

    @Test
    fun `a deleted playlist is not found`() = runBlocking {
        assertNull(catalog(emptyList()).entry(CarNode.Songs(PlaybackSource.PLAYLIST, "gone")))
    }
}
