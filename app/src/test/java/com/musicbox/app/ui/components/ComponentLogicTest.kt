package com.musicbox.app.ui.components

import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Test

class ComponentLogicTest {
    @Test
    fun `durations are shown as minutes and seconds`() {
        assertEquals("0:00", formatDuration(-1))
        assertEquals("3:05", formatDuration(185_999))
        assertEquals("61:00", formatDuration(3_660_000))
    }

    @Test
    fun `list totals are shown with hours and minutes`() {
        val tracks = listOf(track("a", durationMs = 3_600_000), track("b", durationMs = 125_000), track("c", durationMs = -1))
        assertEquals(3_725_000, totalDurationMs(tracks))
        assertEquals("1 h 2 min", formatTotalDuration(totalDurationMs(tracks)))
        assertEquals("2 min", formatTotalDuration(125_000))
        assertEquals("45 s", formatTotalDuration(45_900))
        assertEquals("1 canción", songCount(1))
        assertEquals("3 canciones", songCount(tracks.size))
    }

    @Test
    fun `dragging moves whole positions and stops at the ends`() {
        val tracker = ReorderTracker().apply { start(1) }
        assertEquals(0, tracker.drag(9f, stepPx = 10f, lastIndex = 2))
        assertEquals(1, tracker.drag(1f, stepPx = 10f, lastIndex = 2))
        assertEquals(0, tracker.drag(50f, stepPx = 10f, lastIndex = 2))
        tracker.start(2)
        assertEquals(-2, tracker.drag(-99f, stepPx = 10f, lastIndex = 2))
    }
}
