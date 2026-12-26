package com.musicbox.app.ui.player

import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView

internal data class PlayerActions(
    val open: () -> Unit,
    val toggle: () -> Unit,
    val previous: () -> Unit,
    val next: () -> Unit,
    val seekTo: (positionMs: Long) -> Unit,
    val seekBy: (offsetMs: Long) -> Unit,
    val toggleShuffle: () -> Unit,
    val cycleRepeat: () -> Unit,
    /** Ends a sheet drag, opening or closing the full player. */
    val settle: (open: Boolean, velocityY: Float) -> Unit,
)

/** The same actions, with a light vibration on the playback controls. */
@Composable
internal fun PlayerActions.withHaptics(): PlayerActions {
    val view = LocalView.current
    fun tick(action: () -> Unit): () -> Unit = {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        action()
    }
    return copy(
        toggle = tick(toggle),
        previous = tick(previous),
        next = tick(next),
        toggleShuffle = tick(toggleShuffle),
        cycleRepeat = tick(cycleRepeat),
    )
}
