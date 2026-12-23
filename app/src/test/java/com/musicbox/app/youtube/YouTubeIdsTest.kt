package com.musicbox.app.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeIdsTest {
    private val video = "dQw4w9WgXcQ"
    private val playlist = "PLabcdefghij"

    @Test
    fun `video ids come from bare ids and links`() {
        listOf(
            video,
            " https://youtu.be/$video ",
            "https://www.youtube.com/watch?v=$video&list=$playlist",
            "https://youtube.com/shorts/$video",
            "https://www.youtube.com/embed/$video",
        ).forEach { assertEquals(it, video, YouTubeIds.extractVideoId(it)) }
        assertNull(YouTubeIds.extractVideoId("hola"))
    }

    @Test
    fun `playlist ids come from bare ids and list parameters`() {
        assertEquals(playlist, YouTubeIds.extractPlaylistId(playlist))
        assertEquals(playlist, YouTubeIds.extractPlaylistId("https://youtube.com/playlist?list=$playlist#x"))
        assertNull(YouTubeIds.extractPlaylistId(video))
        assertNull(YouTubeIds.extractPlaylistId("https://youtu.be/$video"))
    }
}
