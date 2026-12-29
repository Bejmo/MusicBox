package com.musicbox.app.spotify

import com.musicbox.app.download.newDownloadRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLinksTest {
    private val id = "37i9dQZF1DXcBWIGoYBM5M"

    @Test
    fun `reads the ID from every form of link`() {
        listOf("playlist", "album").forEach { kind ->
            val list = SpotifyList(id, isAlbum = kind == "album")
            assertEquals(list, SpotifyLinks.findList("https://open.spotify.com/$kind/$id?si=abc"))
            assertEquals(list, SpotifyLinks.findList("https://open.spotify.com/intl-es/$kind/$id"))
            assertEquals(list, SpotifyLinks.findList("spotify:$kind:$id"))
            assertEquals(list, SpotifyLinks.findList(list.url))
        }
    }

    @Test
    fun `other links are not lists`() {
        assertNull(SpotifyLinks.findList("https://open.spotify.com/track/$id"))
        assertNull(SpotifyLinks.findList("https://example.com/playlist/$id"))
        assertTrue(SpotifyLinks.isSpotify("https://open.spotify.com/track/$id"))
        assertFalse(SpotifyLinks.isSpotify("https://youtu.be/dQw4w9WgXcQ"))
    }

    @Test
    fun `the same playlist is the same request whatever its link`() {
        val request = newDownloadRequest("https://open.spotify.com/intl-es/playlist/$id?si=abc")

        assertTrue(request.isPlaylist)
        assertEquals("spotify:$id", request.id)
        assertEquals(request, newDownloadRequest(request.sourceUrl))
    }

    @Test
    fun `an album is asked for as a list of its own`() {
        val request = newDownloadRequest("https://open.spotify.com/album/$id?si=abc")

        assertTrue(request.isPlaylist)
        assertEquals("spotify:album:$id", request.id)
        assertEquals(request, newDownloadRequest(request.sourceUrl))
        assertTrue(SpotifyLinks.isSourceId(request.id) && SpotifyLinks.isAlbumSourceId(request.id))
        assertFalse(SpotifyLinks.isAlbumSourceId("spotify:$id"))
    }
}
