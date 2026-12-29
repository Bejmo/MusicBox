package com.musicbox.app.player

import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongTransitionTest {
    private val first = track("a").copy(album = "One")
    private val second = track("b").copy(album = "Two")

    private fun queued(id: String) = NextStep.Queued(QueuedTrack(track(id), PlaybackSource.LIBRARY, null))

    @Test
    fun `overlaps the end of the song`() {
        assertEquals(194_000L..200_000L, SongTransition.overlap(6, 200_000L, 180_000L, null))
    }

    @Test
    fun `leaves the final silence out`() {
        assertEquals(189_000L..195_000L, SongTransition.overlap(6, 200_000L, 180_000L, AudioEdges(0L, 195_000L)))
    }

    @Test
    fun `never takes more than a third of either song`() {
        assertEquals(20_000L..30_000L, SongTransition.overlap(12, 30_000L, 180_000L, null))
        assertEquals(195_000L..200_000L, SongTransition.overlap(12, 200_000L, 15_000L, null))
        assertNull(SongTransition.overlap(12, 1_000L, 180_000L, null))
    }

    @Test
    fun `an unknown duration of the next song does not count`() {
        assertEquals(194_000L..200_000L, SongTransition.overlap(6, 200_000L, 0L, null))
    }

    @Test
    fun `songs of the same album are only mixed with shuffle`() {
        val sameAlbum = second.copy(album = "One ")
        assertTrue(SongTransition.suits(queued("b"), first, second, shuffled = false))
        assertFalse(SongTransition.suits(queued("b"), first, sameAlbum, shuffled = false))
        assertTrue(SongTransition.suits(queued("b"), first, sameAlbum, shuffled = true))
    }

    @Test
    fun `songs without a known album are mixed`() {
        for (album in listOf("", "Local audio")) {
            assertTrue(SongTransition.suits(queued("b"), first.copy(album = album), second.copy(album = album), shuffled = false))
        }
    }

    @Test
    fun `a repeated song is not mixed with itself`() {
        assertFalse(SongTransition.suits(NextStep.Replay, first, first, shuffled = false))
        assertFalse(SongTransition.suits(queued("a"), first, first, shuffled = true))
    }

    @Test
    fun `the loudness stays the same all along`() {
        for (progress in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val out = SongTransition.outgoingVolume(progress)
            val into = SongTransition.incomingVolume(progress)
            assertEquals(1f, out * out + into * into, 0.001f)
        }
        assertEquals(1f, SongTransition.outgoingVolume(0f), 0.001f)
        assertEquals(1f, SongTransition.incomingVolume(1f), 0.001f)
    }

    @Test
    fun `the bass is swapped halfway`() {
        assertEquals(0f, SongTransition.incomingBass(0.3f), 0f)
        assertEquals(0.5f, SongTransition.incomingBass(0.5f), 0.001f)
        assertEquals(1f, SongTransition.incomingBass(0.7f), 0f)
    }
}
