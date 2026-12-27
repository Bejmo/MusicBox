package com.musicbox.app.player

import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Test

class UpcomingTracksTest {
    private val source = listOf(track("a"), track("b"), track("c"), track("d"))

    private fun item(id: String) = QueuedTrack(track(id), PlaybackSource.LIBRARY, null, entryId = id)

    private fun upcoming(state: PlaybackState) = UpcomingTracks.of(state, source, ShuffleCycle()).tracks.joinToString("") { it.id }

    private fun playing(id: String, repeat: RepeatMode = RepeatMode.OFF) =
        PlaybackQueue.play(PlaybackState(track = track(id), repeatMode = repeat), item(id))

    @Test
    fun `the rest of the list follows, and goes round when repeating`() {
        assertEquals("cd", upcoming(playing("b")))
        assertEquals("cdab", upcoming(playing("b", RepeatMode.ALL)))
        assertEquals("", upcoming(playing("d")))
    }

    @Test
    fun `queued songs do not move the list`() {
        val queued = PlaybackQueue.enqueue(playing("b"), item("x"))
        assertEquals("cd", upcoming(queued))
        assertEquals("cd", upcoming(PlaybackQueue.next(queued)!!))
    }

    @Test
    fun `after going back the thread comes first, unless something is queued`() {
        val back = PlaybackQueue.back(PlaybackQueue.play(playing("a"), item("c")))!!
        assertEquals("cd", upcoming(back))
        assertEquals("d", upcoming(PlaybackQueue.enqueue(back, item("x"))))
        assertEquals("c", PlaybackQueue.current(PlaybackQueue.goTo(back, "c")!!)?.entryId)
    }
}
