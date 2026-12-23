package com.musicbox.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FastScrollMathTest {
    @Test
    fun `only long lists get a fast scroller`() {
        assertFalse(FastScrollMath.isUseful(total = 30, visible = 10f))
        assertTrue(FastScrollMath.isUseful(total = 31, visible = 10f))
        assertFalse(FastScrollMath.isUseful(total = 31, visible = 0f))
    }

    @Test
    fun `the thumb spans the scrollable items`() {
        assertEquals(0.5f, FastScrollMath.fraction(45f, total = 100, visible = 10f), 0.001f)
        assertEquals(1f, FastScrollMath.fraction(95f, total = 100, visible = 10f), 0.001f)
        assertEquals(0f, FastScrollMath.fraction(0f, total = 5, visible = 10f), 0.001f)
        assertEquals(45f, FastScrollMath.position(0.5f, total = 100, visible = 10f), 0.001f)
        assertEquals(90f, FastScrollMath.position(2f, total = 100, visible = 10f), 0.001f)
    }
}
