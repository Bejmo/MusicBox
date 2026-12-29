package com.musicbox.app.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedLinkTest {
    @Test
    fun `reads the links YouTube and YouTube Music share`() {
        val video = SharedLink("dQw4w9WgXcQ", null)

        assertEquals(video, SharedLink.parse("https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals(video, SharedLink.parse("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=abc"))
        assertEquals(video, SharedLink.parse("https://youtube.com/shorts/dQw4w9WgXcQ?feature=share"))
        assertEquals(SharedLink(null, "PL1234567890"), SharedLink.parse("https://youtube.com/playlist?list=PL1234567890&si=abc"))
    }

    @Test
    fun `finds the link inside other text`() {
        assertEquals("dQw4w9WgXcQ", SharedLink.parse("Mira esto:\nhttps://youtu.be/dQw4w9WgXcQ\n¡Buenísima!")?.videoId)
    }

    @Test
    fun `a video opened from a playlist links to both`() {
        assertEquals(
            SharedLink("dQw4w9WgXcQ", "PL1234567890"),
            SharedLink.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1234567890"),
        )
    }

    @Test
    fun `reads the playlists and albums Spotify shares`() {
        val link = SharedLink.parse("Escucha esto: https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc")

        assertEquals("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", link?.playlistUrl)
        assertEquals(
            "https://open.spotify.com/album/2noRn2Aes5aoNVsU6iWThc",
            SharedLink.parse("https://open.spotify.com/album/2noRn2Aes5aoNVsU6iWThc?si=abc")?.playlistUrl,
        )
        assertNull(SharedLink.parse("https://open.spotify.com/track/3h5T5JypYU7huFiVYhv1dr"))
    }

    @Test
    fun `other links and texts are not accepted`() {
        assertNull(SharedLink.parse("hello world"))
        assertNull(SharedLink.parse("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(SharedLink.parse("https://notyoutube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(SharedLink.parse("https://www.youtube.com/@channel"))
    }
}
