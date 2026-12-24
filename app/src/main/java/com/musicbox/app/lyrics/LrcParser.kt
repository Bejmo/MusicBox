package com.musicbox.app.lyrics

/** A line of synchronized lyrics. A blank [text] is an instrumental gap. */
data class LyricLine(val timeMs: Long, val text: String)

/** Reads LRC text. Lines without a time, such as the metadata tags, are ignored. */
object LrcParser {
    private val TIMED_LINE = Regex("""^\s*((?:\[\d+:\d{1,2}(?:[.:]\d{1,3})?]\s*)+)(.*)$""")
    private val TIME = Regex("""\[(\d+):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TIME = Regex("""<\d+:\d{1,2}(?:[.:]\d{1,3})?>""")

    fun parse(lrc: String): List<LyricLine> = lrc.lineSequence()
        .mapNotNull { TIMED_LINE.find(it) }
        .flatMap { match ->
            val (times, rest) = match.destructured
            val text = rest.replace(WORD_TIME, "").replace(Regex("\\s+"), " ").trim()
            TIME.findAll(times).map { LyricLine(timeMs(it), text) }
        }
        .sortedBy { it.timeMs }
        .toList()

    /** Whether [lrc] has any text with a time. */
    fun hasVerses(lrc: String): Boolean = parse(lrc).any { it.text.isNotEmpty() }

    private fun timeMs(match: MatchResult): Long {
        val (minutes, seconds, fraction) = match.destructured
        // "5", "50" and "500" are all half a second.
        return minutes.toLong() * 60_000L + seconds.toLong() * 1_000L + fraction.padEnd(3, '0').toLong()
    }
}

/** Index of the line that sounds at [positionMs], or -1 before the first one. */
fun List<LyricLine>.indexAt(positionMs: Long): Int {
    val next = binarySearch { if (it.timeMs <= positionMs) -1 else 1 }
    return -next - 2
}
