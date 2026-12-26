package com.musicbox.app.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekStepTest {
    @Test
    fun jumpsBothWays() {
        assertEquals(65_000L, seekStepTarget(60_000L, SEEK_STEP_MS, 180_000L))
        assertEquals(55_000L, seekStepTarget(60_000L, -SEEK_STEP_MS, 180_000L))
    }

    @Test
    fun staysInsideTheTrack() {
        val limit = 180_000L - SEEK_END_MARGIN_MS
        assertEquals(0L, seekStepTarget(3_000L, -SEEK_STEP_MS, 180_000L))
        assertEquals(limit, seekStepTarget(177_000L, SEEK_STEP_MS, 180_000L))
        // Already past the limit: goes back to it instead of letting the song end.
        assertEquals(limit, seekStepTarget(179_500L, SEEK_STEP_MS, 180_000L))
        assertEquals(0L, seekStepTarget(500L, SEEK_STEP_MS, 1_000L))
    }
}
