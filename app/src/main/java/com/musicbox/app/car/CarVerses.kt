package com.musicbox.app.car

import com.musicbox.app.lyrics.LyricLine
import com.musicbox.app.lyrics.indexAt

/** The verse that sounds and the one that comes after it, which is empty at the end of the song. */
internal data class CarVerse(val current: String, val next: String)

/**
 * Lyrics cut to what fits in the car player, which has room for one line of the next verse.
 * The times inside a long verse are not known: they are shared out by length.
 */
internal class CarVerses(lines: List<LyricLine>) {
    private val pieces = lines.flatMapIndexed { index, line -> cut(line, lines.getOrNull(index + 1)?.timeMs) }

    fun at(positionMs: Long): CarVerse {
        val index = pieces.indexAt(positionMs)
        val next = (index + 1..pieces.lastIndex).firstOrNull { pieces[it].text.isNotEmpty() }
        return CarVerse(
            current = pieces.getOrNull(index)?.text.orEmpty().ifEmpty { GAP },
            next = next?.let { pieces[it].text }.orEmpty(),
        )
    }

    private fun cut(line: LyricLine, endMs: Long?): List<LyricLine> {
        val texts = halve(line.text)
        if (texts.size == 1) return listOf(line)
        val sungMs = line.text.length * MS_PER_CHARACTER
        val durationMs = if (endMs == null) sungMs else minOf(sungMs, endMs - line.timeMs)
        var before = 0
        return texts.map { text ->
            LyricLine(line.timeMs + durationMs * before / line.text.length, text).also { before += text.length + 1 }
        }
    }

    /** Cuts at the space closest to the middle until each part fits. */
    private fun halve(text: String): List<String> {
        if (text.length <= MAX_CHARACTERS) return listOf(text)
        val middle = text.length / 2
        val space = text.indices.filter { text[it] == ' ' }.minByOrNull { kotlin.math.abs(it - middle) } ?: return listOf(text)
        return halve(text.substring(0, space)) + halve(text.substring(space + 1))
    }

    private companion object {
        const val GAP = "♪"
        const val MAX_CHARACTERS = 44

        /** So that a verse followed by a long silence does not take all of it. */
        const val MS_PER_CHARACTER = 100L
    }
}
