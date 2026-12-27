package com.musicbox.app.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DominantColorTest {
    private val red = 0xFFC81E1E.toInt()
    private val gray = 0xFF808080.toInt()

    @Test
    fun saturatedColorWinsOverAComparableAmountOfGray() {
        assertEquals(red, dominantColor(IntArray(10) { if (it < 4) red else gray }))
    }

    @Test
    fun transparentPixelsAreIgnored() {
        assertNull(dominantColor(intArrayOf(0x00FF0000)))
        assertEquals(gray, dominantColor(intArrayOf(0x00FF0000, 0x00FF0000, gray)))
    }

    @Test
    fun darkenedColorsStayUnderTheLuminanceCeiling() {
        for (color in listOf(0xFFFFFFFF.toInt(), 0xFFFFFF00.toInt(), red, gray)) {
            assertTrue(relativeLuminance(darkenForText(color)) <= MAX_BACKGROUND_LUMINANCE)
        }
    }

    @Test
    fun darkColorsAreLeftAsTheyAre() {
        val dark = 0xFF101820.toInt()
        assertEquals(dark, darkenForText(dark))
    }

    @Test
    fun almostBlackColorsAreLightenedBetweenTheFloorAndTheCeiling() {
        for (color in listOf(0xFF000000.toInt(), 0xFF101820.toInt(), 0xFF000040.toInt())) {
            assertTrue(relativeLuminance(lightenForCover(color)) in MIN_BACKGROUND_LUMINANCE..MAX_BACKGROUND_LUMINANCE)
        }
        assertEquals(gray, lightenForCover(gray))
    }
}
