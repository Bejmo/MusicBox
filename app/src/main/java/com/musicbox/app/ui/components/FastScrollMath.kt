package com.musicbox.app.ui.components

/**
 * Maps a lazy list to a scrollbar position and back. Positions are counted in items, with decimals
 * for a partly scrolled item; [visible] is how many items fit on screen.
 */
internal object FastScrollMath {
    /** Lists shorter than this many screens do not need a fast scroller. */
    private const val MIN_SCREENS = 3f

    fun isUseful(total: Int, visible: Float): Boolean = visible > 0f && total > visible * MIN_SCREENS

    /** 0 at the top of the list and 1 at its end. */
    fun fraction(position: Float, total: Int, visible: Float): Float {
        val range = total - visible
        return if (range <= 0f) 0f else (position / range).coerceIn(0f, 1f)
    }

    fun position(fraction: Float, total: Int, visible: Float): Float =
        fraction.coerceIn(0f, 1f) * (total - visible).coerceAtLeast(0f)
}
