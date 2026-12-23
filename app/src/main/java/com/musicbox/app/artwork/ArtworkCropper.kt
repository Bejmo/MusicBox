package com.musicbox.app.artwork

import android.graphics.Bitmap

internal fun cropYouTubeArtwork(bitmap: Bitmap): Bitmap {
    var left = 0
    var top = 0
    var right = bitmap.width
    var bottom = bitmap.height
    val maxTrimX = (bitmap.width * 0.24f).toInt()
    val maxTrimY = (bitmap.height * 0.24f).toInt()

    fun nearlyUniformEdge(isRow: Boolean, edge: Int, start: Int, end: Int): Boolean {
        val length = end - start
        if (length <= 0) return false
        val reference = if (isRow) bitmap.getPixel(start, edge) else bitmap.getPixel(edge, start)
        val step = (length / 72).coerceAtLeast(1)
        var matches = 0
        var samples = 0
        var position = start
        while (position < end) {
            val color = if (isRow) bitmap.getPixel(position, edge) else bitmap.getPixel(edge, position)
            val difference = maxOf(
                kotlin.math.abs(android.graphics.Color.red(color) - android.graphics.Color.red(reference)),
                kotlin.math.abs(android.graphics.Color.green(color) - android.graphics.Color.green(reference)),
                kotlin.math.abs(android.graphics.Color.blue(color) - android.graphics.Color.blue(reference)),
            )
            if (difference <= 18) matches++
            samples++
            position += step
        }
        return samples > 0 && matches.toFloat() / samples >= 0.94f
    }

    while (top < maxTrimY && bottom - top > bitmap.height * 0.52f && nearlyUniformEdge(true, top, left, right)) top++
    while (bitmap.height - bottom < maxTrimY && bottom - top > bitmap.height * 0.52f && nearlyUniformEdge(true, bottom - 1, left, right)) bottom--
    while (left < maxTrimX && right - left > bitmap.width * 0.52f && nearlyUniformEdge(false, left, top, bottom)) left++
    while (bitmap.width - right < maxTrimX && right - left > bitmap.width * 0.52f && nearlyUniformEdge(false, right - 1, top, bottom)) right--

    val contentWidth = right - left
    val contentHeight = bottom - top
    val side = minOf(contentWidth, contentHeight)
    if (side <= 0) return bitmap
    val cropLeft = left + (contentWidth - side) / 2
    val cropTop = top + (contentHeight - side) / 2
    return Bitmap.createBitmap(bitmap, cropLeft, cropTop, side, side)
}

internal fun cropArtworkToSquare(bitmap: Bitmap): Bitmap {
    val side = minOf(bitmap.width, bitmap.height)
    val left = (bitmap.width - side) / 2
    val top = (bitmap.height - side) / 2
    return Bitmap.createBitmap(bitmap, left, top, side, side)
}
