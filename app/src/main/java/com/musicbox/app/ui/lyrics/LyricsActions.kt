package com.musicbox.app.ui.lyrics

internal data class LyricsActions(
    val toggleVerse: () -> Unit,
    val open: () -> Unit,
    val close: () -> Unit,
    val retry: () -> Unit,
    val shift: (deltaMs: Long) -> Unit,
    val resetOffset: () -> Unit,
)
