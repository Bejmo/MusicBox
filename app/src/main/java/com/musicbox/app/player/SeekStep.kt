package com.musicbox.app.player

/** How far each jump goes while the previous or next button is held. */
internal const val SEEK_STEP_MS = 5_000L

/** Kept free at the end, longer than the wait between jumps, so that holding never changes the song. */
internal const val SEEK_END_MARGIN_MS = 2_000L

/** Where a jump of [offsetMs] lands: inside the track and always short of its end. */
internal fun seekStepTarget(positionMs: Long, offsetMs: Long, durationMs: Long): Long =
    (positionMs + offsetMs).coerceIn(0L, (durationMs - SEEK_END_MARGIN_MS).coerceAtLeast(0L))
