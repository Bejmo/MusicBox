package com.musicbox.app.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SpotifyPlaylistReaderTest {
    private fun page(props: String) =
        """<html><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":$props}}</script><script>x</script></html>"""

    private fun playlist(tracks: String) = page("""{"state":{"data":{"entity":{"name":"Viaje","trackList":[$tracks]}}}}""")

    @Test
    fun `reads the songs in order and leaves out the podcasts`() {
        val read = SpotifyPlaylistReader.parse(
            playlist(
                """{"uri":"spotify:track:a","title":"BbY WOW","subtitle":"KAROL G,\u00a0Judeline","duration":225834,"entityType":"track"},
                {"uri":"spotify:episode:b","title":"Charla","subtitle":"Podcast","duration":1,"entityType":"episode"}""",
            ),
        )

        assertEquals("Viaje", read.title)
        assertEquals(listOf(SpotifySong("spotify:track:a", "BbY WOW", "KAROL G, Judeline", 225_834L)), read.songs)
        assertEquals(2, read.listedCount)
    }

    @Test
    fun `an empty, private or unknown page is an error and not an empty playlist`() {
        listOf(playlist(""), page("""{"status":404}"""), "<html></html>").forEach { html ->
            assertThrows(IOException::class.java) { SpotifyPlaylistReader.parse(html) }
        }
    }

    @Test
    fun `is cut when there are more songs or it is not known`() {
        val read = SpotifyPlaylist("", emptyList(), listedCount = 100)

        assertTrue(read.isCut)
        assertTrue(read.copy(totalCount = 200).isCut)
        assertFalse(read.copy(totalCount = 100).isCut)
        assertEquals(200, SpotifyPlaylistReader.parseTotal("""<meta name="music:song_count" content="200"/>"""))
        assertNull(SpotifyPlaylistReader.parseTotal("<html></html>"))
    }

    @Test
    fun `reads the count and the year of an album`() {
        val description = """<meta property="og:description" content="Daft Punk · Album · 2001 · 14 songs"/>"""
        val album = """$description<meta property="og:type" content="music.album"/><meta name="music:release_date" content="2001-03-12"/>"""

        assertEquals(14, SpotifyPlaylistReader.parseTotal(album))
        assertEquals(2001, SpotifyPlaylistReader.parseYear(album))
        assertNull(SpotifyPlaylistReader.parseTotal(description))
    }
}
