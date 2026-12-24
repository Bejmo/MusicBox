package com.musicbox.app.player

import com.musicbox.app.data.MusicTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaItemsTest {
    @Test
    fun `the subtitle leaves out what is unknown`() {
        val track = MusicTrack("id", "Title", "Artist", "Album", 1L, "/file", null, year = 2016)
        assertEquals("Artist · Album · 2016", subtitleFor(track))
        assertEquals("Artist", subtitleFor(track.copy(album = "", year = null)))
    }
}
