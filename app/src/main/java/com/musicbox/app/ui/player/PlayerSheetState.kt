package com.musicbox.app.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Position of the full player sheet: 0 = folded onto the mini player, 1 = open. */
@Stable
internal class PlayerSheetState(private val scope: CoroutineScope) {
    var progress by mutableFloatStateOf(0f)
        private set
    var targetOpen = false
        private set
    var containerTop by mutableFloatStateOf(0f)
    var containerHeight by mutableFloatStateOf(0f)
    var miniPlayerTop by mutableFloatStateOf(0f)
    private var settleJob: Job? = null

    /** Travel in pixels, from the top of the mini player to the top of the screen area. */
    val travel: Float
        get() = (miniPlayerTop - containerTop).takeIf { it > 0f } ?: containerHeight.coerceAtLeast(1f)

    fun dragBy(deltaY: Float) {
        settleJob?.cancel()
        progress = (progress - deltaY / travel).coerceIn(0f, 1f)
    }

    fun settle(open: Boolean, velocityY: Float = 0f) {
        targetOpen = open
        settleJob?.cancel()
        val target = if (open) 1f else 0f
        settleJob = scope.launch {
            animate(
                initialValue = progress,
                targetValue = target,
                initialVelocity = -velocityY / travel,
                animationSpec = spring(stiffness = 380f, dampingRatio = 1f, visibilityThreshold = 0.0005f),
            ) { value, _ ->
                progress = value.coerceIn(0f, 1f)
                // A fast fling can overshoot the end: stop there, without bouncing.
                if (if (open) value >= 1f else value <= 0f) cancel()
            }
        }
    }
}
