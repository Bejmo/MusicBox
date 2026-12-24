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
            CarNode.Songs(PlaybackSource.PLAYLIST, "a/b"),
            CarNode.Song(PlaybackSource.PLAYLIST, playlist.id, "dQw4w9WgXcQ"),
            CarNode.Song(PlaybackSource.LIBRARY, null, "x"),
        )
        nodes.forEach { assertEquals(it, CarNode.parse(it.id)) }
        assertNull(CarNode.parse("dQw4w9WgXcQ"))
        assertNull(CarNode.parse("song/LIBRARY"))
        assertNull(CarNode.parse(""))
    }

    @Test
    fun `the root has library, favorites and playlists`() = runBlocking {
        val root = catalog(emptyList()).children(CarNode.Root)
        assertEquals(listOf("Biblioteca", "Favoritas", "Playlists"), root.map { it.title })
    }

    @Test
    fun `songs keep their order and the list they were opened from`() = runBlocking {
        val catalog = catalog(listOf(track("b"), track("a")))
        val list = catalog.children(CarNode.Playlists).single()
        assertEquals("Viaje", list.title)
        assertEquals(
            listOf("b", "a").map { CarNode.Song(PlaybackSource.PLAYLIST, playlist.id, it) },
            catalog.children(list.node).map { it.node },
        )
    }

    @Test
    fun `long lists are not split`() = runBlocking {
        val tracks = List(2_000) { track("t$it") }
        assertEquals(tracks.map { it.title }, catalog(tracks).children(CarNode.LIBRARY).map { it.title })
    }
}
