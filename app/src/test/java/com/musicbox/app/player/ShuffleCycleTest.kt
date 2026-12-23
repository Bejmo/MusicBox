package com.musicbox.app.player

import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShuffleCycleTest {
    private val source = listOf(track("a"), track("b"), track("c"))
    private val library = PlaybackSource.LIBRARY

    private fun cycle(played: Set<String> = emptySet()) =
        ShuffleCycle(Random(1)).apply { ensure(library, null, source, played) }

    @Test
    fun `every track plays once before the cycle ends`() {
        val cycle = cycle()
        val picked = List(3) { cycle.takeNext(source, null, repeatAll = false)!!.id }
        assertEquals(setOf("a", "b", "c"), picked.toSet())
        assertNull(cycle.takeNext(source, picked.last(), repeatAll = false))
        assertTrue(cycle.hasPlayedAll(library, null, source, emptySet(), null))
    }

    @Test
    fun `repeating all starts a new cycle without the anchor`() {
        val cycle = cycle(setOf("a", "b", "c"))
        val next = cycle.takeNext(source, anchorId = "a", repeatAll = true)
        assertNotNull(next)
        assertTrue(next!!.id != "a")
    }

    @Test
    fun `peek does not mark tracks as played`() {
        val cycle = cycle(setOf("a", "b"))
        assertEquals("c", cycle.peek(library, null, source, emptySet(), "a", repeatAll = false)?.id)
        assertEquals("c", cycle.takeNext(source, "a", repeatAll = false)?.id)
    }

    @Test
    fun `played tracks survive a save and restore`() {
        val restored = ShuffleCycle()
        restored.restore(library, null, cycle(setOf("a", "b")).serializedPlayedIds)
        assertEquals("c", restored.takeNext(source, null, repeatAll = false)?.id)
    }
}
