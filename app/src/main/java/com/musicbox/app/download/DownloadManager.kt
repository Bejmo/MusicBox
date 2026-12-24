package com.musicbox.app.download

import android.os.SystemClock
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.lyrics.LyricsService
import com.musicbox.app.youtube.AudioFormat
import com.musicbox.app.youtube.VideoUnavailableException
import com.musicbox.app.youtube.YouTubeIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

data class DownloadState(
    val items: List<DownloadQueueItem> = emptyList(),
    val isDownloading: Boolean = false,
    val message: String = "",
    /** Playlist being refreshed in place, without leaving its screen. */
    val refreshingPlaylistId: String? = null,
    /** One-shot notice for the refreshed playlist's snackbar. */
    val refreshMessage: String = "",
    /** Slow part of a refresh in place; empty while the listing is only being checked. */
    val refreshProgress: String = "",
    /** Tracks of the running request already dealt with, failed ones included, out of [totalCount]. */
    val finishedCount: Int = 0,
    val totalCount: Int = 0,
    /** Approximate time left; null while it cannot be told. */
    val remainingMs: Long? = null,
) {
    val pendingCount: Int get() = items.count { it.error == null }
    val retryableCount: Int get() = items.count { it.canRetry }
}

/** A playlist was created or updated by a download; [refreshingId] is null for new downloads. */
data class PlaylistSynced(val playlist: MusicPlaylist, val refreshingId: String?)

/**
 * Runs one video or playlist download at a time and publishes its progress. Outlives the UI.
 *
 * @param onStarted called when a download begins, to keep the process alive while it runs.
 */
