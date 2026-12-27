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
        assertEquals(id, SpotifyLinks.extractPlaylistId("https://open.spotify.com/playlist/$id?si=abc"))
        assertEquals(id, SpotifyLinks.extractPlaylistId("https://open.spotify.com/intl-es/playlist/$id"))
        assertEquals(id, SpotifyLinks.extractPlaylistId("spotify:playlist:$id"))
    }

    @Test
    fun `other links are not playlists`() {
        assertNull(SpotifyLinks.extractPlaylistId("https://open.spotify.com/album/$id"))
        assertNull(SpotifyLinks.extractPlaylistId("https://example.com/playlist/$id"))
        assertTrue(SpotifyLinks.isSpotify("https://open.spotify.com/album/$id"))
        assertFalse(SpotifyLinks.isSpotify("https://youtu.be/dQw4w9WgXcQ"))
    }

    @Test
    fun `the same playlist is the same request whatever its link`() {
        val request = newDownloadRequest("https://open.spotify.com/intl-es/playlist/$id?si=abc")

        assertTrue(request.isPlaylist)
        assertEquals("spotify:$id", request.id)
        assertEquals(request, newDownloadRequest(request.sourceUrl))
    }
}
