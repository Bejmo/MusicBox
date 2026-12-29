package com.musicbox.app.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.download.DownloadQueueItem
import com.musicbox.app.download.DownloadRequest
import com.musicbox.app.download.DownloadState
import com.musicbox.app.download.RequestStatus
import com.musicbox.app.download.formatRemainingTime
import com.musicbox.app.spotify.SpotifyLinks
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.ReorderHandle
import com.musicbox.app.ui.components.rememberReorderState
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppOnAccent
import com.musicbox.app.ui.theme.AppSurface

internal data class DownloadsActions(
    val add: () -> Unit,
    val cancelAll: () -> Unit,
    val pause: () -> Unit,
    val resume: () -> Unit,
    val retryFailed: () -> Unit,
    val remove: (requestId: String) -> Unit,
    /** Sets a request aside while the others go on. */
    val postpone: (requestId: String) -> Unit,
    /** Queues a postponed request again. */
    val goOn: (requestId: String) -> Unit,
    /** Moves a waiting request; negative is up. */
    val move: (requestId: String, steps: Int) -> Unit,
)

/** Songs shown of an open request until all of them are asked for. */
private const val PREVIEWED_TRACKS = 3

@Composable
internal fun DownloadsView(state: DownloadState, actions: DownloadsActions) {
    val queue = state.queue
    Column(Modifier.fillMaxSize()) {
        DownloadsHeader(state, actions)
        if (queue.requests.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("No hay canciones pendientes", style = MaterialTheme.typography.titleLarge)
                if (state.message.isNotBlank()) Text(state.message, color = Color.LightGray, modifier = Modifier.padding(top = 12.dp))
            }
            return
        }
        val listState = rememberLazyListState()
        // What the user opened or closed; the rest follows the state of the request.
        val toggled = remember { mutableStateMapOf<String, Boolean>() }
        val shownWhole = remember { mutableStateMapOf<String, Boolean>() }

        // While paused, the one that goes on first looks as when it was running, so that nothing moves.
        val pausedId = queue.waiting.firstOrNull()?.id.takeIf { state.isPaused }

        fun LazyListScope.request(request: DownloadRequest, reorderHandle: @Composable () -> Unit = {}) {
            val inProgress = request.status == RequestStatus.RUNNING || request.id == pausedId
            val toggleKey = "${request.id}:${if (inProgress) RequestStatus.RUNNING else request.status}"
            val expandable = request.isPlaylist && request.tracks.isNotEmpty()
            val expanded = expandable && (toggled[toggleKey] ?: (inProgress || request.status == RequestStatus.FAILED))
            item(key = request.id, contentType = "request") {
                RequestHeader(
                    request = request,
                    remainingMs = if (request.status == RequestStatus.RUNNING) state.remainingMs(request.pendingTracks.size) else null,
                    inProgress = inProgress,
                    expanded = expanded,
                    onToggle = if (expandable) ({ toggled[toggleKey] = !expanded }) else null,
                    onPostpone = if (request.isActive) ({ actions.postpone(request.id) }) else null,
                    onGoOn = if (request.status == RequestStatus.POSTPONED) ({ actions.goOn(request.id) }) else null,
                    onRemove = { actions.remove(request.id) },
                    reorderHandle = reorderHandle,
                )
            }
            if (!expanded) return
            val tracks = request.pendingTracks + request.failedTracks
            val whole = shownWhole[request.id] == true || request.status == RequestStatus.FAILED
            val shown = if (whole) tracks else tracks.take(PREVIEWED_TRACKS)
            val hidden = tracks.size - shown.size
            items(shown, key = { "${request.id}/${it.id}" }, contentType = { "track" }) { track ->
                TrackRow(track, isLast = hidden == 0 && track === shown.last())
            }
            if (hidden > 0) {
                item(key = "${request.id}/more", contentType = "more") {
                    ShowRemaining(hidden, onClick = { shownWhole[request.id] = true })
                }
            }
        }

        val waiting = queue.waiting
        LazyColumn(state = listState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            queue.running?.let { request(it) }
            if (waiting.isNotEmpty()) {
                waiting.forEachIndexed { index, request ->
                    if (index == if (pausedId == null) 0 else 1) item(key = "waiting-title") { SectionTitle("A continuación") }
                    request(request) {
                        ReorderHandle(
                            state = rememberReorderState(request.id),
                            listState = listState,
                            itemKey = request.id,
                            index = index,
                            itemCount = waiting.size,
                            stepHeight = 80.dp,
                            label = "Arrastra para cambiar el orden",
                            onMove = { steps -> actions.move(request.id, steps) },
                        )
                    }
                }
            }
            if (queue.postponed.isNotEmpty()) {
                item(key = "postponed-title") { SectionTitle("Pospuestas") }
                queue.postponed.forEach { request(it) }
            }
            if (queue.failed.isNotEmpty()) {
                if (queue.active.isNotEmpty() || queue.postponed.isNotEmpty()) item(key = "failed-title") { SectionTitle("Con errores") }
                queue.failed.forEach { request(it) }
            }
        }
        // While paused it is in the header, next to the button to go on.
        if (state.message.isNotBlank() && !state.isPaused) Text(state.message, color = Color.LightGray, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    }
}

