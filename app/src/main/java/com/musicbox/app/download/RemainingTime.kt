package com.musicbox.app.download

/** Estimates how long the queue will take from the pace of the latest tracks. */
class RemainingTimeEstimator {
    private val durations = ArrayDeque<Long>()
    private var lastMarkMs = 0L

    fun start(nowMs: Long) {
        durations.clear()
        lastMarkMs = nowMs
    }

    /** Leaves out of the next track the time spent on something else until now. */
    fun mark(nowMs: Long) {
        lastMarkMs = nowMs
    }

    /** Failed tracks only move the clock on: they say nothing about how long a download takes. */
    fun trackFinished(nowMs: Long, downloaded: Boolean) {
        if (downloaded) {
            durations.addLast(nowMs - lastMarkMs)
            if (durations.size > WINDOW) durations.removeFirst()
        }
        lastMarkMs = nowMs
    }

    /** Null until there are enough tracks to tell. The median ignores a wait for the network. */
    fun remainingMs(pendingTracks: Int): Long? {
        if (durations.size < MIN_SAMPLES || pendingTracks <= 0) return null
        return durations.sorted()[durations.size / 2] * pendingTracks
    }

    private companion object {
        const val WINDOW = 15
        const val MIN_SAMPLES = 3
    }
}

/** "menos de 1 min", "12 min", "1 h 5 min". */
fun formatRemainingTime(remainingMs: Long): String {
    val minutes = (remainingMs + 30_000L) / 60_000L
    val hours = minutes / 60
    return when {
        minutes < 1 -> "menos de 1 min"
        hours == 0L -> "$minutes min"
        minutes % 60 == 0L -> "$hours h"
        else -> "$hours h ${minutes % 60} min"
    }
}
