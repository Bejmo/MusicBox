package com.musicbox.app.ui.components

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
    fun `dragging moves whole positions and stops at the ends`() {
        val tracker = ReorderTracker().apply { start(1) }
        assertEquals(0, tracker.drag(9f, stepPx = 10f, lastIndex = 2))
        assertEquals(1, tracker.drag(1f, stepPx = 10f, lastIndex = 2))
        assertEquals(0, tracker.drag(50f, stepPx = 10f, lastIndex = 2))
        tracker.start(2)
        assertEquals(-2, tracker.drag(-99f, stepPx = 10f, lastIndex = 2))
    }
}
