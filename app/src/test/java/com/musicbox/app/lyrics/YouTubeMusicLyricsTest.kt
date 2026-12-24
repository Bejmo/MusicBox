package com.musicbox.app.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeMusicLyricsTest {
    private fun response(vararg lines: String) =
        """{"contents":{"items":[{"other":1},{"model":{"timedLyricsData":[${lines.joinToString(",")}]}}]}}"""

    private fun line(text: String, startMs: Long) =
        """{"lyricLine":"$text","cueRange":{"startTimeMilliseconds":"$startMs","endTimeMilliseconds":"${startMs + 10}"}}"""

    @Test
    fun convertsTheTimedLines() {
        val lrc = YouTubeMusicLyrics.toLrc(response(line("♪", 0), line("No tengo 30 años", 14_970), line("Fin", 3_605_007)))
        assertEquals("[00:00.000]\n[00:14.970]No tengo 30 años\n[60:05.007]Fin", lrc)
        assertEquals(listOf(0L, 14_970L, 3_605_007L), LrcParser.parse(lrc!!).map { it.timeMs })
    }

    @Test
    fun rejectsLyricsWithoutTimesOrText() {
        assertNull(YouTubeMusicLyrics.toLrc(response("""{"lyricLine":"Look at the stars"}""")))
        assertNull(YouTubeMusicLyrics.toLrc(response(line("♪", 0))))
        assertNull(YouTubeMusicLyrics.toLrc("""{"contents":{"messageRenderer":{}}}"""))
    }

    @Test
    fun findsTheLyricsTab() {
        assertEquals("MPLYt_abc-1", YouTubeMusicLyrics.lyricsId("""{"a":{"browseId":"MPREb_x"},"b":[{"browseId": "MPLYt_abc-1"}]}"""))
        assertNull(YouTubeMusicLyrics.lyricsId("""{"browseId":"MPREb_x"}"""))
    }
}