class DownloadManager(
    private val playlistSynchronizer: YouTubePlaylistSynchronizer,
    private val trackDownloader: TrackDownloader,
    private val repository: MusicLibraryRepository,
    private val lyrics: LyricsService,
    private val scope: CoroutineScope,
    private val onStarted: () -> Unit,
) {
    private val mutableState = MutableStateFlow(DownloadState())
    val state = mutableState.asStateFlow()

    private val mutablePlaylistSynced = MutableSharedFlow<PlaylistSynced>(extraBufferCapacity = 16)
    val playlistSynced = mutablePlaylistSynced.asSharedFlow()

    private val lastProgressUpdates = ConcurrentHashMap<String, Long>()
    private val remainingTime = RemainingTimeEstimator()
    private var job: Job? = null
    private var cancelMessage = ""

    fun showMessage(message: String) = mutableState.update { it.copy(message = message) }

    fun consumeRefreshMessage() = mutableState.update { it.copy(refreshMessage = "") }

    /** Returns false if nothing was started. */
    fun start(sourceUrl: String, refreshingId: String? = null, allMetadata: Boolean = false): Boolean {
        if (sourceUrl.isBlank()) return false
        if (mutableState.value.isDownloading) {
            if (refreshingId != null) mutableState.update { it.copy(refreshMessage = "Ya hay una descarga en marcha") }
            return false
        }
        launchDownload(refreshingId) { run(sourceUrl, refreshingId, allMetadata) }
        return true
    }

    /** Downloads the failed tracks again, leaving out the ones YouTube does not offer. */
    fun retryFailed() {
        val state = mutableState.value
        if (state.isDownloading) return
        val sources = state.items.filter { it.canRetry }.map { it.sourceUrl }.distinct()
        if (sources.isEmpty()) return
        val unavailableIds = state.items.filter { it.unavailable }.map { it.id }.toSet()
        launchDownload(refreshingId = null) { sources.forEach { run(it, skippedIds = unavailableIds) } }
    }

    /** Stops the running download. What is already saved stays. */
    fun cancel(message: String = "Descarga cancelada") {
        cancelMessage = message
        job?.cancel()
    }

    private fun launchDownload(refreshingId: String?, block: suspend () -> Unit) {
        mutableState.update {
            it.copy(
                isDownloading = true,
                message = "",
                refreshMessage = "",
                refreshProgress = "",
                refreshingPlaylistId = refreshingId,
                finishedCount = 0,
                totalCount = 0,
                remainingMs = null,
            )
        }
        onStarted()
        job = scope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                mutableState.update { state ->
                    state.copy(
                        items = state.items.filter { it.error != null },
                        message = cancelMessage,
                        refreshMessage = if (refreshingId != null) cancelMessage else "",
                    )
                }
                throw error
            } finally {
                lastProgressUpdates.clear()
                mutableState.update { it.copy(isDownloading = false, refreshingPlaylistId = null, refreshProgress = "", remainingMs = null) }
            }
        }
    }

    private suspend fun run(
        sourceUrl: String,
        refreshingId: String? = null,
        allMetadata: Boolean = false,
        skippedIds: Set<String> = emptySet(),
    ) {
        if (YouTubeIds.extractPlaylistId(sourceUrl) != null) {
            syncPlaylist(sourceUrl, refreshingId, allMetadata, skippedIds)
        } else {
            downloadVideo(sourceUrl, refreshingId)
        }
    }

    private suspend fun syncPlaylist(sourceUrl: String, refreshingId: String?, allMetadata: Boolean, skippedIds: Set<String>) {
        fun publish(playlist: MusicPlaylist) {
            mutablePlaylistSynced.tryEmit(PlaylistSynced(playlist, refreshingId))
        }
        try {
            val result = playlistSynchronizer.sync(
                sourceUrl = sourceUrl,
                allMetadata = allMetadata,
                skippedIds = skippedIds,
                onProgress = ::showMessage,
                onWork = { progress -> if (refreshingId != null) mutableState.update { it.copy(refreshProgress = progress) } },
                onTracksQueued = { items -> queue(items.map { DownloadQueueItem(it.videoId, it.title, it.artist, sourceUrl = sourceUrl) }) },
                onTrackStatus = { id, status -> updateItem(id) { it.copy(status = status) } },
                onTrackProgress = ::reportProgress,
                onTrackCompleted = ::complete,
                onTrackFailed = ::markFailed,
                onPlaylistReady = ::publish,
            )
            publish(result.playlist)
            val notice = when {
                result.downloadErrors > 0 ->
                    "Canciones con error: ${result.downloadErrors + result.metadataErrors}. Míralas en Descargas"
                result.metadataErrors > 0 -> "Canciones sin actualizar sus datos: ${result.metadataErrors}"
                allMetadata -> "Metadatos actualizados"
                !result.changed -> "Ya está al día"
                else -> "Playlist actualizada"
            }
            val errors = result.downloadErrors + result.metadataErrors
            val warning = if (errors > 0) " ($errors con error)" else ""
            showMessage(
                if (result.changed || errors > 0) "Playlist sincronizada: ${result.trackCount} canciones$warning" else notice,
            )
            if (refreshingId != null) mutableState.update { it.copy(refreshMessage = notice) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            fail(error, activeId = null, refreshingId)
        }
    }

    private suspend fun downloadVideo(sourceUrl: String, refreshingId: String?) {
        var activeId = sourceUrl.substringAfterLast("v=").substringBefore('&').ifBlank { sourceUrl }
        try {
            queue(listOf(DownloadQueueItem(activeId, "Preparando canción…", "", sourceUrl = sourceUrl)))
            updateItem(activeId) { it.copy(status = "Resolviendo audio…") }
            showMessage("Resolviendo audio con YouTube…")
            // A song already saved keeps its format: the player may hold the path of its file.
            val stored = YouTubeIds.extractVideoId(sourceUrl)?.let { repository.getTrack(it) }
                ?.takeIf { File(it.filePath).exists() }
            val (audio, file) = trackDownloader.download(
                input = sourceUrl,
                format = stored?.let { AudioFormat.fromMimeType(it.mimeType) },
                onResolved = { resolved ->
                    updateItem(activeId) {
                        it.copy(id = resolved.videoId, title = resolved.title, artist = resolved.artist, status = "Descargando…")
                    }
                    activeId = resolved.videoId
                },
                onRetry = { showMessage("Reintentando con una identidad nueva…") },
                onProgress = ::reportProgress,
            )
            repository.saveTrack(
                MusicTrack(
                    id = audio.videoId,
                    title = audio.title,
                    artist = audio.artist,
                    album = audio.album.orEmpty(),
                    durationMs = audio.durationMs,
                    filePath = file.absolutePath,
                    artworkUri = YouTubeIds.thumbnailUrl(audio.videoId),
                    mimeType = audio.mimeType,
                    year = audio.year,
                ),
            )
            // Only differs if YouTube stopped offering the stored format.
            if (stored != null && stored.filePath != file.absolutePath) File(stored.filePath).delete()
            updateItem(activeId) { it.copy(status = "Buscando letra…", progress = null) }
            lyrics.fetchIfMissing(audio.videoId)
            complete(activeId)
            showMessage("Descargada: ${audio.title}")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            fail(error, activeId, refreshingId)
        }
    }

    private fun fail(error: Exception, activeId: String?, refreshingId: String?) {
        val message = error.message ?: "No se pudo descargar el audio"
        showMessage(message)
        activeId?.let { markFailed(it, error) }
        if (refreshingId != null) mutableState.update { it.copy(refreshMessage = message) }
    }

    private fun queue(items: List<DownloadQueueItem>) {
        remainingTime.start(SystemClock.elapsedRealtime())
        mutableState.update { state ->
            val ids = items.map { it.id }.toSet()
            state.copy(items = state.items.filterNot { it.id in ids } + items, totalCount = state.totalCount + items.size)
        }
    }

    private fun updateItem(id: String, transform: (DownloadQueueItem) -> DownloadQueueItem) = mutableState.update { state ->
        state.copy(items = state.items.map { if (it.id == id) transform(it) else it })
    }

    private fun markFailed(id: String, error: Exception) {
        updateItem(id) {
            it.copy(
                status = "Error",
                progress = null,
                error = error.message ?: "No se pudo descargar",
                unavailable = error is VideoUnavailableException,
            )
        }
        trackFinished(downloaded = false)
    }

    private fun trackFinished(downloaded: Boolean) {
        remainingTime.trackFinished(SystemClock.elapsedRealtime(), downloaded)
        mutableState.update {
            it.copy(finishedCount = it.finishedCount + 1, remainingMs = remainingTime.remainingMs(it.pendingCount))
        }
    }

    private fun reportProgress(id: String, downloaded: Long, total: Long) {
        val now = System.currentTimeMillis()
        if (now - (lastProgressUpdates[id] ?: 0L) < 120 && downloaded < total) return
        lastProgressUpdates[id] = now
        updateItem(id) {
            it.copy(status = "Descargando…", progress = total.takeIf { it > 0L }?.let { size -> (downloaded.toFloat() / size).coerceIn(0f, 1f) })
        }
    }

    private fun complete(id: String) {
        mutableState.update { state ->
            state.copy(items = state.items.filterNot { it.id == id })
        }
        trackFinished(downloaded = true)
        lastProgressUpdates.remove(id)
    }
}
