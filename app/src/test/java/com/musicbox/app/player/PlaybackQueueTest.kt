package com.musicbox.app.player

import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQueueTest {
    private fun queued(id: String, completed: Boolean = false) =
        QueuedTrack(track(id), PlaybackSource.LIBRARY, null, completed, entryId = id)

    private fun state(vararg ids: String, playing: String? = null, cursor: Int = -1) = PlaybackState(
        track = playing?.let { track(it) },
        queue = ids.map { queued(it) },
        queueCursor = cursor,
    )

    private fun PlaybackQueue.Change.ids() = queue.map { it.entryId }

    @Test
    fun `the playing track wins over a stale cursor`() {
        assertEquals(2, PlaybackQueue.effectiveCursor(state("a", "b", "c", playing = "c", cursor = 0)))
    }

    @Test
    fun `play next inserts after the current entry and enqueue appends`() {
        val state = state("a", "b", playing = "a", cursor = 0)
        assertEquals(listOf("a", "x", "b"), PlaybackQueue.insert(state, queued("x"), afterCurrent = true).ids())
        assertEquals(listOf("a", "b", "x"), PlaybackQueue.insert(state, queued("x"), afterCurrent = false).ids())
    }

    @Test
    fun `selecting an entry can move it next to the cursor`() {
        val change = PlaybackQueue.select(state("a", "b", "c", playing = "a", cursor = 0), "c", moveToNextPosition = true)!!
        assertEquals(listOf("a", "c", "b"), change.ids())
        assertEquals(1, change.cursor)
        assertNull(PlaybackQueue.select(state("a"), "missing", moveToNextPosition = true))
    }

    @Test
    fun `removing an earlier entry shifts the cursor back`() {
        val change = PlaybackQueue.remove(state("a", "b", "c", playing = "b", cursor = 1), "a")!!
        assertEquals(listOf("b", "c"), change.ids())
        assertEquals(0, change.cursor)
    }

    @Test
    fun `forgetting deleted tracks keeps the cursor on the same track`() {
        val change = PlaybackQueue.forget(state("a", "b", "c", playing = "c", cursor = 2), setOf("a"))
        assertEquals(listOf("b", "c"), change.ids())
        assertEquals(1, change.cursor)
    }

    @Test
    fun `moving keeps the cursor on the playing entry`() {
        val change = PlaybackQueue.move(state("a", "b", "c", playing = "a", cursor = 0), "a", 2)!!
        assertEquals(listOf("b", "c", "a"), change.ids())
        assertEquals(2, change.cursor)
        assertNull(PlaybackQueue.move(state("a", "b"), "a", -1))
    }

    @Test
    fun `completing marks only the current entry`() {
        val state = PlaybackQueue.completeCurrent(state("a", "b", playing = "b", cursor = 1))
        assertTrue(state.queue[1].isCompleted)
        assertEquals(false, state.queue[0].isCompleted)
    }

    @Test
    fun `playback continues after the queue tail or from the current source`() {
        val state = state("a", "b", playing = "a", cursor = 0)
        assertEquals("b", PlaybackQueue.continuation(state, PlaybackQueue.Change(state.queue, 0)).anchorTrackId)
        assertEquals("a", PlaybackQueue.continuation(state, PlaybackQueue.Change(emptyList(), -1)).anchorTrackId)
    }
}
