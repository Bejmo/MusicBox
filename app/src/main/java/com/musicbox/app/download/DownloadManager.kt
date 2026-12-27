package com.musicbox.app.download

import android.os.SystemClock
import android.util.Log
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.lyrics.LyricsService
import com.musicbox.app.spotify.SpotifyLinks
import com.musicbox.app.youtube.AudioFormat
import com.musicbox.app.youtube.DownloadsRefusedException
import com.musicbox.app.youtube.VideoUnavailableException
import com.musicbox.app.youtube.YouTubeArtists
import com.musicbox.app.youtube.YouTubeIds
import com.musicbox.app.youtube.YouTubePlaylistItem
import com.musicbox.app.youtube.YouTubePlaylistService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

/** One-shot outcome of a refresh, for the screen of its playlist. */
data class RefreshNotice(val sourcePlaylistId: String, val message: String)

data class DownloadState(
    val queue: DownloadQueue = DownloadQueue(),
    val isDownloading: Boolean = false,
    val message: String = "",
    val refreshNotice: RefreshNotice? = null,
    /** Tracks already dealt with since the queue started, failed ones included. */
    val finishedCount: Int = 0,
    /** Approximate time one track takes; null while it cannot be told. */
    val trackPaceMs: Long? = null,
) {
    val isPaused: Boolean get() = queue.active.isNotEmpty() && (!isDownloading || queue.pausedByUser)
    val totalCount: Int get() = finishedCount + queue.pendingCount

    /** Approximate time to download [tracks] songs; null while it cannot be told. */
    fun remainingMs(tracks: Int = queue.pendingCount): Long? = trackPaceMs?.takeIf { tracks > 0 }?.times(tracks)
}

/**
 * Downloads the queued videos and playlists, one at a time, and publishes the progress. Outlives the UI, and the queue
 * is stored to go on after a restart. Must be called from the main thread.
 *
 * @param onStarted called when the queue starts, to keep the process alive while it runs.
 */
