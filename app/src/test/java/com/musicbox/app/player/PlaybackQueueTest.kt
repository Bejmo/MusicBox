package com.musicbox.app.player

import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PlaybackQueueTest {
    private fun item(id: String) = QueuedTrack(track(id), PlaybackSource.LIBRARY, null, entryId = id)

    private fun state(thread: String = "", cursor: Int = thread.length - 1, pending: String = "") = PlaybackState(
        track = thread.getOrNull(cursor)?.let { track(it.toString()) },
        thread = thread.map { item(it.toString()) },
        threadCursor = cursor,
        queue = pending.map { item(it.toString()) },
    )

    /** "abc|d" style: thread with the current entry in brackets, then the pending tracks. */
    private fun PlaybackState.shape(): String =
        thread.mapIndexed { index, it -> if (index == threadCursor) "[${it.entryId}]" else it.entryId }.joinToString("") +
            "|" + queue.joinToString("") { it.entryId }

    @Test
    fun `refresh replaces the edited copies everywhere`() {
        val edited = track("a", title = "Nuevo")
        val refreshed = PlaybackQueue.refresh(state("ab", cursor = 0, pending = "a"), mapOf("a" to edited))
        assertEquals(edited, refreshed.track)
        assertEquals(edited, refreshed.thread.first().track)
        assertEquals(edited, refreshed.queue.first().track)
        assertEquals("[a]b|a", refreshed.shape())
    }

    @Test
    fun `refresh without changes keeps the same state`() {
        val state = state("ab", pending = "c")
        assertSame(state, PlaybackQueue.refresh(state, mapOf("a" to track("a"))))
    }

    @Test
    fun `a song picked while behind goes to the end of the thread`() {
        val picked = PlaybackQueue.play(state("abcd", cursor = 1, pending = "p"), item("x"))
        assertEquals("abcd[x]|p", picked.shape())
    }

    @Test
    fun `the last track of the thread is not repeated`() {
        assertEquals("a[b]|", PlaybackQueue.play(state("ab", cursor = 0), item("b")).shape())
    }

    @Test
    fun `next after going back takes the pending tracks and skips the rest of the thread`() {
        var state = state("abc", cursor = 0, pending = "xy")
        state = PlaybackQueue.next(state)!!
        assertEquals("abc[x]|y", state.shape())
        state = PlaybackQueue.next(state)!!
        assertEquals("abcx[y]|", state.shape())
        assertNull(PlaybackQueue.next(state))
    }

    @Test
    fun `next walks the thread when nothing is pending`() {
        assertEquals("a[b]c|", PlaybackQueue.next(state("abc", cursor = 0))!!.shape())
        assertNull(PlaybackQueue.next(state("ab")))
    }

    @Test
    fun `back stops at the start of the thread`() {
        assertEquals("[a]b|", PlaybackQueue.back(state("ab"))!!.shape())
        assertNull(PlaybackQueue.back(state("ab", cursor = 0)))
        assertEquals("[z]ab|", PlaybackQueue.prepend(state("ab", cursor = 0), item("z")).shape())
    }

    @Test
    fun `a pending entry plays now and the rest stay pending`() {
        assertEquals("ab[y]|xz", PlaybackQueue.select(state("ab", cursor = 0, pending = "xyz"), "y")!!.shape())
    }

    @Test
    fun `only pending entries can be selected`() {
        assertNull(PlaybackQueue.select(state("abc", pending = "p"), "a"))
        assertNull(PlaybackQueue.select(state("a"), "missing"))
    }

    @Test
    fun `play next goes first and enqueue last`() {
        val state = state("ab", cursor = 0, pending = "p")
        assertEquals("[a]b|xp", PlaybackQueue.playNext(state, item("x")).shape())
        assertEquals("[a]b|px", PlaybackQueue.enqueue(state, item("x")).shape())
    }

    @Test
    fun `editing and clearing only touch pending tracks`() {
        val state = state("ab", pending = "cd")
        assertEquals("a[b]|d", PlaybackQueue.remove(state, "c")!!.shape())
        assertNull(PlaybackQueue.remove(state, "a"))
        assertEquals("a[b]|dc", PlaybackQueue.move(state, "c", 1)!!.shape())
        assertNull(PlaybackQueue.move(state, "c", -1))
        assertEquals("a[b]|", PlaybackQueue.clear(state).shape())
    }

    @Test
    fun `removed pending entries can be put back`() {
        val before = state("a", pending = "bcd").queue
        val removed = state("a", pending = "bd")
        assertEquals("[a]|bcd", PlaybackQueue.putBack(removed, before, setOf("c"))!!.shape())
        assertEquals("[a]|bcdx", PlaybackQueue.putBack(state("a", pending = "x"), before, setOf("b", "c", "d"))!!.shape())
        assertNull(PlaybackQueue.putBack(removed, before, emptySet()))
    }

    @Test
    fun `playback continues from the last track that was not queued`() {
        assertEquals("b", PlaybackQueue.afterSource(state("ab", cursor = 0, pending = "cd"))?.entryId)
        val picked = PlaybackQueue.play(state("a", pending = "cd"), item("x"))
        val queued = PlaybackQueue.next(picked)!!
        assertEquals("c", PlaybackQueue.current(queued)?.entryId)
        assertEquals("x", PlaybackQueue.afterSource(queued)?.entryId)
        // With nothing played before, the first queued one is all there is.
        assertEquals("c", PlaybackQueue.afterSource(PlaybackQueue.next(state(pending = "cd"))!!)?.entryId)
    }

    @Test
    fun `the source goes on from what is left of it when its track is deleted`() {
        val playing = PlaybackQueue.play(state("ab"), item("x"))
        assertEquals("b", PlaybackQueue.afterSource(PlaybackQueue.forget(playing, setOf("x")))?.entryId)
    }

    @Test
    fun `forgetting deleted tracks keeps the cursor in place`() {
        assertEquals("[c]d|", PlaybackQueue.forget(state("abcd", cursor = 2, pending = "a"), setOf("a", "b")).shape())
        assertEquals("[a]c|", PlaybackQueue.forget(state("abc", cursor = 1), setOf("b")).shape())
    }

    @Test
    fun `the thread is capped keeping the current entry`() {
        val full = PlaybackState(thread = List(200) { item("t$it") }, threadCursor = 0)
        val appended = PlaybackQueue.play(full, item("x"))
        assertEquals(200, appended.thread.size)
        assertEquals("t1", appended.thread.first().entryId)
        assertEquals("x", PlaybackQueue.current(appended)?.entryId)
        val prepended = PlaybackQueue.prepend(full, item("x"))
        assertEquals(200, prepended.thread.size)
        assertEquals("x", PlaybackQueue.current(prepended)?.entryId)
        assertEquals("t198", prepended.thread.last().entryId)
    }

    private fun saved(position: Int, id: String, played: Boolean) = PlaybackQueue.SavedEntry(position, item(id), played)

    @Test
    fun `a saved thread is restored with its cursor`() {
        val entries = listOf(saved(0, "a", true), saved(1, "b", true), saved(2, "c", true), saved(3, "d", false))
        assertEquals("a[b]c|d", PlaybackQueue.restore(entries, 1, item("b")).shape())
    }

    @Test
    fun `gaps left by deleted tracks do not move the cursor`() {
        val entries = listOf(saved(1, "b", true), saved(3, "d", true))
        assertEquals("b[d]|", PlaybackQueue.restore(entries, 3, item("d")).shape())
        // The playing track itself is gone.
        assertEquals("[b]d|", PlaybackQueue.restore(entries, 2, null).shape())
    }

    @Test
    fun `an old queue with the playing entry pending is converted`() {
        val entries = listOf(saved(0, "a", true), saved(1, "b", false), saved(2, "c", false))
        assertEquals("a[b]|c", PlaybackQueue.restore(entries, 1, item("b")).shape())
    }

    @Test
    fun `an old session playing outside the queue appends the track`() {
        val entries = listOf(saved(0, "a", true), saved(1, "b", false))
        assertEquals("a[x]|b", PlaybackQueue.restore(entries, 0, item("x")).shape())
        assertEquals("[x]|", PlaybackQueue.restore(emptyList(), -1, item("x")).shape())
    }
}
