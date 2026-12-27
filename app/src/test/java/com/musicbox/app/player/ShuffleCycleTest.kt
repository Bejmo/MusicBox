package com.musicbox.app.player

import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShuffleCycleTest {
    private val source = listOf(track("a"), track("b"), track("c"))
    private val library = PlaybackSource.LIBRARY

    private fun cycle(played: Set<String> = emptySet()) =
        ShuffleCycle(Random(1)).apply { ensure(library, null, source, played) }

    private fun ShuffleCycle.order(anchorId: String? = null, repeatAll: Boolean = false) =
        upcoming(library, null, source, emptySet(), anchorId, repeatAll).map { it.id }

    @Test
    fun `every track plays once before the cycle ends`() {
        val cycle = cycle()
        val order = cycle.order()
        assertEquals(setOf("a", "b", "c"), order.toSet())
        order.forEachIndexed { index, id ->
            assertEquals(order.drop(index), cycle.order())
            cycle.advanceTo(id, source, order.getOrNull(index - 1), repeatAll = false)
        }
        assertTrue(cycle.order(order.last()).isEmpty())
        assertTrue(cycle.hasPlayedAll(library, null, source, emptySet(), null))
    }

    @Test
    fun `repeating all starts a new cycle without the anchor`() {
        val cycle = cycle(setOf("a", "b", "c"))
        val order = cycle.order("a", repeatAll = true)
        assertEquals(setOf("b", "c"), order.toSet())
        cycle.advanceTo(order.first(), source, "a", repeatAll = true)
        assertEquals(order.drop(1), cycle.order(order.first(), repeatAll = true))
    }

    @Test
    fun `jumping ahead skips the tracks before`() {
        val cycle = cycle()
        val order = cycle.order()
        cycle.advanceTo(order[1], source, null, repeatAll = false)
        assertEquals(order.drop(2), cycle.order())
    }

    @Test
    fun `another list gets a new order and the same one keeps it`() {
        val cycle = cycle()
        val seed = cycle.seed
        cycle.startSource(library, null)
        assertEquals(seed, cycle.seed)
        cycle.startSource(PlaybackSource.PLAYLIST, "rock")
        assertNotEquals(seed, cycle.seed)
    }

    @Test
    fun `played tracks and the order survive a save and restore`() {
        val saved = cycle(setOf("a"))
        val restored = ShuffleCycle()
        restored.restore(library, null, saved.serializedPlayedIds, saved.seed)
        assertEquals(2, restored.order().size)
        assertEquals(saved.order(), restored.order())
    }
}
