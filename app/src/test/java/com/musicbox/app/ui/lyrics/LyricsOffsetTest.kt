package com.musicbox.app.ui.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsOffsetTest {
    @Test
    fun `reads the seconds with a comma or a point and either minus sign`() {
        assertEquals(350L, parseSeconds("0,35"))
        assertEquals(-1_200L, parseSeconds("-1.2"))
        assertEquals(-1_200L, parseSeconds("−1,2"))
        assertEquals(500L, parseSeconds(",5"))
        assertEquals(2_000L, parseSeconds("2,"))
    }

    @Test
    fun `ignores what is not a number yet`() {
        listOf("", "-", ",", "1,2,3", "NaN", "1e3", "5f").forEach { assertNull(it, parseSeconds(it)) }
    }

    @Test
    fun `keeps to a minute each way`() {
        assertEquals(60_000L, parseSeconds("100"))
        assertEquals(-60_000L, parseSeconds("-999"))
    }

    @Test
    fun `shows only the decimals needed`() {
        assertEquals("0", formatSeconds(0L))
        assertEquals("10", formatSeconds(10_000L))
        assertEquals("-0,35", formatSeconds(-350L))
        assertEquals("Letra retrasada 0,1 s", offsetLabel(-100L))
        assertEquals("Letra adelantada 0,5 s", offsetLabel(500L))
        assertEquals("Letra sin desfase", offsetLabel(0L))
    }
}
