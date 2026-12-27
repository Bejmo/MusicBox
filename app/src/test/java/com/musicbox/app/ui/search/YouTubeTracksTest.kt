package com.musicbox.app.ui.search

import com.musicbox.app.youtube.durationMs
import com.musicbox.app.youtube.YouTubeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeTracksTest {
    @Test
    fun `reads durations`() {
        assertEquals(304_000L, durationMs("5:04"))
        assertEquals(3_723_000L, durationMs("1:02:03"))
        assertEquals(0L, durationMs(""))
        assertEquals(0L, durationMs("2008"))
    }

    @Test
    fun `a result becomes a song without file`() {
        val track = YouTubeResult("gg_STM48Ytk", "Copenhague", "Vetusta Morla", detail = "5:04", album = "Un Día en el Mundo").toStreamedTrack()

        assertTrue(track.isStreamed)
        assertEquals("Un Día en el Mundo", track.album)
        assertEquals(304_000L, track.durationMs)
    }
}
