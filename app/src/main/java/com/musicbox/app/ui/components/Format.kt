package com.musicbox.app.ui.components

import com.musicbox.app.data.MusicTrack
import java.io.File

/** Milliseconds as m:ss. */
internal fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs.coerceAtLeast(0) / 1000
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}

/** Sum of the known durations. */
internal fun totalDurationMs(tracks: List<MusicTrack>): Long = tracks.sumOf { it.durationMs.coerceAtLeast(0L) }

/** What the audio on the phone takes. A song that is twice in the list has one file. Reads the disk. */
internal fun totalSizeBytes(tracks: List<MusicTrack>): Long =
    tracks.mapTo(HashSet()) { it.filePath }.sumOf { if (it.isEmpty()) 0L else File(it).length() }

/** Length of a whole list: hours and minutes, or seconds under a minute. */
internal fun formatTotalDuration(durationMs: Long): String {
    val totalSeconds = durationMs.coerceAtLeast(0) / 1000
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    return when {
        hours > 0 -> "$hours h $minutes min"
        minutes > 0 -> "$minutes min"
        else -> "$totalSeconds s"
    }
}

internal fun songCount(count: Int): String = if (count == 1) "1 canción" else "$count canciones"
