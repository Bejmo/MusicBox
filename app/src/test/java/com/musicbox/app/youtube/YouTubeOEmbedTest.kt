package com.musicbox.app.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeOEmbedTest {
    @Test
    fun `reads title, artist and cover`() {
        val body = """{"title":"Song","author_name":"Artist - Topic","type":"video",
            "thumbnail_url":"https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"}"""

        assertEquals(YouTubePreview("Song", "Artist", "dQw4w9WgXcQ"), YouTubeOEmbed.parse(body))
    }

    @Test
    fun `what is missing stays empty`() {
        assertEquals(YouTubePreview("Song", "", null), YouTubeOEmbed.parse("""{"title":"Song"}"""))
    }
}
