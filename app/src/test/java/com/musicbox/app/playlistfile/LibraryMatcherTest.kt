package com.musicbox.app.playlistfile

import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryMatcherTest {
    private val library = listOf(
        track("video", "Queen - Bohemian Rhapsody (Official Video)", "Queen Official", durationMs = 359_000L),
        track("song", "Malamente", "Rosalía", durationMs = 150_000L),
        track("live", "Uprising (Live)", "Muse", durationMs = 300_000L),
        track("long", "Clocks (Radio Edit)", "Coldplay", durationMs = 250_000L),
        track("unknown", "Intro", "Unknown artist", durationMs = 60_000L),
    )
    private val matcher = LibraryMatcher(library)

    private fun find(title: String, artist: String, durationMs: Long = 0L) = matcher.find(ListedSong(title, artist, durationMs))?.id

    @Test
    fun `finds the song under the title of a video or without accents`() {
        assertEquals("video", find("Bohemian Rhapsody", "Queen", 355_000L))
        assertEquals("song", find("MALAMENTE", "Rosalia"))
    }

    @Test
    fun `does not take another version or artist`() {
        assertNull(find("Uprising", "Muse", 300_000L))
        assertNull(find("Malamente", "Otra"))
    }

    @Test
    fun `a title that only contains the other needs the same length`() {
        assertEquals("long", find("Clocks", "Coldplay", 251_000L))
        assertNull(find("Clocks", "Coldplay", 307_000L))
    }

    @Test
    fun `without artist it needs the same length`() {
        assertEquals("unknown", find("Intro", "", 61_000L))
        assertNull(find("Intro", ""))
        assertEquals("song", find("Malamente", "", 150_000L))
    }

    @Test
    fun `suggests the songs that share most words`() {
        assertEquals(listOf("live"), LibraryMatcher.suggestions("Uprising Muse", library).map { it.id })
        assertEquals(emptyList<String>(), LibraryMatcher.suggestions(" ", library).map { it.id })
    }
}
