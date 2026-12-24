package com.musicbox.app.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtworkSizingTest {
    @Test
    fun `a thumbnail keeps enough pixels after trimming its bars`() {
        assertEquals(1, artworkSampleSize(480, 360, 116, YOUTUBE_MIN_CONTENT))
        assertEquals(2, artworkSampleSize(1280, 720, 136, YOUTUBE_MIN_CONTENT))
    }

    @Test
    fun `a big picture is reduced while its short side covers the target`() {
        assertEquals(16, artworkSampleSize(4000, 3000, 137))
        assertEquals(1, artworkSampleSize(100, 100, 137))
    }

    @Test
    fun `scaling keeps the proportions and never enlarges`() {
        assertEquals(200 to 100, artworkScaledSize(600, 300, 100))
        assertNull(artworkScaledSize(100, 300, 100))
    }
}
