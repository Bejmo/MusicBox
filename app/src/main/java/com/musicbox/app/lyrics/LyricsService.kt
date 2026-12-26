package com.musicbox.app.lyrics

import android.util.Log
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.download.NetworkMonitor
import com.musicbox.app.player.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

/** Finds the lyrics of tracks that lack them and stores them. Only [refresh] replaces lyrics already stored. */
class LyricsService(
    private val repository: MusicLibraryRepository,
    private val finder: LyricsFinder,
    private val network: NetworkMonitor,
    private val defaultOffsetMs: Flow<Long>,
    private val scope: CoroutineScope,
) {
    private val searches = Mutex()
    private val searchingId = MutableStateFlow<String?>(null)

    fun observe(trackId: String): Flow<LyricsState> =
        combine(
            repository.observeLyrics(trackId),
            searchingId.map { it == trackId }.distinctUntilChanged(),
            defaultOffsetMs,
        ) { stored, searching, defaultOffset ->
            LyricsState.of(trackId, stored, searching, defaultOffset)
        }.flowOn(Dispatchers.Default)

    /** Searches for the current track of [playback], once it has stayed for a moment and there is a connection. */
    fun follow(playback: Flow<PlaybackState>) {
        scope.launch {
            playback.map { it.track }.distinctUntilChangedBy { it?.id }.collectLatest { track ->
                if (track == null || !isDue(track.id, force = false)) return@collectLatest
                delay(SETTLE_MS)
                network.awaitOnline()
                fetchIfMissing(track.id)
            }
        }
    }

    fun request(trackId: String) {
        scope.launch { fetchIfMissing(trackId, force = true) }
    }

    /** Searches even if there are lyrics, to replace them when there are others. */
    fun refresh(trackId: String) {
        val requestedAt = System.currentTimeMillis()
        scope.launch {
            // Another search may finish while this one waits for its turn.
            search(trackId) { (repository.lyrics(trackId)?.checkedAt ?: 0L) < requestedAt }
        }
    }

    suspend fun isMissing(trackId: String): Boolean = isDue(trackId, force = true)

    /**
     * @param force searches again even if a recent search found nothing.
     * @return false if the search could not be made. Never throws, so it cannot break a download.
     */
    suspend fun fetchIfMissing(trackId: String, force: Boolean = false): Boolean =
        search(trackId) { isDue(trackId, force) }

    private suspend fun search(trackId: String, isWanted: suspend () -> Boolean): Boolean = searches.withLock {
        try {
            if (!isWanted()) return@withLock true
            // Read now: the title may have been edited while waiting.
            val track: MusicTrack = repository.findTrack(trackId) ?: return@withLock true
            searchingId.value = trackId
            val stored = repository.lyrics(trackId)
            lyricsToSave(trackId, stored, finder.find(track, stored))?.let { repository.saveLyrics(it) }
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("LyricsService", "No se pudo buscar la letra de $trackId", error)
            false
        } finally {
            searchingId.value = null
        }
    }

    private suspend fun isDue(trackId: String, force: Boolean): Boolean {
        val stored = repository.lyrics(trackId) ?: return true
        return !stored.found && (force || System.currentTimeMillis() - stored.checkedAt > RETRY_AFTER_MS)
    }

    private companion object {
        const val SETTLE_MS = 2_000L
        const val RETRY_AFTER_MS = 7 * 24 * 60 * 60 * 1_000L
    }
}
