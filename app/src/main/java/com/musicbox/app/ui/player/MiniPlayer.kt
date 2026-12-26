package com.musicbox.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.player.TrackNeighbors
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.isLowAndWide
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppOnAccent
import com.musicbox.app.ui.theme.AppSurface
import kotlinx.coroutines.flow.StateFlow

/** Bar shown under the lists while something is loaded. Dragging it up opens the full player. */
@Composable
internal fun MiniPlayer(
    playback: PlaybackState,
    neighbors: TrackNeighbors?,
    position: StateFlow<Long>,
    sheet: PlayerSheetState,
    actions: PlayerActions,
) {
    val track = playback.track ?: return
    val dragThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    val currentOnSettle by rememberUpdatedState(actions.settle)
    // Upwards opens the player following the finger; downwards does nothing.
    val dragState = rememberDraggableState { delta ->
        if (sheet.progress > 0f || delta < 0f) sheet.dragBy(delta)
    }
    val low = isLowAndWide()
    Column(
        modifier = Modifier
            // The sheet starts its travel where this bar is drawn.
            .onGloballyPositioned { sheet.miniPlayerTop = it.positionInRoot().y }
            .fillMaxWidth()
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (sheet.progress > 0f) {
                        val open = sheetOpensOnRelease(sheet.progress, velocity, sheet.travel, wasOpen = false, dragThreshold)
                        currentOnSettle(open, velocity)
                    }
                },
            )
            .padding(horizontal = 10.dp, vertical = if (low) 2.dp else 6.dp).clip(RoundedCornerShape(18.dp))
            .background(AppSurface),
    ) {
        TrackBar(playback, neighbors, actions, Modifier.clickable(onClick = actions.open).padding(horizontal = 10.dp, vertical = if (low) 2.dp else 10.dp), slideOnChange = false)
        ProgressLine(position, track.durationMs)
    }
}

/** Cover, title and transport buttons in one row, used folded and above the open queue. */
@Composable
internal fun TrackBar(
    playback: PlaybackState,
    neighbors: TrackNeighbors?,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    slideOnChange: Boolean = true,
) {
    val controls = actions.withHaptics()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SwipeableTrack(playback, neighbors, controls, Modifier.weight(1f).clipToBounds(), slideOnChange) { track ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Artwork(track, 48)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        PreviousButton(controls)
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(AppAccent).clickable(onClick = controls.toggle)
                .semantics { contentDescription = if (playback.isPlaying) "Pausar" else "Reproducir"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            MusicBoxIcon(if (playback.isPlaying) MusicBoxIcon.Pause else MusicBoxIcon.Play, tint = AppOnAccent, size = 25.dp)
        }
        NextButton(controls)
    }
}

/** Collects the position here and only redraws, so nothing else recomposes while a song plays. */
@Composable
private fun ProgressLine(position: StateFlow<Long>, durationMs: Long) {
    val positionMs = position.collectAsState()
    Box(
        Modifier.fillMaxWidth().height(2.dp).drawBehind {
            val progress = if (durationMs > 0L) (positionMs.value.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            drawRect(Color(0xFF414145))
            drawRect(AppAccent, size = Size(size.width * progress, size.height))
        },
    )
}
