package com.musicbox.app.artwork

import org.junit.Assert.assertEquals
import org.junit.Test

class SquareCropTest {
    private val crop = SquareCrop(400, 200)

    @Test
    fun `starts with the largest square, in the middle`() {
        assertEquals(listOf(200f, 100f, 0f), listOf(crop.side, crop.left, crop.top))
    }

    @Test
    fun `moves with the finger and stops at the edges`() {
        // The frame is half the size of the square: 10 pixels of the screen are 20 of the picture.
        val moved = crop.gesture(frame = 100f, x = 50f, y = 50f, panX = 10f, panY = 10f, zoomChange = 1f)
        assertEquals(listOf(80f, 0f), listOf(moved.left, moved.top))
        val far = crop.gesture(frame = 100f, x = 50f, y = 50f, panX = -900f, panY = 0f, zoomChange = 1f)
        assertEquals(200f, far.left)
    }

    @Test
    fun `zooms around the fingers`() {
        val zoomed = crop.gesture(frame = 100f, x = 100f, y = 100f, panX = 0f, panY = 0f, zoomChange = 2f)
        assertEquals(listOf(100f, 200f, 100f), listOf(zoomed.side, zoomed.left, zoomed.top))
        assertEquals(crop.side, zoomed.gesture(100f, 0f, 0f, 0f, 0f, 0.01f).side)
        assertEquals(25f, crop.gesture(100f, 50f, 50f, 0f, 0f, 100f).side)
    }

    @Test
    fun `keeps the same part when the picture is turned`() {
        val corner = crop.gesture(frame = 100f, x = 0f, y = 0f, panX = 900f, panY = 0f, zoomChange = 2f)
        assertEquals(listOf(0f, 0f), listOf(corner.left, corner.top))
        // The top left corner goes to the top right one.
        val turned = corner.turned()
        assertEquals(listOf(100f, 0f, 100f), listOf(turned.left, turned.top, turned.side))
        assertEquals(corner, turned.turned().turned().turned())
    }
}
