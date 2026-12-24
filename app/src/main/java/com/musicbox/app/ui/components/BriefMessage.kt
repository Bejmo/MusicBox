package com.musicbox.app.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** How long the messages that only inform stay on screen. */
internal const val BRIEF_MESSAGE_MS = 3_000L

private class BriefMessage(override val message: String) : SnackbarVisuals {
    override val actionLabel: String? = null
    override val withDismissAction = false
    override val duration = SnackbarDuration.Indefinite
}

/** Material only offers 4 or 10 seconds. The time counts from when the message appears, not while it waits for another. */
internal suspend fun SnackbarHostState.showBriefMessage(text: String) = coroutineScope {
    val visuals = BriefMessage(text)
    val timer = launch {
        val shown = snapshotFlow { currentSnackbarData }.first { it?.visuals === visuals }
        delay(BRIEF_MESSAGE_MS)
        shown?.dismiss()
    }
    showSnackbar(visuals)
    timer.cancel()
}
