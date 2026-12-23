package com.musicbox.app.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.EmptyState
import com.musicbox.app.ui.queue.QueueActions

/**
 * Cover, track details and controls, with the queue as a bottom panel.
 * Dragging down closes the sheet; dragging up reveals the queue.
 */
@Composable
internal fun FullPlayer(
    playback: PlaybackState,
    sheet: PlayerSheetState,
    actions: PlayerActions,
    isFavorite: Boolean,
    onFavorite: (MusicTrack) -> Unit,
    queueVisible: Boolean,
    onQueueVisibleChange: (Boolean) -> Unit,
    queueActions: QueueActions,
    queueAfterText: String,
) {
    val track = playback.track
    if (track == null) {
        EmptyState("Reproduce una canción para abrir el reproductor")
        return
    }
    val dragThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    val dragLimit = with(LocalDensity.current) { 420.dp.toPx() }
    val currentOnSettle by rememberUpdatedState(actions.settle)
    val currentOnQueueVisibleChange by rememberUpdatedState(onQueueVisibleChange)
    var dragOffsetY by remember(track.id) { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { delta ->
        if (dragOffsetY < 0f || (delta < 0f && sheet.progress >= 1f)) {
            dragOffsetY = (dragOffsetY + delta).coerceIn(-dragLimit, 0f)
        } else {
            sheet.dragBy(delta)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val playerHeightFraction by animateFloatAsState(
            targetValue = if (queueVisible) 0.68f else 1f,
            animationSpec = tween(220),
            label = "player-height-with-queue",
        )
        val artworkSizeDp by animateDpAsState(
            targetValue = if (queueVisible) (maxHeight.value * 0.22f).coerceIn(140f, 190f).dp else 340.dp,
            animationSpec = tween(220),
            label = "player-artwork-with-queue",
        )
        Column(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(playerHeightFraction).align(Alignment.TopCenter)
                .graphicsLayer { translationY = dragOffsetY }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    enabled = !queueVisible,
                    onDragStopped = { velocity ->
                        val showQueue = dragOffsetY <= -dragThreshold || velocity <= -1_000f
                        if (sheet.progress < 1f) {
                            val close = velocity >= 1_000f || (velocity > -1_000f && (1f - sheet.progress) * sheet.travel >= dragThreshold)
                            currentOnSettle(!close, velocity)
                        } else if (showQueue) {
                            currentOnQueueVisibleChange(true)
                            animate(
                                initialValue = dragOffsetY,
                                targetValue = 0f,
                                animationSpec = tween(150),
                            ) { value, _ -> dragOffsetY = value }
                        } else {
                            animate(
                                initialValue = dragOffsetY,
                                targetValue = 0f,
                                animationSpec = spring(stiffness = 280f, dampingRatio = 0.88f),
                            ) { value, _ -> dragOffsetY = value }
                        }
                    },
                )
                .padding(horizontal = 16.dp, vertical = if (queueVisible) 4.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            key(track.id) { Artwork(track, artworkSizeDp.value.toInt()) }
            TrackDetails(track, isFavorite, onFavorite)
            SeekBar(track, playback.positionMs, actions.seekTo)
            PlaybackControls(playback, compact = queueVisible, actions)
        }
        PlayerQueuePanel(
            playback = playback,
            visible = queueVisible,
            afterText = queueAfterText,
            actions = queueActions,
            onHide = { onQueueVisibleChange(false) },
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.32f),
        )
    }
}
