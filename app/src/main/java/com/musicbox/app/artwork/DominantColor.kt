package com.musicbox.app.artwork

import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToInt

/** Luminance ceiling that keeps light gray text above 5:1 and accent icons above 3:1. */
internal const val MAX_BACKGROUND_LUMINANCE = 0.06

/** Luminance floor (a gray of about #303030) that lets a black cover stand out from its background. */
internal const val MIN_BACKGROUND_LUMINANCE = 0.03

/**
 * The color that stands out in a set of ARGB pixels: similar colors are grouped, saturated ones
 * weigh more than grays, and the heaviest group is averaged. Null if every pixel is transparent.
 */
internal fun dominantColor(pixels: IntArray): Int? {
    class Group {
        var weight = 0.0
        var red = 0.0
        var green = 0.0
        var blue = 0.0
    }
    val groups = HashMap<Int, Group>()
    for (pixel in pixels) {
        if (pixel ushr 24 < 128) continue
        val red = pixel shr 16 and 0xFF
        val green = pixel shr 8 and 0xFF
        val blue = pixel and 0xFF
        val max = maxOf(red, green, blue)
        val saturation = if (max == 0) 0.0 else (max - minOf(red, green, blue)).toDouble() / max
        // Very dark pixels say little about the cover, however saturated they measure.
        val weight = if (max < 40) 0.1 else 1.0 + 4.0 * saturation
        val group = groups.getOrPut((red shr 5 shl 6) or (green shr 5 shl 3) or (blue shr 5)) { Group() }
        group.weight += weight
        group.red += red * weight
        group.green += green * weight
        group.blue += blue * weight
    }
    val best = groups.values.maxByOrNull { it.weight } ?: return null
    return argb((best.red / best.weight).roundToInt(), (best.green / best.weight).roundToInt(), (best.blue / best.weight).roundToInt())
}

/** Darkens [color] keeping its hue until it is at most [maxLuminance]. */
internal fun darkenForText(color: Int, maxLuminance: Double = MAX_BACKGROUND_LUMINANCE): Int {
    val luminance = relativeLuminance(color)
    if (luminance <= maxLuminance) return color
    val factor = maxLuminance / luminance
    fun scaled(shift: Int): Int {
        // Truncated, so rounding never leaves it above the ceiling.
        return (toSrgb(toLinear(color shr shift and 0xFF) * factor) * 255).toInt().coerceIn(0, 255)
    }
    return argb(scaled(16), scaled(8), scaled(0))
}

/** Mixes [color] with white until it is at least [minLuminance]. */
internal fun lightenForCover(color: Int, minLuminance: Double = MIN_BACKGROUND_LUMINANCE): Int {
    val luminance = relativeLuminance(color)
    if (luminance >= minLuminance) return color
    val white = (minLuminance - luminance) / (1 - luminance)
    fun mixed(shift: Int): Int {
        val linear = toLinear(color shr shift and 0xFF)
        // Rounded up, so it never stays below the floor.
        return ceil(toSrgb(linear + (1 - linear) * white) * 255).toInt().coerceIn(0, 255)
    }
    return argb(mixed(16), mixed(8), mixed(0))
}

/** WCAG relative luminance, from 0 (black) to 1 (white). */
internal fun relativeLuminance(color: Int): Double =
    0.2126 * toLinear(color shr 16 and 0xFF) + 0.7152 * toLinear(color shr 8 and 0xFF) + 0.0722 * toLinear(color and 0xFF)

private fun toLinear(channel: Int): Double {
    val value = channel / 255.0
    return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
}

private fun toSrgb(linear: Double): Double =
    if (linear <= 0.0031308) linear * 12.92 else 1.055 * linear.pow(1 / 2.4) - 0.055

private fun argb(red: Int, green: Int, blue: Int): Int = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
