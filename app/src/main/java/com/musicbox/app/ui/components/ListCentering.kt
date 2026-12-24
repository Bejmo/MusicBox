package com.musicbox.app.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState

/** Brings the item to the middle of the list. */
internal suspend fun LazyListState.center(index: Int, animate: Boolean) {
    fun distance(): Float? = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        ?.let { it.offset + it.size / 2f - (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f }
    if (distance() == null) if (animate) animateScrollToItem(index) else scrollToItem(index)
    val distance = distance() ?: return
    if (animate) animateScrollBy(distance, tween(450)) else scrollBy(distance)
}
