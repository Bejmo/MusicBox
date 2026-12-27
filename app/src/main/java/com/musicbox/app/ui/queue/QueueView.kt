package com.musicbox.app.ui.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.player.QueuedTrack
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.EmptyState
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.ReorderHandle
import com.musicbox.app.ui.components.rememberReorderState
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface
import kotlin.math.abs
import kotlin.math.sign

internal data class QueueActions(
    val play: (entryId: String) -> Unit,
    val remove: (entryId: String) -> Unit,
    val move: (entryId: String, offset: Int) -> Unit,
    val clear: () -> Unit,
)

private const val EMPTY_QUEUE = "No hay canciones pendientes. Añade canciones desde el menú de una canción."

/** The songs that follow the queue. [source] says which list they come from. */
internal data class UpcomingSongs(
    val tracks: List<MusicTrack>,
    val source: String,
    val play: (index: Int) -> Unit,
)

/**
 * The pending songs and, under them, the [upcoming] ones: neither the current one nor those already played.
 * [onClose] is set when shown inside the player.
 */
@Composable
internal fun QueueView(
    queue: List<QueuedTrack>,
    actions: QueueActions,
    modifier: Modifier = Modifier,
    upcoming: UpcomingSongs? = null,
    onClose: (() -> Unit)? = null,
) {
    val following = upcoming?.takeIf { it.tracks.isNotEmpty() }
    if (queue.isEmpty() && following == null) {
        if (onClose == null) {
            EmptyState(EMPTY_QUEUE)
        } else {
            Column(modifier.fillMaxSize()) {
                QueueHeader("Cola", subtitle = null) { CloseQueueButton(onClose) }
                EmptyState(EMPTY_QUEUE)
            }
        }
        return
    }
    // Deliberately not saveable: a restored position would be stale once playback has moved on.
    val listState = remember { LazyListState() }
    Column(modifier.fillMaxWidth().fillMaxHeight()) {
        if (queue.isNotEmpty()) {
            QueueHeader("En cola", if (queue.size == 1) "1 añadida por ti" else "${queue.size} añadidas por ti") {
                onClose?.let { CloseQueueButton(it) }
                Text("Vaciar", color = AppAccent, modifier = Modifier.clickable(onClick = actions.clear).padding(8.dp))
            }
        } else if (following != null) {
            QueueHeader("Siguientes", following.source) { onClose?.let { CloseQueueButton(it) } }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            itemsIndexed(queue, key = { _, entry -> entry.entryId }, contentType = { _, _ -> "queued-track" }) { pendingIndex, entry ->
                val entryId = entry.entryId
                val reorder = rememberReorderState(entryId)
                Row(
                    Modifier.fillMaxWidth().animateItem().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (reorder.isDragging) AppAccent.copy(alpha = 0.3f) else AppSurface)
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QueueTrackInfo(entry.track, onClick = { actions.play(entryId) })
                    Box(Modifier.clickable { actions.remove(entryId) }.padding(horizontal = 8.dp)) {
                        MusicBoxIcon(MusicBoxIcon.Close, tint = Color.LightGray, size = 20.dp)
                    }
                    ReorderHandle(
                        state = reorder,
                        listState = listState,
                        itemKey = entryId,
                        index = pendingIndex,
                        itemCount = queue.size,
                        stepHeight = 58.dp,
                        label = "Mantén pulsado y arrastra para reordenar",
                        onMove = { steps -> repeat(abs(steps)) { actions.move(entryId, steps.sign) } },
                    )
                }
            }
            if (following != null) {
                if (queue.isNotEmpty()) {
                    item(key = "upcoming-header", contentType = "upcoming-header") {
                        Column(Modifier.animateItem()) {
                            HorizontalDivider(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), color = Color.DarkGray)
                            QueueHeader("Siguientes", following.source, horizontalPadding = 8.dp)
                        }
                    }
                }
                // Without keys: a song can be twice, in what is left of the thread and in its list.
                itemsIndexed(following.tracks, contentType = { _, _ -> "upcoming-track" }) { index, track ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        QueueTrackInfo(track, onClick = { following.play(index) })
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueHeader(
    title: String,
    subtitle: String?,
    horizontalPadding: Dp = 20.dp,
    buttons: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (subtitle != null) Text(subtitle, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        buttons()
    }
}

@Composable
private fun RowScope.QueueTrackInfo(track: MusicTrack, onClick: () -> Unit) {
    Row(
        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(track, 52)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CloseQueueButton(onClose: () -> Unit) {
    Box(Modifier.clickable(onClick = onClose).padding(8.dp)) { MusicBoxIcon(MusicBoxIcon.MoveDown, tint = AppAccent) }
}
