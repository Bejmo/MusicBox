package com.musicbox.app.lyrics

import com.musicbox.app.data.TrackLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsStateTest {
    private fun state(offsetMs: Long?) =
        LyricsState.of("song", TrackLyrics("song", "[00:01.00]Uno", null, false, offsetMs), searching = false, defaultOffsetMs = 300L)

    @Test
    fun `a song follows the general offset until it has its own`() {
        assertEquals(300L, state(null).offsetMs)
        assertFalse(state(null).adjusted)
        assertEquals(-500L, state(-500L).offsetMs)
        assertEquals(0L, state(0L).offsetMs)
        assertTrue(state(0L).adjusted)
    }
}
