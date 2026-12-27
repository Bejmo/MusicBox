package com.musicbox.app.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeArtistsTest {
    private fun song(id: String, vararg byline: String) = """{"playlistPanelVideoRenderer":{"videoId":"$id",
        "longBylineText":{"runs":[${byline.joinToString(",") { """{"text":"$it"}""" }}]}}}"""

    private fun response(vararg songs: String) = """{"contents":{"playlistPanelRenderer":{"contents":[${songs.joinToString(",")}]}}}"""

    @Test
    fun `reads every artist, without the album or the year`() {
        val body = response(song("a", "Uno", ", ", "Dos", " y ", "Tres", " • ", "Disco", " • ", "2020"))
        assertEquals("Uno, Dos, Tres", YouTubeArtists.parse(body, "a"))
    }

    @Test
    fun `a name with a conjunction stays whole`() {
        assertEquals("Simon & Garfunkel", YouTubeArtists.parse(response(song("a", "Simon & Garfunkel", " • ", "Disco")), "a"))
    }

    @Test
    fun `only looks at the song asked for`() {
        val body = response(song("b", "Otro"), song("a", "Uno"))
        assertEquals("Uno", YouTubeArtists.parse(body, "a"))
        assertNull(YouTubeArtists.parse(body, "c"))
    }
}
