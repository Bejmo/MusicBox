package com.musicbox.app.car

import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarSearchTest {
    private val tracks = listOf(
        track("live", title = "Corazón partío (En vivo)", artist = "Alejandro Sanz"),
        track("song", title = "Corazón partío", artist = "Alejandro Sanz", album = "Más"),
        track("other", title = "Héroe", artist = "Enrique Iglesias"),
    )

    @Test
    fun `accents, case and word order do not matter`() {
        assertEquals(listOf("other"), CarSearch.tracks("enrique HEROE", tracks).map { it.id })
    }

    @Test
    fun `the exact title goes first`() {
        assertEquals(listOf("song", "live"), CarSearch.tracks("corazon partio", tracks).map { it.id })
    }

    @Test
    fun `misspelled words only count when asked for, as YouTube may have the song`() {
        assertEquals(emptyList<Any>(), CarSearch.tracks("eroes iglesias", tracks))
        assertEquals(listOf("other"), CarSearch.tracks("eroe iglesais", tracks, tolerant = true).map { it.id })
    }

    @Test
    fun `nothing asked finds nothing`() {
        assertEquals(emptyList<Any>(), CarSearch.tracks(" ¿? ", tracks))
    }

    @Test
    fun `playlists are found with or without saying playlist`() {
        val playlists = listOf(MusicPlaylist(id = "1", name = "Música de viaje"), MusicPlaylist(id = "2", name = "Lista negra"))
        assertEquals("1", CarSearch.playlist("playlist musica de viaje", playlists)?.id)
        assertEquals("1", CarSearch.playlist("Música de viaje", playlists)?.id)
        assertEquals("2", CarSearch.playlist("lista negra", playlists)?.id)
        assertNull(CarSearch.playlist("viaje", playlists))
    }
}
