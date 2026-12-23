package com.musicbox.app.ui.player

internal data class PlayerActions(
    val open: () -> Unit,
    val toggle: () -> Unit,
    val previous: () -> Unit,
    val next: () -> Unit,
    val seekTo: (positionMs: Long) -> Unit,
    val toggleShuffle: () -> Unit,
    val cycleRepeat: () -> Unit,
    /** Ends a sheet drag, opening or closing the full player. */
    val settle: (open: Boolean, velocityY: Float) -> Unit,
)
