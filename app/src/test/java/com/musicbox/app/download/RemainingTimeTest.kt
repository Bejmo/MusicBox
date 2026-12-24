package com.musicbox.app.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemainingTimeTest {
    private fun estimatorAfter(vararg secondsPerTrack: Long): RemainingTimeEstimator {
        val estimator = RemainingTimeEstimator().apply { start(0L) }
        var now = 0L
        secondsPerTrack.forEach {
            now += it * 1000
            estimator.trackFinished(now, downloaded = true)
        }
        return estimator
    }

    @Test
    fun `nothing is estimated with too few tracks or none pending`() {
        assertNull(estimatorAfter(9, 9).remainingMs(100))
        assertNull(estimatorAfter(9, 9, 9).remainingMs(0))
    }

    @Test
    fun `one long wait does not distort the estimate`() {
        assertEquals(900_000L, estimatorAfter(9, 9, 600, 9, 9).remainingMs(100))
    }

    @Test
    fun `failed tracks are not counted as fast downloads`() {
        val estimator = estimatorAfter(9, 9, 9)
        repeat(10) { estimator.trackFinished(27_000L + it, downloaded = false) }

        assertEquals(90_000L, estimator.remainingMs(10))
    }

    @Test
    fun `the pace follows the latest tracks`() {
        val estimator = estimatorAfter(*LongArray(20) { 60 }, *LongArray(15) { 5 })

        assertEquals(50_000L, estimator.remainingMs(10))
    }

    @Test
    fun `time is written in hours and minutes`() {
        assertEquals("menos de 1 min", formatRemainingTime(20_000L))
        assertEquals("12 min", formatRemainingTime(12 * 60_000L))
        assertEquals("1 h", formatRemainingTime(59 * 60_000L + 45_000L))
        assertEquals("1 h 5 min", formatRemainingTime(65 * 60_000L))
    }
}
