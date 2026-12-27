package com.musicbox.app.spotify

import com.musicbox.app.playlistfile.LibraryMatcher
import com.musicbox.app.track
import com.musicbox.app.youtube.YouTubeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyMatcherTest {
    private fun song(title: String, artist: String, seconds: Int) = SpotifySong("spotify:track:x", title, artist, seconds * 1_000L)

    private fun result(id: String, title: String, author: String, duration: String) = YouTubeResult(id, title, author, detail = duration)

    @Test
    fun `takes the same recording and not the first result`() {
        val results = listOf(
            result("live", "Uprising (Live)", "Muse", "5:04"),
            result("cover", "Uprising", "Otra Banda", "5:04"),
            result("edit", "Uprising", "Muse", "4:10"),
            result("good", "Uprising", "Muse", "5:05"),
        )

        assertEquals("good", SpotifyMatcher.choose(song("Uprising", "Muse", 304), results)?.id)
    }

    @Test
    fun `the note of a remaster does not matter but that of a live version does`() {
        val results = listOf(result("song", "Bohemian Rhapsody", "Queen", "5:55"))

        assertEquals("song", SpotifyMatcher.choose(song("Bohemian Rhapsody - Remastered 2011", "Queen", 354), results)?.id)
        assertEquals("song", SpotifyMatcher.choose(song("Bohemian Rhapsody - 2011 Remaster", "Queen", 354), results)?.id)
        assertNull(SpotifyMatcher.choose(song("Bohemian Rhapsody - Live Aid", "Queen", 354), results))
        assertNull(SpotifyMatcher.choose(song("Bohemian Rhapsody - Live", "Queen", 354), results))
        assertEquals("Bohemian Rhapsody Queen", SpotifyMatcher.searchText(song("Bohemian Rhapsody - Remastered 2011", "Queen", 354)))
    }

    @Test
    fun `without a duration nothing is sure`() {
        assertNull(SpotifyMatcher.choose(song("Uprising", "Muse", 304), listOf(result("a", "Uprising", "Muse", ""))))
    }

    @Test
    fun `the song of the library needs a similar length`() {
        val library = LibraryMatcher(listOf(track("mine", "Uprising", "Muse", durationMs = 310_000L)))

        assertEquals("mine", SpotifyMatcher.inLibrary(song("Uprising", "Muse", 304), library)?.id)
        assertNull(SpotifyMatcher.inLibrary(song("Uprising", "Muse", 250), library))
    }
}
