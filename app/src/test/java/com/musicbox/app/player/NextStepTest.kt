package com.musicbox.app.player

import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class NextStepTest {
    private val source = listOf(track("a"), track("b"), track("c"))

    private fun item(id: String) = QueuedTrack(track(id), PlaybackSource.LIBRARY, null, entryId = id)

    private fun playing(
        vararg thread: String,
        cursor: Int = thread.lastIndex,
        queue: List<String> = emptyList(),
        repeat: RepeatMode = RepeatMode.OFF,
        shuffle: Boolean = false,
        sleep: SleepTimerMode = SleepTimerMode.OFF,
    ) = PlaybackState(
        track = track(thread[cursor]),
        thread = thread.map(::item),
        threadCursor = cursor,
        queue = queue.map(::item),
        repeatMode = repeat,
        shuffleEnabled = shuffle,
        sleepTimerMode = sleep,
    )

    private fun decide(state: PlaybackState, naturalEnd: Boolean = true, shuffle: ShuffleCycle = ShuffleCycle(Random(1))) =
        NextStep.decide(state, naturalEnd, source, shuffle)

    private fun NextStep.trackId() = when (this) {
        is NextStep.Queued -> item.track.id
        is NextStep.FromSource -> item.track.id
        else -> null
    }

    @Test
    fun `pending tracks go before the thread ahead, and the thread before the source`() {
        assertEquals("c", decide(playing("a", "b", cursor = 0, queue = listOf("c"))).trackId())
        assertEquals("c", decide(playing("a", "c", cursor = 0)).trackId())
        assertEquals("b", decide(playing("a")).trackId())
    }

    @Test
    fun `source ends unless repeating all`() {
        assertEquals(NextStep.End, decide(playing("c")))
        assertEquals("a", decide(playing("c", repeat = RepeatMode.ALL)).trackId())
    }

    @Test
    fun `repeat one replays on a natural end only, and pending tracks win`() {
        val state = playing("a", repeat = RepeatMode.ONE)
        assertEquals(NextStep.Replay, decide(state))
        assertEquals("b", decide(state, naturalEnd = false).trackId())
        assertEquals("c", decide(playing("a", queue = listOf("c"), repeat = RepeatMode.ONE)).trackId())
    }

    @Test
    fun `sleep timers stop at their point and do not affect the next button`() {
        val endOfTrack = playing("a", queue = listOf("b"), sleep = SleepTimerMode.END_OF_TRACK)
        assertEquals(NextStep.SleepStop, decide(endOfTrack))
        assertEquals("b", decide(endOfTrack, naturalEnd = false).trackId())

        assertEquals("c", decide(playing("a", queue = listOf("c"), sleep = SleepTimerMode.END_OF_QUEUE)).trackId())
        assertEquals(NextStep.SleepStop, decide(playing("a", sleep = SleepTimerMode.END_OF_QUEUE)))

        assertEquals("c", decide(playing("b", sleep = SleepTimerMode.END_OF_SOURCE)).trackId())
        assertEquals(
            NextStep.SleepStop,
            decide(playing("c", repeat = RepeatMode.ALL, sleep = SleepTimerMode.END_OF_SOURCE)),
        )
    }

    @Test
    fun `end of source with shuffle stops once every track was heard`() {
        val shuffle = ShuffleCycle(Random(1))
        shuffle.ensure(PlaybackSource.LIBRARY, null, source, setOf("b", "c"))
        val state = playing("a", shuffle = true, repeat = RepeatMode.ALL, sleep = SleepTimerMode.END_OF_SOURCE)
        assertEquals(NextStep.SleepStop, decide(state, shuffle = shuffle))
    }

    @Test
    fun `a shuffle pick is decided once and is the one counted as played`() {
        val shuffle = ShuffleCycle(Random(1))
        shuffle.ensure(PlaybackSource.LIBRARY, null, source, setOf("a"))
        val state = playing("a", shuffle = true)
        val picked = decide(state, shuffle = shuffle).trackId()
        repeat(20) { assertEquals(picked, decide(state, naturalEnd = false, shuffle = shuffle).trackId()) }
        val upcoming = UpcomingTracks.of(state, source, shuffle)
        assertEquals(picked, upcoming.tracks.first().id)
    }

    @Test
    fun `after the queue, the list that was playing goes on where it was`() {
        val other = QueuedTrack(track("x"), PlaybackSource.PLAYLIST, "rock", entryId = "x")
        var state = PlaybackQueue.play(PlaybackState(), item("a"))
        state = PlaybackQueue.next(PlaybackQueue.enqueue(state, other))!!
        val step = decide(state) as NextStep.FromSource
        assertEquals("b", step.item.track.id)
        assertEquals(PlaybackSource.LIBRARY, step.item.sourceType)
    }
}
