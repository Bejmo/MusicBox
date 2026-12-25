package com.musicbox.app.car

import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.player.QueuedTrack
import com.musicbox.app.track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarCatalogTest {
    private val playlist = MusicPlaylist(id = "youtube:PL_1-a", name = "Viaje")

    private fun catalog(
        tracks: List<MusicTrack>,
        playback: PlaybackState = PlaybackState(),
    ) = CarCatalog({ listOf(playlist) }, { playback }) { type, id ->
        if (type == PlaybackSource.PLAYLIST && id != playlist.id) emptyList() else tracks
    }

    @Test
    fun `every node survives the trip to the car and back`() {
        val nodes = listOf(
            CarNode.Root,
            CarNode.Playlists,
            CarNode.Queue,
            CarNode.Queued("a-b"),
            CarNode.Adding(CarNode.Root),
            CarNode.Adding(CarNode.Song(PlaybackSource.PLAYLIST, "a/b", "x")),
            CarNode.LIBRARY,
            CarNode.Songs(PlaybackSource.PLAYLIST, "a/b"),
            CarNode.Song(PlaybackSource.PLAYLIST, playlist.id, "dQw4w9WgXcQ"),
            CarNode.Song(PlaybackSource.LIBRARY, null, "x"),
        )
        nodes.forEach { assertEquals(it, CarNode.parse(it.id)) }
        assertNull(CarNode.parse("dQw4w9WgXcQ"))
        assertNull(CarNode.parse("song/LIBRARY"))
        assertNull(CarNode.parse("queued/"))
        assertNull(CarNode.parse(""))
    }

    @Test
    fun `the root has library, favorites, playlists and queue`() = runBlocking {
        val root = catalog(emptyList()).children(CarNode.Root)
        assertEquals(listOf("Biblioteca", "Favoritas", "Playlists", "Cola"), root.map { it.title })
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
    fun `the queue has the current song and then the pending ones, which can repeat`() = runBlocking {
        fun queued(id: String, entryId: String) = QueuedTrack(track(id), PlaybackSource.LIBRARY, null, entryId)
        val state = PlaybackState(
            track = track("b"),
            thread = listOf(queued("a", "1"), queued("b", "2")),
            threadCursor = 1,
            queue = listOf(queued("c", "3"), queued("c", "4")),
        )
        val entries = catalog(emptyList(), state).children(CarNode.Queue).drop(1)
        assertEquals(listOf("2", "3", "4").map { CarNode.Queued(it) }, entries.map { it.node })
    }

    @Test
    fun `songs can be added to the queue from any list`() = runBlocking {
        val state = PlaybackState(queue = listOf(QueuedTrack(track("a"), PlaybackSource.LIBRARY, null)))
        val catalog = catalog(listOf(track("a"), track("b", artist = "B")), state)
        val add = catalog.children(CarNode.Queue).first().node
        val places = catalog.children(add)
        assertEquals(listOf("Biblioteca", "Favoritas", "Playlists"), places.map { it.title })
        val songs = catalog.children(places.first().node)
        assertEquals(listOf("a", "b").map { CarNode.Adding(CarNode.Song(PlaybackSource.LIBRARY, null, it)) }, songs.map { it.node })
        assertEquals(listOf("En la cola", "B"), songs.map { it.subtitle })
        val inPlaylist = catalog.children(catalog.children(places.last().node).single().node).first().node
        assertEquals(CarNode.Adding(CarNode.Song(PlaybackSource.PLAYLIST, playlist.id, "a")), inPlaylist)
    }

    @Test
    fun `long lists are not split`() = runBlocking {
        val tracks = List(2_000) { track("t$it") }
        assertEquals(tracks.map { it.title }, catalog(tracks).children(CarNode.LIBRARY).map { it.title })
    }
}
