package com.musicbox.app.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.theme.AppAccent
import kotlinx.coroutines.launch

/** Lets a row highlight itself while its handle is dragged. */
internal class ReorderState {
    var isDragging by mutableStateOf(false)
}

@Composable
internal fun rememberReorderState(itemKey: Any): ReorderState = remember(itemKey) { ReorderState() }

/**
 * Drag handle that reorders a LazyColumn item and scrolls the list near its edges.
 *
 * @param itemKey the LazyColumn key of the row.
 * @param stepHeight drag distance that moves the item one position.
 * @param onMove receives the positions moved; negative is up.
 */
@Composable
internal fun ReorderHandle(
    state: ReorderState,
    listState: LazyListState,
    itemKey: Any,
    index: Int,
    itemCount: Int,
    stepHeight: Dp,
    label: String,
    scrollFraction: Float = 1f,
    onMove: (steps: Int) -> Unit,
) {
    val stepPx = with(LocalDensity.current) { stepHeight.toPx() }
    val scope = rememberCoroutineScope()
    val currentIndex by rememberUpdatedState(index)
    val currentOnMove by rememberUpdatedState(onMove)
    val tracker = remember(itemKey) { ReorderTracker() }
    Box(
        Modifier.size(42.dp)
            .pointerInput(itemKey, itemCount, stepPx) {
                detectDragGestures(
                    onDragStart = {
                        state.isDragging = true
                        tracker.start(currentIndex)
                    },
                    onDragEnd = { state.isDragging = false },
                    onDragCancel = { state.isDragging = false },
                    onDrag = { change, amount ->
                        change.consume()
                        val steps = tracker.drag(amount.y, stepPx, itemCount - 1)
                        if (steps != 0) currentOnMove(steps)
                        val layout = listState.layoutInfo
                        val item = layout.visibleItemsInfo.firstOrNull { it.key == itemKey }
                        when {
                            item == null -> Unit
                            item.offset < layout.viewportStartOffset + stepPx ->
                                scope.launch { listState.scrollBy(-stepPx * scrollFraction) }
                            item.offset + item.size > layout.viewportEndOffset - stepPx ->
                                scope.launch { listState.scrollBy(stepPx * scrollFraction) }
                        }
                    },
                )
            }
            .semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        MusicBoxIcon(MusicBoxIcon.DragHandle, tint = if (state.isDragging) AppAccent else Color.LightGray, size = 24.dp)
    }
}
