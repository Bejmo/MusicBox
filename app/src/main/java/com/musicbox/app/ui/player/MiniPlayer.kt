package com.musicbox.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.TransportButton
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface

/** Bar shown under the lists while something is loaded. Dragging it up opens the full player. */
@Composable
internal fun MiniPlayer(playback: PlaybackState, sheet: PlayerSheetState, actions: PlayerActions) {
    val track = playback.track ?: return
    val dragThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    val currentOnSettle by rememberUpdatedState(actions.settle)
    // Upwards opens the player following the finger; downwards does nothing.
    val dragState = rememberDraggableState { delta ->
        if (sheet.progress > 0f || delta < 0f) sheet.dragBy(delta)
    }
    val progress = if (track.durationMs > 0L) (playback.positionMs.toFloat() / track.durationMs).coerceIn(0f, 1f) else 0f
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
                        val open = velocity <= -1_000f || (velocity < 1_000f && sheet.progress * sheet.travel >= dragThreshold)
                        currentOnSettle(open, velocity)
                    }
                },
            )
            .padding(horizontal = 10.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp))
            .background(AppSurface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = actions.open).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            key(track.id) { Artwork(track, 48) }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = MaterialTheme.typography.bodySmall, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TransportButton(MusicBoxIcon.Previous, "Canción anterior", actions.previous)
            Box(Modifier.size(52.dp).clip(CircleShape).background(AppAccent).clickable(onClick = actions.toggle), contentAlignment = Alignment.Center) {
                MusicBoxIcon(if (playback.isPlaying) MusicBoxIcon.Pause else MusicBoxIcon.Play, tint = Color.White, size = 25.dp)
            }
            TransportButton(MusicBoxIcon.Next, "Siguiente canción", actions.next)
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFF414145))) {
            Box(Modifier.fillMaxWidth(progress).fillMaxSize().background(AppAccent))
        }
    }
}
