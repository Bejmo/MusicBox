package com.musicbox.app.car

import com.musicbox.app.lyrics.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CarVersesTest {
    @Test
    fun `the next verse becomes the current one`() {
        val verses = CarVerses(listOf(LyricLine(1_000, "Uno"), LyricLine(2_000, "Dos"), LyricLine(3_000, "Tres")))

        assertEquals(CarVerse("♪", "Uno"), verses.at(0))
        assertEquals(CarVerse("Uno", "Dos"), verses.at(1_000))
        assertEquals(CarVerse("Dos", "Tres"), verses.at(2_500))
        assertEquals(CarVerse("Tres", ""), verses.at(9_000))
    }

    @Test
    fun `a gap announces the verse that follows it`() {
        val verses = CarVerses(listOf(LyricLine(1_000, "Uno"), LyricLine(2_000, ""), LyricLine(8_000, "Dos")))

        assertEquals(CarVerse("Uno", "Dos"), verses.at(1_500))
        assertEquals(CarVerse("♪", "Dos"), verses.at(5_000))
    }

    @Test
    fun `a long verse goes by in parts before the next one`() {
        val verses = CarVerses(
            listOf(LyricLine(1_000, "Este es un verso largo que no cabe en una sola línea"), LyricLine(3_000, "Dos")),
        )

        assertEquals(CarVerse("Este es un verso largo que", "no cabe en una sola línea"), verses.at(1_000))
        assertEquals(CarVerse("no cabe en una sola línea", "Dos"), verses.at(2_900))
        assertEquals("Dos", verses.at(3_000).current)
    }

    @Test
    fun `a long verse does not wait for a long silence to end`() {
        val text = "Este es un verso largo que no cabe en una sola línea"
        val verses = CarVerses(listOf(LyricLine(0, text), LyricLine(60_000, "Dos")))

        assertTrue(text.endsWith(verses.at(6_000).current))
    }

    @Test
    fun `text without spaces stays whole`() {
        val text = "a".repeat(80)

        assertEquals(text, CarVerses(listOf(LyricLine(0, text))).at(0).current)
    }
}
