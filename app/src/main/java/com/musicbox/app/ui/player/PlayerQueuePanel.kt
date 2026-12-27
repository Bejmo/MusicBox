package com.musicbox.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.queue.QueueActions
import com.musicbox.app.ui.queue.QueueView
import com.musicbox.app.ui.queue.UpcomingSongs
import com.musicbox.app.ui.theme.AppSurface

/** Height of the part of the panel that shows while it is folded. */
internal val QUEUE_TAB_HEIGHT = 68.dp

/** The folded tab lets the player show through; the panel turns solid as it opens over it. */
private const val FOLDED_ALPHA = 0.3f

internal fun queuePanelColor(progress: Float): Color =
    AppSurface.copy(alpha = lerp(FOLDED_ALPHA, 1f, (progress * 2f).coerceAtMost(1f)))

/**
 * Queue panel over the full player. Folded, only its tab shows, with the song that comes [next]. It is dragged by the tab, by any
 * free area, and by the list once that is at its top. [modifier] gives its open bounds.
 */
@Composable
internal fun PlayerQueuePanel(
    playback: PlaybackState,
    next: MusicTrack?,
    upcoming: UpcomingSongs?,
    sheet: QueueSheetState,
    actions: QueueActions,
    onRelease: (velocityY: Float) -> Unit,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabPx = with(LocalDensity.current) { QUEUE_TAB_HEIGHT.toPx() }
    val currentOnRelease by rememberUpdatedState(onRelease)
    val expanded by remember(sheet) { derivedStateOf { sheet.progress > 0f } }
    val open by remember(sheet) { derivedStateOf { sheet.progress > 0.5f } }
    val dragState = rememberDraggableState { sheet.dragBy(it) }
    val nestedScroll = remember(sheet) {
        object : NestedScrollConnection {
            // While the panel is away from the top, the finger moves it and not the list.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || sheet.progress >= 1f) return Offset.Zero
                sheet.dragBy(available.y)
                return Offset(0f, available.y)
            }

            // What the list could not scroll downwards, because it is at its top, moves the panel.
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                sheet.dragBy(available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (sheet.progress >= 1f) return Velocity.Zero
                currentOnRelease(available.y)
                return available
            }
        }
    }
    Column(
        modifier
            .onSizeChanged { sheet.travelPx = it.height - tabPx }
            .graphicsLayer { translationY = (1f - sheet.progress) * (size.height - tabPx) }
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .drawBehind { drawRect(queuePanelColor(sheet.progress)) }
            .nestedScroll(nestedScroll)
            .draggable(state = dragState, orientation = Orientation.Vertical, onDragStopped = { currentOnRelease(it) }),
    ) {
        Box(
            Modifier.fillMaxWidth().height(QUEUE_TAB_HEIGHT)
                .clickable { onOpenChange(!open) }
                .semantics(mergeDescendants = true) {
                    contentDescription = if (open) "Cerrar la cola" else "Abrir la cola"
                    role = Role.Button
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.graphicsLayer { alpha = sheet.progress }.size(width = 38.dp, height = 4.dp).clip(CircleShape).background(Color.Gray),
            )
            Row(
                Modifier.fillMaxWidth().graphicsLayer { alpha = 1f - sheet.progress }.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (next != null) Artwork(next, 40, corner = 8.dp)
                Column(Modifier.weight(1f).padding(horizontal = if (next != null) 12.dp else 0.dp)) {
                    if (next != null) {
                        Text("A continuación", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                        Text(
                            listOf(next.title, next.artist).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text("Cola", style = MaterialTheme.typography.titleSmall)
                    }
                }
                MusicBoxIcon(MusicBoxIcon.Queue, tint = Color.LightGray, size = 22.dp)
            }
        }
        if (expanded) {
            QueueView(
                queue = playback.queue,
                upcoming = upcoming,
                actions = actions,
                modifier = Modifier.weight(1f),
                onClose = { onOpenChange(false) },
            )
        }
    }
}
