package com.musicbox.app.artwork

/**
 * The square of a picture that is chosen for a cover, in pixels of the picture. It never goes out of it.
 *
 * @param zoom 1 is the largest square that fits.
 */
internal data class SquareCrop(
    val width: Int,
    val height: Int,
    val zoom: Float = 1f,
    val centerX: Float = width / 2f,
    val centerY: Float = height / 2f,
) {
    val side: Float get() = minOf(width, height) / zoom
    val left: Float get() = centerX - side / 2
    val top: Float get() = centerY - side / 2

    /**
     * After a gesture over a frame of [frame] pixels that shows the square. What was under the fingers follows them.
     *
     * @param x and [y], where the fingers are now, from the corner of the frame.
     */
    fun gesture(frame: Float, x: Float, y: Float, panX: Float, panY: Float, zoomChange: Float): SquareCrop {
        val before = side / frame
        val next = copy(zoom = (zoom * zoomChange).coerceIn(1f, MAX_ZOOM))
        val after = next.side / frame
        return next.centeredAt(
            left + (x - panX) * before - x * after + next.side / 2,
            top + (y - panY) * before - y * after + next.side / 2,
        )
    }

    /** The same square once the picture is turned a quarter clockwise. */
    fun turned() = SquareCrop(width = height, height = width, zoom = zoom, centerX = height - centerY, centerY = centerX)

    private fun centeredAt(x: Float, y: Float) =
        copy(centerX = x.coerceIn(side / 2, width - side / 2), centerY = y.coerceIn(side / 2, height - side / 2))

    private companion object {
        const val MAX_ZOOM = 8f
    }
}
