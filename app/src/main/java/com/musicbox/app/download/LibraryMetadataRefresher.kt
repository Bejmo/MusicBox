package com.musicbox.app.download

import android.util.Log
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.TrackUpdate
import com.musicbox.app.youtube.YouTubeIds
import com.musicbox.app.youtube.YouTubePlaylistService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Reads again from YouTube the metadata of every song of the library, replacing manual edits. */
class LibraryMetadataRefresher(
    private val playlistService: YouTubePlaylistService,
    private val repository: MusicLibraryRepository,
    private val network: NetworkMonitor,
    private val scope: CoroutineScope,
) {
    private val mutableProgress = MutableStateFlow("")

    /** Empty while it is not running. */
    val progress = mutableProgress.asStateFlow()
    private val mutableOutcome = MutableStateFlow("")

    /** How it ended, until it is shown. */
    val outcome = mutableOutcome.asStateFlow()
    private var job: Job? = null

    fun consumeOutcome() {
        mutableOutcome.value = ""
    }

    fun start() {
        if (job?.isActive == true) return
        mutableOutcome.value = ""
        job = scope.launch {
            try {
                mutableOutcome.value = refresh()
            } finally {
                mutableProgress.value = ""
            }
        }
    }

    /** Each song is saved as it is read, so what is done stays if the app closes. */
    private suspend fun refresh(): String {
        if (!network.isOnline()) return "No hay conexión"
        // The imported ones are not on YouTube.
        val tracks = repository.tracks.first().filter { YouTubeIds.isVideoId(it.id) }
        if (tracks.isEmpty()) return "No hay canciones de YouTube"
        var errors = 0
        var failuresInRow = 0
        tracks.chunked(CONCURRENCY).forEachIndexed { index, chunk ->
            mutableProgress.value = "Actualizando metadatos ${index * CONCURRENCY} de ${tracks.size}…"
            val updated = coroutineScope { chunk.map { async { update(it) } }.awaitAll() }
            errors += updated.count { !it }
            failuresInRow = if (updated.any { it }) 0 else failuresInRow + chunk.size
            // The service is down or there is no connection: insisting would not help.
            if (failuresInRow >= MAX_FAILURES) return "Actualización interrumpida: YouTube no responde"
        }
        return if (errors == 0) "Metadatos actualizados" else "Canciones sin actualizar sus datos: $errors"
    }

    private suspend fun update(track: MusicTrack): Boolean = try {
        val remote = playlistService.fetchMetadata(track.id)
        repository.updateTrack(
            TrackUpdate(
                trackId = track.id,
                title = remote.title,
                artist = remote.artist,
                album = remote.album,
                durationMs = remote.durationMs.takeIf { it > 0L },
                year = remote.year,
                artworkUri = YouTubeIds.thumbnailUrl(track.id),
            ),
        )
        true
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.w("LibraryMetadata", "Could not update ${track.id}", error)
        false
    }

    private companion object {
        const val CONCURRENCY = 4
        const val MAX_FAILURES = 12
    }
}
