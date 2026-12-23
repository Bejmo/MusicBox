package com.musicbox.app.download

import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.youtube.YouTubeIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class DownloadState(
    val items: List<DownloadQueueItem> = emptyList(),
    val isDownloading: Boolean = false,
    val message: String = "",
    /** Playlist being refreshed in place, without leaving its screen. */
    val refreshingPlaylistId: String? = null,
    /** One-shot notice for the refreshed playlist's snackbar. */
    val refreshMessage: String = "",
)

/** A playlist was created or updated by a download; [refreshingId] is null for new downloads. */
data class PlaylistSynced(val playlist: MusicPlaylist, val refreshingId: String?)

/** Runs one video or playlist download at a time and publishes its progress. Outlives the UI. */
class DownloadManager(
    private val playlistSynchronizer: YouTubePlaylistSynchronizer,
    private val trackDownloader: TrackDownloader,
    private val repository: MusicLibraryRepository,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(DownloadState())
    val state = mutableState.asStateFlow()

    private val mutablePlaylistSynced = MutableSharedFlow<PlaylistSynced>(extraBufferCapacity = 16)
    val playlistSynced = mutablePlaylistSynced.asSharedFlow()

    private val lastProgressUpdates = ConcurrentHashMap<String, Long>()

    fun showMessage(message: String) = mutableState.update { it.copy(message = message) }

    fun consumeRefreshMessage() = mutableState.update { it.copy(refreshMessage = "") }

    /** Returns false if nothing was started. */
    fun start(sourceUrl: String, refreshingId: String? = null): Boolean {
        if (sourceUrl.isBlank()) return false
        if (mutableState.value.isDownloading) {
            if (refreshingId != null) mutableState.update { it.copy(refreshMessage = "Ya hay una descarga en marcha") }
            return false
        }
        mutableState.update {
            it.copy(isDownloading = true, message = "", refreshMessage = "", refreshingPlaylistId = refreshingId)
        }
        scope.launch {
            try {
                if (YouTubeIds.extractPlaylistId(sourceUrl) != null) {
                    syncPlaylist(sourceUrl, refreshingId)
                } else {
                    downloadVideo(sourceUrl, refreshingId)
                }
            } finally {
                mutableState.update { it.copy(isDownloading = false, refreshingPlaylistId = null) }
            }
        }
        return true
    }

    private suspend fun syncPlaylist(sourceUrl: String, refreshingId: String?) {
        var failedTracks = 0
        fun publish(playlist: MusicPlaylist) {
            mutablePlaylistSynced.tryEmit(PlaylistSynced(playlist, refreshingId))
        }
        try {
            val playlist = playlistSynchronizer.sync(
                sourceUrl = sourceUrl,
                onProgress = ::showMessage,
                onTrackQueued = ::queue,
                onTrackStatus = { id, status -> updateItem(id) { it.copy(status = status) } },
                onTrackProgress = ::reportProgress,
                onTrackCompleted = ::complete,
                onTrackFailed = { id, message -> failedTracks++; markFailed(id, message) },
                onPlaylistReady = ::publish,
            )
            publish(playlist)
            if (refreshingId != null && failedTracks > 0) {
                mutableState.update { it.copy(refreshMessage = "Canciones con error: $failedTracks. Míralas en Descargas") }
            }
        } catch (error: Exception) {
            fail(error, activeId = null, refreshingId)
        }
    }

    private suspend fun downloadVideo(sourceUrl: String, refreshingId: String?) {
        var activeId = sourceUrl.substringAfterLast("v=").substringBefore('&').ifBlank { sourceUrl }
        try {
            queue(activeId, "Preparando canción…", "")
            updateItem(activeId) { it.copy(status = "Resolviendo audio…") }
            showMessage("Resolviendo audio con YouTube…")
            val (audio, file) = trackDownloader.download(
                input = sourceUrl,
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
            complete(activeId)
            showMessage("Descargada: ${audio.title}")
        } catch (error: Exception) {
            fail(error, activeId, refreshingId)
        }
    }

    private fun fail(error: Exception, activeId: String?, refreshingId: String?) {
        val message = error.message ?: "No se pudo descargar el audio"
        showMessage(message)
        activeId?.let { markFailed(it, message) }
        if (refreshingId != null) mutableState.update { it.copy(refreshMessage = message) }
    }

    private fun queue(id: String, title: String, artist: String) = mutableState.update { state ->
        if (state.items.any { it.id == id }) state else state.copy(items = state.items + DownloadQueueItem(id, title, artist))
    }

    private fun updateItem(id: String, transform: (DownloadQueueItem) -> DownloadQueueItem) = mutableState.update { state ->
        state.copy(items = state.items.map { if (it.id == id) transform(it) else it })
    }

    private fun markFailed(id: String, message: String) = updateItem(id) { it.copy(status = "Error", error = message) }

    private fun reportProgress(id: String, downloaded: Long, total: Long) {
        val now = System.currentTimeMillis()
        if (now - (lastProgressUpdates[id] ?: 0L) < 120 && downloaded < total) return
        lastProgressUpdates[id] = now
        updateItem(id) {
            it.copy(status = "Descargando…", progress = total.takeIf { it > 0L }?.let { size -> (downloaded.toFloat() / size).coerceIn(0f, 1f) })
        }
    }

    private fun complete(id: String) {
        mutableState.update { state -> state.copy(items = state.items.filterNot { it.id == id }) }
        lastProgressUpdates.remove(id)
    }
}
