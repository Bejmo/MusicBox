package com.musicbox.app.widget

import com.musicbox.app.artwork.MAX_BACKGROUND_LUMINANCE
import com.musicbox.app.artwork.relativeLuminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetAppearanceTest {
    private val red = 0xFFE02020.toInt()

    @Test
    fun `is transparent by default`() {
        assertEquals(0, WidgetAppearance().background ushr 24)
    }

    @Test
    fun `keeps the chosen colors unless they follow the cover`() {
        val chosen = WidgetAppearance(background = 0x80123456.toInt())
        assertEquals(chosen, chosen.resolve(red))
        val following = chosen.copy(coverColors = true)
        assertEquals(following, following.resolve(null))
    }

    @Test
    fun `cover colors give an opaque dark background and light text`() {
        val resolved = WidgetAppearance(coverColors = true).resolve(red)
        assertEquals(0xFF, resolved.background ushr 24)
        assertTrue(relativeLuminance(resolved.background) <= MAX_BACKGROUND_LUMINANCE)
        assertEquals(0xFFF8D2D2.toInt(), resolved.primary)
        assertEquals(0xA6F8D2D2.toInt(), resolved.secondary)
    }

    @Test
    fun `reads hexadecimal colors with and without opacity`() {
        assertEquals(0xFF1E2A4A.toInt(), parseHexColor("1E2A4A"))
        assertEquals(0x801E2A4A.toInt(), parseHexColor(" #801e2a4a "))
        assertEquals(0, parseHexColor("00000000"))
    }

    @Test
    fun `rejects what is not a color`() {
        listOf("", "#", "12345", "1234567", "GG0000", "-12345", "123456789").forEach { assertNull(it, parseHexColor(it)) }
    }
}
