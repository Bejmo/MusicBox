package com.musicbox.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGesturesTest {
    @Test
    fun flingDecidesTheSheetWhateverItsPosition() {
        assertTrue(sheetOpensOnRelease(0.1f, -2_000f, 1_000f, wasOpen = false, threshold = 200f))
        assertFalse(sheetOpensOnRelease(0.9f, 2_000f, 1_000f, wasOpen = true, threshold = 200f))
    }

    @Test
    fun slowReleaseNeedsTheThresholdAwayFromRest() {
        assertFalse(sheetOpensOnRelease(0.1f, 0f, 1_000f, wasOpen = false, threshold = 200f))
        assertTrue(sheetOpensOnRelease(0.3f, 0f, 1_000f, wasOpen = false, threshold = 200f))
        assertTrue(sheetOpensOnRelease(0.9f, 0f, 1_000f, wasOpen = true, threshold = 200f))
        assertFalse(sheetOpensOnRelease(0.7f, 0f, 1_000f, wasOpen = true, threshold = 200f))
    }

    @Test
    fun swipeSkipsByDistanceOrFling() {
        assertEquals(Skip.NEXT, swipeSkip(-250f, 0f, 200f))
        assertEquals(Skip.PREVIOUS, swipeSkip(250f, 0f, 200f))
        assertEquals(Skip.NEXT, swipeSkip(-50f, -1_500f, 200f))
        assertNull(swipeSkip(-50f, 0f, 200f))
        assertNull(swipeSkip(-250f, 1_500f, 200f))
    }

    @Test
    fun changeIsBackwardWhenThePreviousEntryIsNowAhead() {
        assertTrue(isBackwardChange(listOf("a", "b"), cursor = 0, previousEntryId = "b"))
        assertFalse(isBackwardChange(listOf("a", "b"), cursor = 1, previousEntryId = "a"))
        // A track prepended before the start of the thread.
        assertTrue(isBackwardChange(listOf("new", "a"), cursor = 0, previousEntryId = "a"))
        assertFalse(isBackwardChange(listOf("b"), cursor = 0, previousEntryId = "trimmed"))
    }
}
