package com.musicbox.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.theme.AppAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val THUMB_HEIGHT = 56.dp
private const val HIDE_DELAY_MS = 1_500L

/** How many items of the list fit on screen, counting the visible part of each one. */
private fun LazyListState.visibleCount(): Float {
    val layout = layoutInfo
    return layout.visibleItemsInfo.sumOf { item ->
        val shown = minOf(item.offset + item.size, layout.viewportEndOffset) - maxOf(item.offset, layout.viewportStartOffset)
        (shown.coerceAtLeast(0).toDouble() / item.size.coerceAtLeast(1))
    }.toFloat()
}

/**
 * Screen size in rows. Unlike [visibleCount] it does not change when the list header scrolls away,
 * so the thumb does not appear and disappear around the threshold.
 */
private fun LazyListState.rowsPerScreen(): Float {
    val row = layoutInfo.visibleItemsInfo.lastOrNull()?.size ?: return 0f
    return (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat() / row.coerceAtLeast(1)
}

/**
 * Draggable thumb at the side of a long list. It shows while the list moves and only then takes
 * touches, so it does not get in the way of the row menus.
 */
@Composable
internal fun FastScroller(listState: LazyListState, modifier: Modifier = Modifier) {
    val useful by remember(listState) {
        derivedStateOf { FastScrollMath.isUseful(listState.layoutInfo.totalItemsCount, listState.rowsPerScreen()) }
    }
    if (!useful) return

    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var trackHeight by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(false) }
    val thumbPx = with(LocalDensity.current) { THUMB_HEIGHT.toPx() }

    fun currentFraction(): Float {
        if (!listState.canScrollForward) return 1f
        val size = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.coerceAtLeast(1) ?: return 0f
        val position = listState.firstVisibleItemIndex + listState.firstVisibleItemScrollOffset.toFloat() / size
        return FastScrollMath.fraction(position, listState.layoutInfo.totalItemsCount, listState.visibleCount())
    }

    val active = listState.isScrollInProgress || dragging
    LaunchedEffect(active) {
        if (!active) delay(HIDE_DELAY_MS)
        visible = active
    }
    val dragState = rememberDraggableState { delta ->
        val travel = trackHeight - thumbPx
        if (travel <= 0f) return@rememberDraggableState
        dragFraction = (dragFraction + delta / travel).coerceIn(0f, 1f)
        val position = FastScrollMath.position(dragFraction, listState.layoutInfo.totalItemsCount, listState.visibleCount())
        val index = position.toInt()
        // Rows share a height, so the size of any visible one places the remainder.
        val size = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.size ?: 0
        scope.launch { listState.scrollToItem(index, ((position - index) * size).roundToInt()) }
    }

    AnimatedVisibility(visible, modifier.fillMaxHeight(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxHeight().width(32.dp).onSizeChanged { trackHeight = it.height }) {
            Box(
                Modifier
                    .offset {
                        val fraction = if (dragging) dragFraction else currentFraction()
                        IntOffset(0, (fraction * (trackHeight - thumbPx).coerceAtLeast(0f)).roundToInt())
                    }
                    .size(width = 32.dp, height = THUMB_HEIGHT)
                    .systemGestureExclusion()
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        startDragImmediately = true,
                        onDragStarted = {
                            dragFraction = currentFraction()
                            dragging = true
                        },
                        onDragStopped = { dragging = false },
                    )
                    .semantics { contentDescription = "Desplazamiento rápido" },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    Modifier.padding(end = 2.dp).size(width = if (dragging) 8.dp else 5.dp, height = THUMB_HEIGHT)
                        .background(if (dragging) AppAccent else AppAccent.copy(alpha = 0.7f), CircleShape),
                )
            }
        }
    }
}
