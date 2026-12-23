package com.musicbox.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.ui.queue.QueueActions
import com.musicbox.app.ui.queue.QueueView
import com.musicbox.app.ui.theme.AppSurface

/** Queue panel at the bottom of the full player, dismissed by dragging its handle down. */
@Composable
internal fun PlayerQueuePanel(
    playback: PlaybackState,
    visible: Boolean,
    afterText: String,
    actions: QueueActions,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackId = playback.track?.id
    var dragOffsetY by remember(trackId) { mutableFloatStateOf(0f) }
    val dragLimit = with(LocalDensity.current) { 180.dp.toPx() }
    val dismissThreshold = with(LocalDensity.current) { 64.dp.toPx() }
    LaunchedEffect(visible) {
        dragOffsetY = 0f
    }
    val dragState = rememberDraggableState { delta ->
        dragOffsetY = (dragOffsetY + delta).coerceIn(0f, dragLimit)
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.graphicsLayer { translationY = dragOffsetY },
        enter = slideInVertically(animationSpec = tween(190)) { it } + fadeIn(tween(130)),
        exit = slideOutVertically(animationSpec = tween(150)) { it } + fadeOut(tween(100)),
    ) {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(AppSurface)) {
            Box(
                Modifier.fillMaxWidth().height(22.dp)
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity ->
                            if (dragOffsetY >= dismissThreshold || velocity >= 1_000f) {
                                onHide()
                            } else {
                                animate(
                                    initialValue = dragOffsetY,
                                    targetValue = 0f,
                                    animationSpec = spring(stiffness = 300f, dampingRatio = 0.86f),
                                ) { value, _ -> dragOffsetY = value }
                            }
                        },
                    )
                    .semantics { contentDescription = "Desliza hacia abajo para cerrar la cola"; role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(width = 38.dp, height = 4.dp).clip(CircleShape).background(Color.Gray))
            }
            QueueView(
                thread = playback.thread,
                threadCursor = playback.threadCursor,
                queue = playback.queue,
                afterText = afterText,
                actions = actions,
                modifier = Modifier.weight(1f),
                onClose = onHide,
            )
        }
    }
}
