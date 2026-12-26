package com.musicbox.app.lyrics

import com.musicbox.app.data.TrackLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
    @Test
    fun readsTimesWithAnyPrecisionAndIgnoresTags() {
        val lines = LrcParser.parse("[ar:Alguien]\n[00:01.5]uno\r\n[00:02.50] dos \n[01:03.005]tres\n[00:04]cuatro\nsin tiempo")
        assertEquals(
            listOf(LyricLine(1_500, "uno"), LyricLine(2_500, "dos"), LyricLine(4_000, "cuatro"), LyricLine(63_005, "tres")),
            lines,
        )
    }

    @Test
    fun repeatsLinesWithSeveralTimesAndKeepsGaps() {
        val lines = LrcParser.parse("[00:01.00][00:05.00]coro\n[00:03.00]\n[00:07.00]<00:07.00>por <00:07.50>palabras")
        assertEquals(listOf("coro", "", "coro", "por palabras"), lines.map { it.text })
    }

    @Test
    fun findsTheLineThatSounds() {
        val lines = listOf(LyricLine(1_000, "a"), LyricLine(2_000, "b"), LyricLine(2_000, "c"), LyricLine(3_000, "d"))
        assertEquals(listOf(-1, 0, 0, 2, 3), listOf(999L, 1_000L, 1_999L, 2_000L, 9_000L).map(lines::indexAt))
        assertEquals(-1, emptyList<LyricLine>().indexAt(0))
    }

    @Test
    fun neverShowsTextWithoutTimes() {
        val stored = TrackLyrics("id", synced = "sin tiempos", plain = "texto", instrumental = false, checkedAt = 0)
        assertEquals(LyricsContent.NotFound, LyricsState.of("id", stored, searching = false, defaultOffsetMs = 0L).content)
    }

    @Test
    fun tellsApartNotFoundNotSearchedAndSearching() {
        val none = TrackLyrics("id", synced = null, plain = null, instrumental = false, checkedAt = 0)
        assertEquals(LyricsContent.NotFound, LyricsState.of("id", none, searching = false, defaultOffsetMs = 0L).content)
        assertEquals(LyricsContent.Unavailable, LyricsState.of("id", null, searching = false, defaultOffsetMs = 0L).content)
        assertEquals(LyricsContent.Searching, LyricsState.of("id", none, searching = true, defaultOffsetMs = 0L).content)
        assertTrue(!none.found)
        assertTrue(!none.copy(plain = "texto").found)
    }
}
