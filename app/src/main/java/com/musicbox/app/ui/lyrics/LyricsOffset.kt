package com.musicbox.app.ui.lyrics

import com.musicbox.app.lyrics.LyricsSettings
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.roundToLong

private val SECONDS = Regex("[-−+]?(\\d+[.,]?\\d*|[.,]\\d+)")

internal fun offsetLabel(offsetMs: Long): String = when {
    offsetMs > 0L -> "Letra adelantada ${formatSeconds(offsetMs)} s"
    offsetMs < 0L -> "Letra retrasada ${formatSeconds(abs(offsetMs))} s"
    else -> "Letra sin desfase"
}

/** Milliseconds as seconds, with only the decimals needed: 0,5 or -1,25. */
internal fun formatSeconds(ms: Long): String =
    if (ms == 0L) "0" else BigDecimal.valueOf(ms, 3).stripTrailingZeros().toPlainString().replace('.', ',')

/** The milliseconds of some written seconds, within the limits. Null while [text] is not a number, like a lone minus sign. */
internal fun parseSeconds(text: String): Long? {
    val written = text.trim().takeIf(SECONDS::matches) ?: return null
    val ms = written.replace('−', '-').replace(',', '.').toDouble() * 1_000
    return ms.roundToLong().coerceIn(-LyricsSettings.MAX_OFFSET_MS, LyricsSettings.MAX_OFFSET_MS)
}
