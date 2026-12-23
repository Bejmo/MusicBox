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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.player.PlaybackQueue
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.player.QueuedTrack
import com.musicbox.app.player.RepeatMode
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

/** Text of the block that says where playback goes once the queue runs out. */
internal fun queueAfterText(playback: PlaybackState, playlists: List<MusicPlaylist>): String {
    if (playback.repeatMode == RepeatMode.ONE && playback.queue.isEmpty()) return "Se repetirá la canción actual."
    val source = PlaybackQueue.afterSource(playback)
    val name = when (source?.sourceType) {
        PlaybackSource.FAVORITES -> "las favoritas"
        PlaybackSource.PLAYLIST -> playlists.firstOrNull { it.id == source.sourcePlaylistId }
            ?.let { "la playlist «${it.name}»" } ?: "la playlist"
        else -> "la biblioteca"
    }
    val order = if (playback.shuffleEnabled) " en orden aleatorio" else ""
    return "La reproducción seguirá por $name$order."
}

/** History, pending queue and what follows. [onClose] is set when shown inside the player. */
@Composable
internal fun QueueView(
    thread: List<QueuedTrack>,
    threadCursor: Int,
    queue: List<QueuedTrack>,
    afterText: String,
    actions: QueueActions,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
) {
    if (thread.isEmpty() && queue.isEmpty()) {
        if (onClose == null) {
            EmptyState(EMPTY_QUEUE)
        } else {
            Column(modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Cola", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    CloseQueueButton(onClose)
                }
                EmptyState(EMPTY_QUEUE)
            }
        }
        return
    }
    // Opens with the current song in view and one earlier entry above it. Deliberately not saveable:
    // a restored position would be stale once playback has moved on.
    val listState = remember { LazyListState(firstVisibleItemIndex = threadCursor.coerceAtLeast(0)) }
    val currentEntryId = thread.getOrNull(threadCursor)?.entryId
    var followedEntryId by remember { mutableStateOf(currentEntryId) }
    // Follows the song while it is on screen, without pulling back someone browsing elsewhere.
    LaunchedEffect(currentEntryId) {
        val previous = followedEntryId
        followedEntryId = currentEntryId
        if (previous == currentEntryId || listState.isScrollInProgress) return@LaunchedEffect
        if (listState.layoutInfo.visibleItemsInfo.any { it.key == previous }) {
            listState.animateScrollToItem(threadCursor.coerceAtLeast(0))
        }
    }
    Column(modifier.fillMaxWidth().fillMaxHeight()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Cola", style = MaterialTheme.typography.titleLarge)
                Text("${queue.size} pendientes", color = Color.LightGray)
            }
            onClose?.let { CloseQueueButton(it) }
            if (queue.isNotEmpty()) {
                Text("Vaciar", color = AppAccent, modifier = Modifier.clickable(onClick = actions.clear).padding(8.dp))
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            if (thread.isNotEmpty()) {
                item(key = "history-header", contentType = "header") { SectionHeader("Historial") }
                itemsIndexed(thread, key = { _, entry -> entry.entryId }, contentType = { _, _ -> "history-track" }) { index, entry ->
                    val isCurrent = index == threadCursor
                    Row(
                        Modifier.fillMaxWidth().animateItem().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (isCurrent) AppAccent.copy(alpha = 0.35f) else AppSurface)
                            .alpha(if (isCurrent) 1f else 0.55f)
                            .padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QueueTrackInfo(entry.track, onClick = { actions.play(entry.entryId) })
                    }
                }
            }
            item(key = "queue-header", contentType = "header") { SectionHeader("En cola") }
            if (queue.isEmpty()) {
                item(key = "queue-empty", contentType = "note") { SectionNote(EMPTY_QUEUE) }
            }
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
            item(key = "after-header", contentType = "header") { SectionHeader("Después") }
            item(key = "after-note", contentType = "note") { SectionNote(afterText) }
        }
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
private fun SectionHeader(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
}

@Composable
private fun SectionNote(text: String) {
    Text(text, color = Color.LightGray, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
}

@Composable
private fun CloseQueueButton(onClose: () -> Unit) {
    Box(Modifier.clickable(onClick = onClose).padding(8.dp)) { MusicBoxIcon(MusicBoxIcon.MoveDown, tint = AppAccent) }
}
