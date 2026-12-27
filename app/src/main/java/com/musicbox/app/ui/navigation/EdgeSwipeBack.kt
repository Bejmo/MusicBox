package com.musicbox.app.ui.navigation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlin.math.abs

/** How far from the left edge the swipe can start. */
private val EDGE_WIDTH = 24.dp

/** All the height of an edge that Android lets an app take from its own back gesture. */
private val EXCLUDED_HEIGHT = 200.dp

/** Released faster than this (per second) it goes back, or stays, whatever the distance. */
private val FLING_VELOCITY = 400.dp

/**
 * Swiping from the left edge goes back, through the same handlers as the Back of the system: an open search or selection is closed first.
 * With the gesture navigation of Android it takes the middle of the edge; the rest is the gesture of the system.
 */
@Composable
internal fun Modifier.edgeSwipeBack(enabled: Boolean): Modifier {
    val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    val input = remember { DirectNavigationEventInput() }
    DisposableEffect(dispatcher) {
        dispatcher?.addInput(input)
        onDispose { dispatcher?.removeInput(input) }
    }
    if (!enabled || dispatcher == null) return this
    val systemGestures = WindowInsets.systemGestures.getLeft(LocalDensity.current, LocalLayoutDirection.current) > 0
    val density = LocalDensity.current
    return systemGestureExclusion { density.excludedEdge(it.size.toSize()) }.pointerInput(systemGestures) {
        awaitEachGesture {
            // Seen before the content, whose rows are also swiped to the right.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.position.x > EDGE_WIDTH.toPx()) return@awaitEachGesture
            if (systemGestures && !excludedEdge(size.toSize()).contains(down.position)) return@awaitEachGesture
            val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
            var swiping = false
            var completed = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        // It comes already consumed when the gesture is taken away from the app.
                        if (swiping && !change.isConsumed) {
                            change.consume()
                            val speed = velocity.calculateVelocity().x
                            completed = if (abs(speed) >= FLING_VELOCITY.toPx()) speed > 0f else change.position.x - down.position.x > size.width / 2f
                        }
                        break
                    }
                    velocity.addPosition(change.uptimeMillis, change.position)
                    val moved = change.position - down.position
                    val event = NavigationEvent(
                        swipeEdge = NavigationEvent.EDGE_LEFT,
                        progress = (moved.x / size.width).coerceIn(0f, 1f),
                        touchX = change.position.x,
                        touchY = change.position.y,
                    )
                    if (swiping) {
                        input.backProgressed(event)
                    } else {
                        // A long press already did something else with this finger.
                        if (change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) break
                        if (moved.getDistance() < viewConfiguration.touchSlop) continue
                        if (moved.x <= abs(moved.y)) break
                        swiping = true
                        input.backStarted(event)
                    }
                    change.consume()
                }
            } finally {
                if (swiping) if (completed) input.backCompleted() else input.backCancelled()
            }
        }
    }
}

private fun Density.excludedEdge(size: Size): Rect {
    val height = EXCLUDED_HEIGHT.toPx().coerceAtMost(size.height)
    return Rect(Offset(0f, (size.height - height) / 2f), Size(EDGE_WIDTH.toPx(), height))
}
