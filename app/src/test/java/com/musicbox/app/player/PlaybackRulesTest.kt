package com.musicbox.app.player

import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackRulesTest {
    private val source = listOf(track("a"), track("b"))

    @Test
    fun `repeat cycles off, all, one`() {
        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())
        assertEquals(RepeatMode.OFF, RepeatMode.fromStorage(99))
    }

    @Test
    fun `next wraps only when repeating all`() {
        assertEquals("b", SourceOrder.next(source, "a", repeatAll = false)?.id)
        assertNull(SourceOrder.next(source, "b", repeatAll = false))
        assertEquals("a", SourceOrder.next(source, "b", repeatAll = true)?.id)
    }

    @Test
    fun `previous wraps only when repeating all`() {
        assertEquals("a", SourceOrder.previous(source, "b", repeatAll = false)?.id)
        assertNull(SourceOrder.previous(source, "a", repeatAll = false))
        assertEquals("b", SourceOrder.previous(source, "a", repeatAll = true)?.id)
    }
}
