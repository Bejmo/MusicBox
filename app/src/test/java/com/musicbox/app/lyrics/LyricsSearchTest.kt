package com.musicbox.app.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsSearchTest {
    @Test
    fun ignoresCaseAndAccentsInBothSides() {
        assertEquals(listOf(3..9), "La canción".findLyrics("CANCION"))
        assertEquals(listOf(0..4), "Adios".findLyrics("adiós"))
        assertEquals(listOf(0..2), "pa’ ti".findLyrics("pa'"))
    }

    @Test
    fun findsEveryPlaceWithoutOverlaps() {
        assertEquals(listOf(0..1, 2..3, 6..7), "nana, na".findLyrics("na"))
        assertEquals(listOf(0..1), "aaa".findLyrics("aa"))
    }

    @Test
    fun findsNothingForABlankOrMissingText() {
        assertEquals(emptyList<IntRange>(), "algo".findLyrics("  "))
        assertEquals(emptyList<IntRange>(), "".findLyrics("algo"))
        assertEquals(emptyList<IntRange>(), "algo".findLyrics("nada"))
    }
}
