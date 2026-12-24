package com.musicbox.app.ui.tracklist

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.formatDuration
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppBackground

internal data class TrackRowActions(
    val click: () -> Unit,
    val longClick: () -> Unit,
    val play: () -> Unit,
    val playNext: () -> Unit,
    val enqueue: () -> Unit,
    /** Enqueue triggered by swiping, which also confirms with a snackbar. */
    val swipeEnqueue: () -> Unit,
    val edit: () -> Unit,
    /** Null when the list does not allow removing. */
    val removeFromPlaylist: (() -> Unit)?,
    val select: () -> Unit,
)

/** Height of a row; dragging to reorder moves one position per row. */
internal val TRACK_ROW_HEIGHT = 72.dp

private val ROW_SHAPE = RoundedCornerShape(10.dp)

/** One song. Swiping it left adds it to the queue. */
@Composable
internal fun TrackRow(
    track: MusicTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    dragging: Boolean,
    actions: TrackRowActions,
    modifier: Modifier = Modifier,
    reorderHandle: (@Composable () -> Unit)? = null,
) {
    val currentActions by rememberUpdatedState(actions)
    val enqueueThresholdPx = with(LocalDensity.current) { 132.dp.toPx() }
    val maxSwipePx = with(LocalDensity.current) { 240.dp.toPx() }
    var dragOffsetPx by remember(track.id) { mutableFloatStateOf(0f) }
    var isSwiping by remember(track.id) { mutableStateOf(false) }
    val visualOffsetPx by animateFloatAsState(
        targetValue = if (isSwiping) dragOffsetPx else 0f,
        animationSpec = if (isSwiping) snap() else spring(stiffness = 520f, dampingRatio = 0.86f),
        label = "enqueue-swipe-${track.id}",
    )
    Box(modifier.fillMaxWidth()) {
        if (visualOffsetPx < -with(LocalDensity.current) { 8.dp.toPx() }) {
            Row(
                Modifier.matchParentSize().clip(ROW_SHAPE).background(AppAccent.copy(alpha = 0.32f)).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Añadir a la cola", color = AppAccent, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.size(12.dp))
                MusicBoxIcon(MusicBoxIcon.Queue, tint = AppAccent)
            }
        }
        val highlight = when {
            selected -> 0.28f
            dragging -> 0.4f
            isCurrent -> 0.12f
            else -> 0f
        }
        Row(
            // Opaque, so that the swipe hint only shows where the row has moved away.
            modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = visualOffsetPx }.clip(ROW_SHAPE)
                .background(AppAccent.copy(alpha = highlight).compositeOver(AppBackground))
                .pointerInput(track.id, enqueueThresholdPx, maxSwipePx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragOffsetPx = 0f
                            isSwiping = true
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(-maxSwipePx, 0f)
                        },
                        onDragEnd = {
                            val shouldEnqueue = dragOffsetPx <= -enqueueThresholdPx
                            isSwiping = false
                            if (shouldEnqueue) currentActions.swipeEnqueue()
                        },
                        onDragCancel = { isSwiping = false },
                    )
                }
                .combinedClickable(onClick = actions.click, onLongClick = actions.longClick)
                .heightIn(min = TRACK_ROW_HEIGHT)
                .padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                MusicBoxIcon(MusicBoxIcon.Selection, tint = if (selected) AppAccent else Color.LightGray, active = selected, modifier = Modifier.padding(end = 8.dp))
            }
            reorderHandle?.invoke()
            Box {
                key(track.id) { Artwork(track, 60) }
                if (isCurrent) PlayingIndicator(isPlaying, Modifier.matchParentSize())
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
                    color = if (isCurrent) AppAccent else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(formatDuration(track.durationMs), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            TrackMenu(track.id, selectionMode, actions)
        }
    }
}

@Composable
private fun TrackMenu(trackId: String, selectionMode: Boolean, actions: TrackRowActions) {
    var expanded by remember(trackId) { mutableStateOf(false) }
    fun item(action: () -> Unit): () -> Unit = {
        expanded = false
        action()
    }
    Box {
        Box(
            Modifier.size(width = 40.dp, height = 48.dp).clickable { expanded = true }
                .semantics { contentDescription = "Opciones de la canción"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) { MusicBoxIcon(MusicBoxIcon.More, tint = Color.Gray, size = 20.dp) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Reproducir ahora") }, onClick = item(actions.play))
            DropdownMenuItem(text = { Text("Reproducir a continuación") }, onClick = item(actions.playNext))
            DropdownMenuItem(text = { Text("Añadir al final de la cola") }, onClick = item(actions.enqueue))
            DropdownMenuItem(text = { Text("Editar metadatos") }, onClick = item(actions.edit))
            actions.removeFromPlaylist?.let { remove ->
                DropdownMenuItem(text = { Text("Quitar de esta playlist") }, onClick = item(remove))
            }
            if (!selectionMode) DropdownMenuItem(text = { Text("Seleccionar") }, onClick = item(actions.select))
        }
    }
}
