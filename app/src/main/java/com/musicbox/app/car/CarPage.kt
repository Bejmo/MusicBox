package com.musicbox.app.car

/** The part of a long list that is on the car screen, which takes a limited number of rows. */
internal data class CarPage<T>(val items: List<T>, val index: Int, val hasPrevious: Boolean, val hasNext: Boolean) {
    companion object {
        /** Splits [all] so that a page and its two rows to change page fit in [maxRows]. An [index] past the end gives the last page. */
        fun <T> of(all: List<T>, index: Int, maxRows: Int): CarPage<T> {
            if (all.size <= maxRows) return CarPage(all, 0, hasPrevious = false, hasNext = false)
            val size = (maxRows - 2).coerceAtLeast(1)
            val last = (all.size - 1) / size
            val page = index.coerceIn(0, last)
            return CarPage(all.drop(page * size).take(size), page, hasPrevious = page > 0, hasNext = page < last)
        }
    }
}
