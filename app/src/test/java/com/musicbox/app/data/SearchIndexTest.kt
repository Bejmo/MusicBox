package com.musicbox.app.data

import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchIndexTest {
    private val index = songIndex(
        listOf(
            track("calorro", title = "Tu calorro", artist = "Estopa", album = "Estopa", year = 1999),
            track("malamente", title = "MALAMENTE - Cap.1: Augurio", artist = "ROSALÍA", album = "El Mal Querer", year = 2018),
            track("thunder", title = "Thunderstruck", artist = "AC/DC", album = "The Razors Edge", year = 1990),
            track("queen", title = "Don't Stop Me Now - Remastered 2011", artist = "Queen", album = "Jazz", year = 1978),
            track("lvl", title = "L\$D", artist = "A\$AP Rocky", album = "AT.LONG.LAST.A\$AP", year = 2015),
            track("titi", title = "Tití Me Preguntó", artist = "Bad Bunny", album = "Un Verano Sin Ti", year = 2022),
            track("nina", title = "La niña de tus ojos", artist = "Daniel Me Estás Matando", year = 2019),
        ),
    )

    private fun ids(query: String) = index.find(query).map { it.id }

    @Test
    fun `the words can be in any order and in different fields`() {
        assertEquals(listOf("calorro"), ids("estopa calorro"))
        assertEquals(listOf("titi"), ids("preguntó titi bad bunny"))
        assertEquals(listOf("titi"), ids("bunny 2022"))
    }

    @Test
    fun `accents, case and symbols do not matter`() {
        assertEquals(listOf("malamente"), ids("rosalia"))
        assertEquals(listOf("nina"), ids("NINA ojos"))
        assertEquals(listOf("queen"), ids("dont stop me now"))
        assertEquals(listOf("queen"), ids("don’t stop"))
        assertEquals(listOf("lvl"), ids("asap rocky"))
    }

    @Test
    fun `words can be written together or apart`() {
        assertEquals(listOf("thunder"), ids("acdc"))
        assertEquals(listOf("thunder"), ids("ac dc thunder struck"))
        assertEquals(listOf("titi"), ids("badbunny"))
    }

    @Test
    fun `without a full match, misspelled words are accepted`() {
        assertEquals(listOf("malamente"), ids("rozalia"))
        assertEquals(listOf("thunder"), ids("tunderstrcuk"))
        assertEquals(listOf("titi"), ids("badbuny"))
        assertEquals(listOf("queen"), ids("quen stop"))
    }

    @Test
    fun `one word of several may be missing`() {
        assertEquals(listOf("calorro"), ids("estopa tu calorro directo"))
        assertEquals(emptyList<String>(), ids("estopa directo"))
    }

    @Test
    fun `a misspelling is not looked for when there is a full match`() {
        val songs = songIndex(listOf(track("1", title = "Luna"), track("2", title = "Lunes")))

        assertEquals(listOf("1"), songs.find("luna").map { it.id })
        assertEquals(listOf("1"), songs.find("lunaa").map { it.id })
        assertEquals(emptyList<Any>(), songs.find("lunaa", tolerant = false))
    }

    @Test
    fun `numbers and unrelated words are not guessed`() {
        assertEquals(emptyList<String>(), ids("1991"))
        assertEquals(emptyList<String>(), ids("metallica"))
        assertEquals(emptyList<String>(), ids("???"))
    }

    @Test
    fun `the closest title goes first`() {
        val songs = songIndex(
            listOf(track("album", title = "Otra", album = "Hola"), track("inside", title = "Decir hola"), track("start", title = "Hola y adiós"), track("same", title = "¡Hola!")),
        )

        assertEquals(listOf("same", "start", "inside", "album"), songs.find("hola").map { it.id })
    }
}