/** What remains overall and the actions on the whole queue. */
@Composable
private fun DownloadsHeader(state: DownloadState, actions: DownloadsActions) {
    val queue = state.queue
    val active = queue.active
    val failedTracks = queue.failed.sumOf { it.failedTracks.size }
    val title = when {
        active.isNotEmpty() -> {
            val noun = if (active.all { it.isPlaylist }) "playlist" else "descarga"
            // Nothing to count until the first playlist is read.
            val pending = if (queue.pendingCount > 0) " · quedan ${queue.pendingCount}" else ""
            "${active.size} $noun${if (active.size == 1) "" else "s"}$pending"
        }
        queue.failed.isNotEmpty() && queue.postponed.isEmpty() -> "Descargas terminadas"
        // The bar of the screen already says what it is.
        else -> null
    }
    val detail = when {
        // Always there while something is queued, so that pausing does not move what is below.
        state.isPaused -> state.message
        active.isNotEmpty() -> state.remainingMs()?.let { "Tiempo restante aproximado: ${formatRemainingTime(it)}" }.orEmpty()
        failedTracks == 1 -> "1 canción no se ha podido descargar"
        failedTracks > 1 -> "$failedTracks canciones no se han podido descargar"
        else -> null
    }
    if (title != null) Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
        )
        if (state.isPaused) {
            Text("En pausa", color = AppAccent, maxLines = 1, modifier = Modifier.padding(start = 10.dp).alignByBaseline())
        }
    }
    if (detail != null) Text(detail, color = Color.LightGray, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp))
    Button(onClick = actions.add, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        MusicBoxIcon(MusicBoxIcon.Downloads, tint = AppOnAccent, size = 20.dp)
        Spacer(Modifier.size(8.dp))
        Text("Añadir de YouTube o Spotify")
    }
    val outlined = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    if (active.isNotEmpty()) {
        Row(outlined, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = if (state.isPaused) actions.resume else actions.pause, modifier = Modifier.weight(1f)) {
                MusicBoxIcon(if (state.isPaused) MusicBoxIcon.Play else MusicBoxIcon.Pause, tint = AppAccent, size = 18.dp)
                Spacer(Modifier.size(8.dp))
                Text(if (state.isPaused) "Continuar" else "Pausar")
            }
            OutlinedButton(onClick = actions.cancelAll, modifier = Modifier.weight(1f)) { Text("Cancelar todo") }
        }
    } else if (queue.retryableCount > 0) {
        OutlinedButton(onClick = actions.retryFailed, modifier = outlined) { Text("Reintentar fallidas (${queue.retryableCount})") }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Color.Gray, modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp))
}

