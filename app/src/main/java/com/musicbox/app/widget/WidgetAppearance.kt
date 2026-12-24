package com.musicbox.app.widget

import com.musicbox.app.artwork.darkenForText

/** Colors (ARGB) and options of the home screen widget. The defaults are repeated in `widget_playback.xml`. */
data class WidgetAppearance(
    val background: Int = 0x00000000,
    val primary: Int = 0xFFD4C1AC.toInt(),
    val secondary: Int = 0x80D4C1AC.toInt(),
    val hideCover: Boolean = false,
    val coverColors: Boolean = false,
) {
    /** The appearance to draw once the dominant color of the cover is known. */
    internal fun resolve(coverColor: Int?): WidgetAppearance {
        if (!coverColors || coverColor == null) return this
        val light = lighten(coverColor)
        return copy(background = darkenForText(coverColor), primary = light, secondary = withAlpha(light, 0xA6))
    }
}

internal fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

/** Mixes [color] with four parts of white, so that it reads over the darkened cover color. */
private fun lighten(color: Int): Int {
    fun channel(shift: Int) = ((color shr shift and 0xFF) + 4 * 0xFF) / 5 shl shift
    return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
}

/** Reads `RRGGBB` or `AARRGGBB`, with or without `#`. Null if it is not a color. */
internal fun parseHexColor(text: String): Int? {
    val digits = text.trim().removePrefix("#")
    if (digits.any { it !in '0'..'9' && it.lowercaseChar() !in 'a'..'f' }) return null
    return when (digits.length) {
        6 -> withAlpha(digits.toInt(16), 0xFF)
        8 -> digits.toLong(16).toInt()
        else -> null
    }
}
