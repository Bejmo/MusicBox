package com.musicbox.app.artwork

/** Part of each side that is left, at least, after trimming the bars of a YouTube thumbnail. */
internal const val YOUTUBE_MIN_CONTENT = 0.5f

/**
 * Largest power of two that a picture can be reduced by while decoding with its short side still
 * covering [target] pixels, counting only the [content] fraction that remains after cropping.
 */
internal fun artworkSampleSize(width: Int, height: Int, target: Int, content: Float = 1f): Int {
    val usable = minOf(width, height) * content
    var sampleSize = 1
    while (usable / (sampleSize * 2) >= target) sampleSize *= 2
    return sampleSize
}

/** Size whose short side is [target], or null if the picture is not bigger than that. */
internal fun artworkScaledSize(width: Int, height: Int, target: Int): Pair<Int, Int>? {
    val side = minOf(width, height)
    if (side <= target) return null
    return (width.toLong() * target / side).toInt() to (height.toLong() * target / side).toInt()
}