/** Top of the card of a request, or the whole card while it is closed. */
@Composable
private fun RequestHeader(
    request: DownloadRequest,
    remainingMs: Long?,
    inProgress: Boolean,
    expanded: Boolean,
    onToggle: (() -> Unit)?,
    onPostpone: (() -> Unit)?,
    onGoOn: (() -> Unit)?,
    onRemove: () -> Unit,
    reorderHandle: @Composable () -> Unit,
) {
    val title = request.title.ifBlank {
        when {
            SpotifyLinks.isAlbumSourceId(request.id) -> "Álbum de Spotify"
            SpotifyLinks.isSourceId(request.id) -> "Playlist de Spotify"
            request.isPlaylist -> "Playlist de YouTube"
            else -> "Canción de YouTube"
        }
    }
    val corners = if (expanded) RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp) else RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(corners).background(AppSurface)
            .then(if (onToggle != null) Modifier.clickable(onClick = onToggle) else Modifier)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(coverTrack(request.coverId, title), 48)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    requestStatusText(request, remainingMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (request.error != null) MaterialTheme.colorScheme.error else Color.LightGray,
                    maxLines = if (request.status == RequestStatus.FAILED) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onToggle != null) {
                MusicBoxIcon(
                    if (expanded) MusicBoxIcon.Collapse else MusicBoxIcon.Expand,
                    // The whole header is the button.
                    modifier = Modifier.padding(start = 8.dp)
                        .semantics { contentDescription = if (expanded) "Ocultar canciones" else "Ver canciones" },
                    tint = Color.LightGray,
                    size = 20.dp,
                )
            }
            reorderHandle()
            if (onPostpone != null) HeaderButton(MusicBoxIcon.Timer, "Posponer $title", onPostpone)
            if (onGoOn != null) HeaderButton(MusicBoxIcon.Play, "Continuar $title", onGoOn, tint = AppAccent)
            HeaderButton(MusicBoxIcon.Close, "Quitar $title de las descargas", onRemove)
        }
        if (inProgress) {
            val finished = request.totalCount - request.pendingTracks.size
            val progress = when {
                request.status != RequestStatus.RUNNING -> if (request.isPlaylist && request.totalCount > 0) finished.toFloat() / request.totalCount else 0f
                !request.isPlaylist -> request.tracks.firstOrNull()?.progress
                request.pendingTracks.isEmpty() -> null
                else -> finished.toFloat() / request.totalCount
            }
            ProgressBar(progress, Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun HeaderButton(icon: MusicBoxIcon, description: String, onClick: () -> Unit, tint: Color = Color.LightGray) {
    Box(
        Modifier.size(42.dp).clickable(onClick = onClick).semantics { contentDescription = description; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        MusicBoxIcon(icon, tint = tint, size = 20.dp)
    }
}

@Composable
private fun TrackRow(track: DownloadQueueItem, isLast: Boolean) {
    Column(Modifier.cardSection(isLast)) {
        HorizontalDivider(color = CardDivider)
        Text(
            track.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(Modifier.padding(top = 2.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val text = when {
                track.unavailable -> "No disponible · ${track.error}"
                track.error != null -> "Error · ${track.error}"
                else -> track.status
            }
            val color = when {
                track.canRetry -> MaterialTheme.colorScheme.error
                track.isWaiting || track.unavailable -> Color.LightGray
                else -> AppAccent
            }
            Text(text, color = color, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            track.progress?.let { Text("${(it * 100).toInt()}%", style = MaterialTheme.typography.bodySmall) }
        }
        if (track.error == null && !track.isWaiting) ProgressBar(track.progress, Modifier.padding(bottom = 10.dp))
    }
}

@Composable
private fun ShowRemaining(count: Int, onClick: () -> Unit) {
    Column(Modifier.cardSection(isLast = true)) {
        HorizontalDivider(color = CardDivider)
        Text(
            if (count == 1) "Ver la restante" else "Ver las $count restantes",
            style = MaterialTheme.typography.bodyMedium,
            color = AppAccent,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        )
    }
}

/** Indeterminate while [progress] is null. */
@Composable
private fun ProgressBar(progress: Float?, modifier: Modifier) {
    if (progress == null) {
        LinearProgressIndicator(modifier = modifier.fillMaxWidth(), color = AppAccent)
    } else {
        LinearProgressIndicator(progress = { progress }, modifier = modifier.fillMaxWidth(), color = AppAccent)
    }
}

private val CardDivider = Color(0xFF38383C)

private val DownloadQueueItem.isWaiting: Boolean get() = error == null && status == DownloadQueueItem.WAITING_STATUS

/** Continues the card of the header: only its end is rounded. */
private fun Modifier.cardSection(isLast: Boolean): Modifier = fillMaxWidth()
    .clip(if (isLast) RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp) else RoundedCornerShape(0.dp))
    .background(AppSurface)
    .padding(horizontal = 12.dp)

private fun requestStatusText(request: DownloadRequest, remainingMs: Long?): String {
    val pending = request.pendingTracks
    val errors = request.failedTracks.size
    val withErrors = if (errors > 0) " · $errors con error" else ""
    return when (request.status) {
        RequestStatus.RUNNING -> when {
            !request.isPlaylist -> pending.firstOrNull()?.let { track ->
                track.status + track.progress?.let { " ${(it * 100).toInt()}%" }.orEmpty()
            }.orEmpty()
            !request.listed -> request.work.ifEmpty { "Leyendo playlist…" }
            pending.isEmpty() -> request.work.ifEmpty { "Comprobando playlist…" }
            // Before the first song, the metadata of the stored ones may be read.
            request.work.isNotEmpty() && pending.all { it.isWaiting } -> request.work
            else -> "Quedan ${pending.size} de ${request.totalCount}" +
                remainingMs?.let { " · ${formatRemainingTime(it)}" }.orEmpty() + withErrors
        }
        RequestStatus.WAITING -> when {
            !request.isPlaylist -> "En cola"
            request.allMetadata -> "En cola · actualizar metadatos"
            !request.listed -> if (request.unreadable) "En cola" else "En cola · leyendo playlist…"
            pending.isEmpty() -> "En cola · sin canciones nuevas"
            pending.size == 1 -> "En cola · 1 canción"
            else -> "En cola · ${pending.size} canciones"
        }
        RequestStatus.POSTPONED -> when {
            // Its content is not kept when the app closes.
            !request.isPlaylist || !request.listed || pending.isEmpty() -> "Pospuesta"
            pending.size == 1 -> "Pospuesta · queda 1 canción"
            else -> "Pospuesta · quedan ${pending.size} canciones"
        }
        RequestStatus.FAILED -> when {
            request.error != null -> "Error · ${request.error}"
            !request.isPlaylist -> request.failedTracks.firstOrNull()?.error.orEmpty()
            else -> "${request.totalCount - errors} de ${request.totalCount}$withErrors"
        }
    }
}

/** The artwork loader works with tracks: this one only carries the cover. */
internal fun coverTrack(coverId: String?, title: String) = MusicTrack(
    id = coverId.orEmpty(),
    title = title,
    artist = "",
    album = "",
    durationMs = 0L,
    filePath = "",
    artworkUri = null,
    addedAt = 0L,
)
