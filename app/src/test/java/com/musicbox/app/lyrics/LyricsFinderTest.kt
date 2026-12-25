package com.musicbox.app.lyrics

import com.musicbox.app.data.DEFAULT_LYRICS_OFFSET_MS
import com.musicbox.app.data.TrackLyrics
import com.musicbox.app.track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class LyricsFinderTest {
    private val youTube = FoundLyrics("[00:01.00]youtube")
    private val lrcLib = FoundLyrics("[00:01.00]lrclib")
    private val stored = TrackLyrics("1", synced = "[00:01.00]guardada", plain = "texto", instrumental = false, offsetMs = 1_500, checkedAt = 0)

    private fun find(youTube: () -> FoundLyrics?, lrcLib: () -> FoundLyrics?, stored: TrackLyrics? = null) =
        runBlocking { LyricsFinder({ youTube() }, { lrcLib() }).find(track("1"), stored) }

    private fun fail(): FoundLyrics? = throw IOException("caída")

    @Test
    fun asksLrcLibOnlyWhenYouTubeMusicHasNone() {
        assertEquals(youTube, find({ youTube }, { error("no se debe consultar") }))
        assertEquals(lrcLib, find({ null }, { lrcLib }))
        assertEquals(lrcLib, find(::fail, { lrcLib }))
        assertNull(find({ null }, { null }))
    }

    @Test
    fun aFailureIsNotTheSameAsNotFound() {
        assertThrows(IOException::class.java) { find(::fail, { null }) }
        assertThrows(IOException::class.java) { find({ null }, ::fail) }
    }

    @Test
    fun keepsTheStoredLyricsWhenYouTubeMusicFails() {
        assertThrows(IOException::class.java) { find(::fail, { lrcLib }, stored) }
        assertEquals(lrcLib, find(::fail, { lrcLib }, stored.copy(synced = null)))
    }

    @Test
    fun replacesStoredLyricsOnlyWithOtherTimedOnes() {
        assertNull(lyricsToSave("1", stored, null))
        assertNull(lyricsToSave("1", stored, FoundLyrics(null)))
        assertNull(lyricsToSave("1", stored, FoundLyrics(stored.synced)))
        val saved = lyricsToSave("1", stored, youTube)!!
        assertEquals(youTube.synced, saved.synced)
        assertEquals(DEFAULT_LYRICS_OFFSET_MS, saved.offsetMs)
    }

    @Test
    fun keepsTheOldPlainTextWhenNothingIsFound() {
        val saved = lyricsToSave("1", stored.copy(synced = null), null)!!
        assertEquals("texto", saved.plain)
        assertEquals(false, saved.found)
        assertEquals(true, lyricsToSave("1", null, FoundLyrics(null))!!.instrumental)
    }
}
