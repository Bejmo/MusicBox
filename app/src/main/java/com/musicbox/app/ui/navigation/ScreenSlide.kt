package com.musicbox.app.ui.navigation

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** How long a screen takes to finish its way once the finger leaves it. */
private const val RELEASE_MS = 220

/**
 * Moves between the screens. They fade into each other, except when swiping back from the left edge:
 * the screen then follows the finger and uncovers the one it was opened from.
 */
@Stable
internal class ScreenSlide(initial: ShownScreen, private val scope: CoroutineScope) {
    val transition = SeekableTransitionState(initial)

    /** Width of the screens, in pixels. */
    var width = 1

    /** The screen being uncovered. */
    private var uncovered by mutableStateOf<ShownScreen?>(null)
    private var returning: Job? = null

    /** @param distance how far the finger has gone, in pixels. */
    suspend fun drag(previous: ShownScreen, distance: Float) {
        returning?.cancel()
        uncovered = previous
        transition.seekTo((distance / width).coerceIn(0f, 1f), previous)
    }

    /** Covers the previous screen again. */
    fun cancel(current: ShownScreen) {
        if (uncovered == null) return
        returning?.cancel()
        returning = scope.launch {
            coroutineScope {
                animate(transition.fraction, 0f, animationSpec = tween(RELEASE_MS)) { value, _ -> launch { transition.seekTo(value) } }
            }
            transition.snapTo(current)
            uncovered = null
        }
    }

    suspend fun show(screen: ShownScreen) {
        returning?.cancel()
        if (uncovered == screen) {
            transition.animateTo(screen, tween(RELEASE_MS))
        } else {
            uncovered = null
            transition.animateTo(screen)
        }
        uncovered = null
    }

    fun spec(scope: AnimatedContentTransitionScope<ShownScreen>): ContentTransform {
        val change = if (scope.targetState == uncovered) {
            // Linear, to stay under the finger. The one below comes along slower, and lights up.
            ContentTransform(
                slideInHorizontally(tween(easing = LinearEasing)) { -it / 4 } + fadeIn(tween(easing = LinearEasing), initialAlpha = 0.5f),
                slideOutHorizontally(tween(easing = LinearEasing)) { it },
            )
        } else {
            ContentTransform(fadeIn(tween(140)), fadeOut(tween(120)))
        }
        return ContentTransform(
            change.targetContentEnter,
            change.initialContentExit,
            // The screen that was opened from another one stays over it.
            targetContentZIndex = scope.targetState.depth.toFloat(),
            sizeTransform = SizeTransform(clip = false),
        )
    }
}

/** Follows [navigation], and handles Back in the screens that have the back button. */
@Composable
internal fun rememberScreenSlide(navigation: NavigationState, onBack: () -> Unit): ScreenSlide {
    val scope = rememberCoroutineScope()
    val shown = navigation.shownScreen
    val slide = remember { ScreenSlide(shown, scope) }
    val current by rememberUpdatedState(shown)
    LaunchedEffect(shown) { slide.show(shown) }
    PredictiveBackHandler(enabled = navigation.destination.hasBackButton) { events ->
        val previous = navigation.back().shownScreen
        var start: Float? = null
        try {
            events.collect { event ->
                if (event.swipeEdge != BackEventCompat.EDGE_LEFT) return@collect
                val from = start ?: event.touchX.also { start = it }
                slide.drag(previous, event.touchX - from)
            }
        } catch (_: CancellationException) {
            slide.cancel(current)
            return@PredictiveBackHandler
        }
        onBack()
    }
    return slide
}
