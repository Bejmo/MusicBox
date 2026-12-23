package com.musicbox.app.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.player.PlaybackState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val SLIDE_MS = 260

/** Longest wait for a skip to change the track; at the end of the queue it never does. */
private const val SKIP_WAIT_MS = 300L

private data class ShownTrack(
    val track: MusicTrack,
    val entryId: String,
    val threadEntryIds: List<String>,
    val cursor: Int,
)

/**
 * Shows [content] for the current track. It follows horizontal swipes, which skip to the previous
 * or next one, and slides sideways whenever the track changes.
 */
@Composable
internal fun SwipeableTrack(
    playback: PlaybackState,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    content: @Composable (MusicTrack) -> Unit,
) {
    val track = playback.track ?: return
    val shown = ShownTrack(
        track = track,
        entryId = playback.thread.getOrNull(playback.threadCursor)?.entryId ?: track.id,
        threadEntryIds = remember(playback.thread) { playback.thread.map { it.entryId } },
        cursor = playback.threadCursor,
    )
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val currentActions by rememberUpdatedState(actions)
    val currentEntryId by rememberUpdatedState(shown.entryId)
    var releaseJob by remember { mutableStateOf<Job?>(null) }
    val dragState = rememberDraggableState { delta -> scope.launch { offset.snapTo(offset.value + delta) } }
    Box(
        modifier.clipToBounds().draggable(
            state = dragState,
            orientation = Orientation.Horizontal,
            onDragStarted = { releaseJob?.cancel() },
            onDragStopped = { velocity ->
                val entryBefore = currentEntryId
                val skip = swipeSkip(offset.value, velocity, threshold)
                when (skip) {
                    Skip.NEXT -> currentActions.next()
                    Skip.PREVIOUS -> currentActions.previous()
                    null -> Unit
                }
                releaseJob = scope.launch {
                    // The next track may have to be looked up: until then the old cover must not come back.
                    if (skip != null) {
                        withTimeoutOrNull(SKIP_WAIT_MS) { snapshotFlow { currentEntryId }.first { it != entryBefore } }
                    }
                    // Runs along the slide of the new track, so both move as one strip.
                    offset.animateTo(0f, tween(SLIDE_MS))
                }
            },
        ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = shown,
            modifier = Modifier.graphicsLayer { translationX = offset.value },
            contentKey = { it.entryId },
            transitionSpec = {
                val direction = if (isBackwardChange(targetState.threadEntryIds, targetState.cursor, initialState.entryId)) -1 else 1
                (slideInHorizontally(tween(SLIDE_MS)) { it * direction } togetherWith
                    slideOutHorizontally(tween(SLIDE_MS)) { -it * direction }).using(SizeTransform(clip = false))
            },
            label = "track-change",
        ) { content(it.track) }
    }
}
