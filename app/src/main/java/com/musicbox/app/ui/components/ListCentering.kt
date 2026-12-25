package com.musicbox.app.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import kotlin.math.abs

/** Longest way travelled in sight, in screens: from further away the list first jumps this close. */
private const val MAX_GLIDE_SCREENS = 2
private const val GLIDE_MS = 450
private const val GLIDE_MS_PER_SCREEN = 150

/** Brings the item to the middle of the list. */
internal suspend fun LazyListState.center(index: Int, animate: Boolean) {
    val visible = layoutInfo.visibleItemsInfo
    if (!animate || visible.isEmpty()) {
        if (visible.none { it.index == index }) scrollToItem(index)
        scrollBy(distanceToCenter(index))
        return
    }
    val reach = visible.size * MAX_GLIDE_SCREENS
    if (index > visible.last().index + reach) {
        scrollToItem(index - reach)
    } else if (index < visible.first().index - reach) {
        scrollToItem(index + reach - visible.size)
    }
    val screens = abs(distanceToCenter(index)) / layoutInfo.viewportSize.height.coerceAtLeast(1)
    val duration = GLIDE_MS + (GLIDE_MS_PER_SCREEN * screens.coerceAtMost(MAX_GLIDE_SCREENS.toFloat())).toInt()
    scroll {
        var done = 0f
        animate(0f, 1f, animationSpec = tween(duration)) { progress, _ ->
            // A share of what is left, so the estimate corrects itself as the real rows appear.
            if (done < 1f) scrollBy(distanceToCenter(index) * (progress - done) / (1f - done))
            done = progress
        }
    }
}

/** Pixels from the middle of the list to the item, estimated from the visible ones if it is not in sight. */
private fun LazyListState.distanceToCenter(index: Int): Float {
    val visible = layoutInfo.visibleItemsInfo
    val nearest = visible.minByOrNull { abs(it.index - index) } ?: return 0f
    val averageSize = visible.sumOf { it.size }.toFloat() / visible.size
    val middle = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
    return nearest.offset + nearest.size / 2f + (index - nearest.index) * averageSize - middle
}
