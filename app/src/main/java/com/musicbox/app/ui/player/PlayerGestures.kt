package com.musicbox.app.ui.player

/** Release speed, in pixels per second, that counts as a fling. */
internal const val FLING_VELOCITY = 1_000f

/**
 * Whether a released sheet ends open. A fling decides; otherwise it has to be dragged [threshold]
 * pixels away from where it rested. Negative velocity is upwards.
 */
internal fun sheetOpensOnRelease(
    progress: Float,
    velocityY: Float,
    travel: Float,
    wasOpen: Boolean,
    threshold: Float,
): Boolean = when {
    velocityY <= -FLING_VELOCITY -> true
    velocityY >= FLING_VELOCITY -> false
    wasOpen -> (1f - progress) * travel < threshold
    else -> progress * travel >= threshold
}

internal enum class Skip { PREVIOUS, NEXT }

/** What a released horizontal swipe asks for. Dragging to the left brings the next track. */
internal fun swipeSkip(offsetX: Float, velocityX: Float, threshold: Float): Skip? = when {
    // A fling back the way it came cancels the swipe.
    offsetX < 0f && (velocityX <= -FLING_VELOCITY || (offsetX <= -threshold && velocityX < FLING_VELOCITY)) -> Skip.NEXT
    offsetX > 0f && (velocityX >= FLING_VELOCITY || (offsetX >= threshold && velocityX > -FLING_VELOCITY)) -> Skip.PREVIOUS
    else -> null
}

/**
 * Whether changing from [previousEntryId] to the entry at [cursor] goes back: the one left behind
 * is now further along the thread.
 */
internal fun isBackwardChange(threadEntryIds: List<String>, cursor: Int, previousEntryId: String?): Boolean =
    threadEntryIds.indexOf(previousEntryId) > cursor