class DownloadManager(
    private val playlistSynchronizer: YouTubePlaylistSynchronizer,
    private val playlistService: YouTubePlaylistService,
    private val artists: YouTubeArtists,
    private val trackDownloader: TrackDownloader,
    private val repository: MusicLibraryRepository,
    private val lyrics: LyricsService,
    private val network: NetworkMonitor,
    private val store: DownloadQueueStore,
    private val scope: CoroutineScope,
    private val onStarted: () -> Unit,
) {
    private val mutableState = MutableStateFlow(DownloadState(queue = store.load()))
    val state = mutableState.asStateFlow()

    private val mutablePlaylistSynced = MutableSharedFlow<MusicPlaylist>(extraBufferCapacity = 16)

    /** Playlists created or updated by a download. */
    val playlistSynced = mutablePlaylistSynced.asSharedFlow()

    private val lastProgressUpdates = ConcurrentHashMap<String, Long>()
    private val remainingTime = RemainingTimeEstimator()
    private val queue: DownloadQueue get() = mutableState.value.queue
    private var currentJob: Job? = null
    private var pausing = false
    private var listingJob: Job? = null

    fun showMessage(message: String) = mutableState.update { it.copy(message = message) }

    fun consumeRefreshNotice() = mutableState.update { it.copy(refreshNotice = null) }

    /**
     * Adds a video or playlist to the queue. Returns false if it was already there.
     *
     * @param inPlace asked from the screen of the playlist, which shows the outcome.
     * @param targetPlaylistId local playlist that gets the song once it is saved.
     */
    fun enqueue(
        sourceUrl: String,
        inPlace: Boolean = false,
        allMetadata: Boolean = false,
        targetPlaylistId: String? = null,
    ): Boolean {
        if (sourceUrl.isBlank()) return false
        val request = newDownloadRequest(sourceUrl).copy(
            inPlace = inPlace,
            allMetadata = allMetadata,
            targetPlaylistIds = setOfNotNull(targetPlaylistId),
        )
        val added = queue.add(request)
        if (added == null) {
            val message = "Ya está en la cola de descargas"
            if (inPlace) notifyRefresh(request, message) else showMessage(message)
            return false
        }
        changeQueue { added }
        resumeUnlessPaused()
        return true
    }

    /** Downloads the songs of the library that lack their audio, after restoring a backup. */
    fun downloadPendingSongs() = enqueue(PENDING_SONGS)

    /** Goes on with what is waiting, if anything, ending the pause of the user. */
    fun resume() {
        changeQueue { it.copy(pausedByUser = false) }
        resumeUnlessPaused()
    }

    /** Goes on with what is waiting, unless the user paused the queue. */
    fun resumeUnlessPaused() {
        startQueue()
        readWaitingLists()
    }

    /** Downloads the failed tracks again, leaving out the ones YouTube does not offer. */
    fun retryFailed() {
        changeQueue { it.retryFailed() }
        resume()
    }

    fun move(id: String, steps: Int) = changeQueue { it.move(id, steps) }

    /** Takes a request out of the queue, stopping it if it is running. What is already saved stays. */
    fun remove(id: String) {
        val isRunning = queue.running?.id == id
        changeQueue { it.remove(id) }
        if (isRunning) currentJob?.cancel()
    }

    /** Sets a request aside and goes on with the others, until [goOn] is called for it. */
    fun postpone(id: String) {
        val isRunning = queue.running?.id == id
        changeQueue { it.postpone(id) }
        if (isRunning) currentJob?.cancel()
    }

    /** Queues a postponed request again. */
    fun goOn(id: String) {
        changeQueue { it.goOn(id) }
        resumeUnlessPaused()
    }

    /** Stops the download and empties the queue, except for what was postponed. What is already saved stays. */
    fun cancelAll() {
        val message = "Descarga cancelada"
        queue.running?.takeIf { it.inPlace }?.let { notifyRefresh(it, message) }
        changeQueue { it.cancelAll() }
        currentJob?.cancel()
        showMessage(message)
    }

    /** Stops the whole queue until the user goes on with it, even if the app is closed in between. */
    fun pauseByUser() {
        if (!mutableState.value.isDownloading) return
        changeQueue { it.copy(pausedByUser = true) }
        pause("")
    }

    /** Stops the download keeping the queue, to go on with [resumeUnlessPaused]. */
    fun pause(message: String) {
        if (!mutableState.value.isDownloading) return
        pausing = true
        changeQueue { it.pause() }
        currentJob?.cancel()
        showMessage(message)
    }

    private fun startQueue() {
        if (queue.pausedByUser) return
        // If it was still stopping, it goes on.
        pausing = false
        if (mutableState.value.isDownloading || queue.waiting.isEmpty()) return
        mutableState.update { it.copy(isDownloading = true, message = "", finishedCount = 0, trackPaceMs = null) }
        remainingTime.start(SystemClock.elapsedRealtime())
        onStarted()
        scope.launch {
            while (!pausing) {
                val request = queue.waiting.firstOrNull() ?: break
                changeQueue { it.start(request.id) }
                val job = scope.launch { run(request) }
                currentJob = job
                job.join()
                lastProgressUpdates.clear()
                // Whoever cancels it takes it out of the running state first.
                if (job.isCancelled) updateRunning(request.id) { it.copy(error = "La descarga se interrumpió") }
                changeQueue { it.finish(request.id) }
            }
            pausing = false
            currentJob = null
            mutableState.update { it.copy(isDownloading = false, trackPaceMs = null) }
        }
    }

    /** Reads what the waiting requests contain, to show it before their turn. It is read again when they start. */
    private fun readWaitingLists() {
        queue.waiting.forEach { waiting -> updateWaiting(waiting.id) { it.copy(unreadable = false) } }
        if (listingJob?.isActive == true) return
        listingJob = scope.launch {
            while (true) {
                val request = queue.waiting.firstOrNull { !it.listed && !it.unreadable } ?: break
                try {
                    if (request.isPlaylist) readPlaylist(request) else readVideo(request)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w(TAG, "Could not read ${request.id} ahead of its download", error)
                    updateWaiting(request.id) { it.copy(unreadable = true) }
                }
            }
        }
    }

    private suspend fun readPlaylist(request: DownloadRequest) {
        if (request.id == PENDING_SONGS) {
            val songs = pendingSongs(request)
            if (queue[request.id]?.status == RequestStatus.WAITING) showPendingSongs(request, songs)
            return
        }
        repository.playlistBySourceId(request.id)?.let { stored ->
            updateWaiting(request.id) { it.copy(title = stored.name) }
        }
        if (SpotifyLinks.isSourceId(request.id)) {
            // Its songs are only looked for when its turn comes: Google does not allow many searches.
            val title = queue[request.id]?.title.orEmpty().ifBlank { playlistSynchronizer.spotifyTitle(request.sourceUrl) }
            return updateWaiting(request.id) { it.copy(title = title, unreadable = true) }
        }
        val listing = playlistSynchronizer.read(request.sourceUrl, request.skippedIds)
        if (queue[request.id]?.status == RequestStatus.WAITING) showListing(request.id, listing)
    }

    private suspend fun readVideo(request: DownloadRequest) {
        val video = playlistService.fetchMetadata(request.id)
        updateWaiting(request.id) { waiting ->
            waiting.copy(
                title = video.title,
                listed = true,
                tracks = waiting.tracks.map { it.copy(title = video.title, artist = video.artist) },
            )
        }
    }

    private suspend fun run(request: DownloadRequest) {
        while (true) {
            try {
                when {
                    request.id == PENDING_SONGS -> downloadPendingSongs(request)
                    request.isPlaylist -> syncPlaylist(request)
                    else -> downloadVideo(request)
                }
                return
            } catch (error: CancellationException) {
                throw error
            } catch (error: DownloadsRefusedException) {
                val message = "${error.message}. La cola queda en pausa: prueba más tarde"
                if (request.inPlace) notifyRefresh(request, message)
                return pause(message)
            } catch (error: Exception) {
                if (network.isOnline()) return fail(request, error)
                // Without a connection the request waits for it instead of failing.
                updateRunning(request.id) { it.copy(work = WAITING_FOR_NETWORK) }
                if (!request.isPlaylist) updateTrack(request.id, request.id) { it.copy(status = WAITING_FOR_NETWORK, progress = null) }
                network.awaitOnline()
                updateRunning(request.id) { it.copy(work = "") }
                readWaitingLists()
            }
        }
    }

    private suspend fun syncPlaylist(request: DownloadRequest) {
        val id = request.id
        val result = playlistSynchronizer.sync(
            sourceUrl = request.sourceUrl,
            allMetadata = request.allMetadata,
            skippedIds = request.skippedIds,
            onWork = { work -> updateRunning(id) { it.copy(work = work) } },
            onListed = { listing ->
                remainingTime.mark(SystemClock.elapsedRealtime())
                if (queue.running?.id == id) showListing(id, listing)
            },
            onTrackStatus = { trackId, status -> updateTrack(id, trackId) { it.copy(status = status, progress = null) } },
            onTrackProgress = { trackId, downloaded, total -> reportProgress(id, trackId, downloaded, total) },
            onTrackCompleted = ::complete,
            onTrackFailed = { trackId, error -> markFailed(id, trackId, error) },
            onPlaylistReady = { mutablePlaylistSynced.tryEmit(it) },
        )
        mutablePlaylistSynced.tryEmit(result.playlist)
        val errors = result.downloadErrors + result.metadataErrors
        val notice = when {
            result.downloadErrors > 0 -> "Canciones con error: $errors. Míralas en Descargas"
            result.metadataErrors > 0 -> "Canciones sin actualizar sus datos: ${result.metadataErrors}"
            request.allMetadata -> "Metadatos actualizados"
            !result.changed -> "Ya está al día"
            else -> "Playlist actualizada"
        }
        // Only the playlists of Spotify have them.
        val gaps = listOfNotNull(
            "Sin encontrar: ${result.notFound}".takeIf { result.notFound > 0 },
            "YouTube ha limitado las búsquedas: actualízala más tarde para buscar las ${result.notSearched} restantes".takeIf { result.notSearched > 0 },
            "Spotify no deja ver las últimas ${result.hiddenCount}".takeIf { result.hiddenCount > 0 },
        ).joinToString("") { ". $it" }
        val warning = if (errors > 0) " ($errors con error)" else ""
        showMessage(
            (if (result.changed || errors > 0) "${result.playlist.name}: ${result.trackCount} canciones$warning" else notice) + gaps,
        )
        if (request.inPlace) notifyRefresh(request, notice + gaps)
    }

    private suspend fun pendingSongs(request: DownloadRequest): List<MusicTrack> =
        repository.withoutAudio.first().filterNot { it.id in request.skippedIds }

    private fun showPendingSongs(request: DownloadRequest, songs: List<MusicTrack>) = changeQueue {
        it.setTracks(request.id, request.title, songs.firstOrNull()?.id, songs.map { song -> DownloadQueueItem(song.id, song.title, song.artist) })
    }

    /** Only the audio is taken from YouTube: the songs keep the data they have. */
    private suspend fun downloadPendingSongs(request: DownloadRequest) {
        val id = request.id
        val songs = pendingSongs(request)
        remainingTime.mark(SystemClock.elapsedRealtime())
        if (queue.running?.id == id) showPendingSongs(request, songs)
        var downloaded = 0
        songs.forEach { song ->
            updateTrack(id, song.id) { it.copy(status = "Preparando audio…") }
            try {
                val (audio, file) = trackDownloader.download(
                    input = song.id,
                    onResolved = { updateTrack(id, song.id) { it.copy(status = "Descargando…") } },
                    onRetry = { updateTrack(id, song.id) { it.copy(status = "Renovando acceso…", progress = null) } },
                    onProgress = { _, done, total -> reportProgress(id, song.id, done, total) },
                )
                if (!repository.setAudio(song.id, file, audio.mimeType)) file.delete()
            } catch (error: CancellationException) {
                throw error
            } catch (error: DownloadsRefusedException) {
                // The rest would fail too.
                throw error
            } catch (error: Exception) {
                // Without a connection the whole request waits, and starts with what is left.
                if (!network.isOnline()) throw error
                markFailed(id, song.id, error)
                return@forEach
            }
            updateTrack(id, song.id) { it.copy(status = "Buscando letra…", progress = null) }
            lyrics.fetchIfMissing(song.id)
            complete(song.id)
            downloaded++
        }
        showMessage("Canciones de la copia descargadas: $downloaded")
    }

    private suspend fun downloadVideo(request: DownloadRequest) {
        val id = request.id
        remainingTime.mark(SystemClock.elapsedRealtime())
        updateTrack(id, id) { it.copy(status = "Resolviendo audio…") }
        // A song already saved keeps its format: the player may hold the path of its file.
        val stored = repository.getTrack(id)?.takeIf { File(it.filePath).exists() }
        val (audio, file) = trackDownloader.download(
            input = request.sourceUrl,
            format = stored?.let { AudioFormat.fromMimeType(it.mimeType) } ?: AudioFormat.M4A,
            onResolved = { resolved ->
                updateRunning(id) { it.copy(title = resolved.title) }
                updateTrack(id, id) { it.copy(title = resolved.title, artist = resolved.artist, status = "Descargando…") }
            },
            onRetry = { updateTrack(id, id) { it.copy(status = "Renovando acceso…", progress = null) } },
            onProgress = { _, downloaded, total -> reportProgress(id, id, downloaded, total) },
        )
        repository.saveDownloaded(
            MusicTrack(
                id = audio.videoId,
                title = audio.title,
                artist = artists.find(audio.videoId) ?: audio.artist,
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
        updateTrack(id, id) { it.copy(status = "Buscando letra…", progress = null) }
        lyrics.fetchIfMissing(audio.videoId)
        complete(id)
        showMessage("Descargada: ${audio.title}")
    }

    private fun fail(request: DownloadRequest, error: Exception) {
        val message = error.message ?: "No se pudo descargar el audio"
        if (request.isPlaylist) {
            updateRunning(request.id) { it.copy(error = message) }
        } else {
            markFailed(request.id, request.id, error)
        }
        if (request.inPlace) notifyRefresh(request, message)
    }

    private fun notifyRefresh(request: DownloadRequest, message: String) =
        mutableState.update { it.copy(refreshNotice = RefreshNotice(request.id, message)) }

    /** Changes which requests there are or their state, and stores the result. */
    private fun changeQueue(transform: (DownloadQueue) -> DownloadQueue) {
        mutableState.update { it.copy(queue = transform(it.queue)) }
        store.save(queue)
    }

    private fun showListing(id: String, listing: PlaylistListing) = changeQueue {
        it.setTracks(id, listing.title, listing.items.firstOrNull { YouTubeIds.isVideoId(it.videoId) }?.videoId, listing.missing.map(::queueItem))
    }

    private fun queueItem(item: YouTubePlaylistItem) = DownloadQueueItem(item.videoId, item.title, item.artist)

    private fun updateWaiting(id: String, transform: (DownloadRequest) -> DownloadRequest) =
        updateIf(id, RequestStatus.WAITING, transform)

    private fun updateRunning(id: String, transform: (DownloadRequest) -> DownloadRequest) =
        updateIf(id, RequestStatus.RUNNING, transform)

    /** A download that was just cancelled may still report: it must not touch the same request queued again. */
    private fun updateIf(id: String, status: RequestStatus, transform: (DownloadRequest) -> DownloadRequest) =
        mutableState.update { state ->
            state.copy(queue = state.queue.update(id) { if (it.status == status) transform(it) else it })
        }

    private fun updateTrack(id: String, trackId: String, transform: (DownloadQueueItem) -> DownloadQueueItem) =
        updateRunning(id) { request ->
            request.copy(tracks = request.tracks.map { if (it.id == trackId) transform(it) else it })
        }

    private fun markFailed(id: String, trackId: String, error: Exception) {
        updateTrack(id, trackId) {
            it.copy(
                status = "Error",
                progress = null,
                error = error.message ?: "No se pudo descargar",
                unavailable = error is VideoUnavailableException,
            )
        }
        trackFinished(downloaded = false)
    }

    private fun complete(trackId: String) {
        // Also when a playlist that was ahead in the queue brought the song.
        val targets = queue[trackId]?.targetPlaylistIds.orEmpty()
        if (targets.isNotEmpty()) scope.launch {
            repository.getTrack(trackId)?.let { track -> targets.forEach { repository.addTracksToPlaylist(it, listOf(track)) } }
        }
        mutableState.update { it.copy(queue = it.queue.trackDownloaded(trackId)) }
        trackFinished(downloaded = true)
        lastProgressUpdates.remove(trackId)
    }

    private fun trackFinished(downloaded: Boolean) {
        remainingTime.trackFinished(SystemClock.elapsedRealtime(), downloaded)
        mutableState.update { it.copy(finishedCount = it.finishedCount + 1, trackPaceMs = remainingTime.remainingMs(1)) }
    }

    private fun reportProgress(id: String, trackId: String, downloaded: Long, total: Long) {
        val now = System.currentTimeMillis()
        if (now - (lastProgressUpdates[trackId] ?: 0L) < 120 && downloaded < total) return
        lastProgressUpdates[trackId] = now
        updateTrack(id, trackId) {
            it.copy(status = "Descargando…", progress = total.takeIf { it > 0L }?.let { size -> (downloaded.toFloat() / size).coerceIn(0f, 1f) })
        }
    }

    private companion object {
        const val TAG = "DownloadManager"
        const val WAITING_FOR_NETWORK = "Esperando conexión…"
    }
}
