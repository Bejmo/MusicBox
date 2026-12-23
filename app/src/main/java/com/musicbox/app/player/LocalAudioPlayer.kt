package com.musicbox.app.player

import android.content.Context
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.musicbox.app.artwork.NotificationArtworkLoader
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * The app's single audio player: ExoPlayer plus queue, shuffle, repeat, sleep timer and persistence.
 * Queue and shuffle rules live in [PlaybackQueue], [ShuffleCycle] and [SourceOrder];
 * this class applies their results to the engine and publishes [state]. Main thread only.
 */
class LocalAudioPlayer(
    context: Context,
    private val repository: MusicLibraryRepository,
) : Player.Listener {
    private val player = ExoPlayer.Builder(context.applicationContext).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            false,
        )
        setHandleAudioBecomingNoisy(true)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(PlaybackState())
    val state = mutableState.asStateFlow()
    private val mutablePosition = MutableStateFlow(0L)

    /** Position in the current track, apart from [state] so that only the progress bars follow it. */
    val position = mutablePosition.asStateFlow()

    private val audioFocus = AudioFocusController(context.applicationContext, player)
    private val sessionStore = PlaybackSessionStore(context.applicationContext, repository)
    private val serviceConnection = PlaybackServiceConnection(context.applicationContext)
    private val artwork = NotificationArtworkLoader(context.applicationContext)
    private val shuffle = ShuffleCycle()

    private val restorationComplete = CompletableDeferred<Unit>()
    private var startTrackJob: Job? = null
    private var artworkJob: Job? = null
    private var advancing = false

    init {
        player.addListener(this)
        scope.launch {
            try {
                restoreSession()
            } catch (error: Exception) {
                Log.e(TAG, "Could not restore saved playback state", error)
            } finally {
                restorationComplete.complete(Unit)
                startPositionPersistence()
                startPositionUpdates()
                startFollowingLibrary()
            }
        }
    }

    internal fun mediaSessionPlayer(): ExoPlayer = player

    // --- Playback commands ---

    fun playNow(track: MusicTrack, sourceType: String = PlaybackSource.LIBRARY, sourcePlaylistId: String? = null) {
        playCurrent(PlaybackQueue.play(mutableState.value, QueuedTrack(track, sourceType, sourcePlaylistId)))
        if (mutableState.value.shuffleEnabled) {
            scope.launch {
                val sourceTracks = repository.sourceTracks(sourceType, sourcePlaylistId)
                shuffle.ensure(sourceType, sourcePlaylistId, sourceTracks, setOf(track.id))
                persist()
            }
        }
    }

    fun togglePlayback() {
        if (player.isPlaying) {
            player.pause()
            audioFocus.abandon()
        } else if (player.currentMediaItem != null) {
            scope.launch {
                serviceConnection.ensureReady()
                if (player.currentMediaItem != null && audioFocus.request()) player.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val current = mutableState.value
        val duration = player.duration.takeIf { it > 0L } ?: current.track?.durationMs ?: 0L
        val target = positionMs.coerceIn(0L, duration.coerceAtLeast(0L))
        player.seekTo(target)
        mutablePosition.value = target
        persist(positionMs = target)
    }

    fun skipToNext() {
        advance(fromNaturalEnd = false)
    }

    /** Always goes to the previous song, however far into the current one. */
    fun skipToPrevious() {
        val current = mutableState.value
        // The current track was deleted: the cursor already rests on the one before it.
        if (current.track == null) {
            if (PlaybackQueue.current(current) != null) playCurrent(current)
            return
        }
        PlaybackQueue.back(current)?.let {
            playCurrent(it)
            return
        }
        val first = PlaybackQueue.current(current)
        if (first == null || current.shuffleEnabled) {
            seekTo(0L)
            return
        }
        scope.launch {
            val source = repository.sourceTracks(first.sourceType, first.sourcePlaylistId)
            val latest = mutableState.value
            if (PlaybackQueue.current(latest)?.entryId != first.entryId) return@launch
            val previous = SourceOrder.previous(source, first.track.id, latest.repeatMode == RepeatMode.ALL)
            if (previous == null || previous.id == first.track.id) {
                seekTo(0L)
            } else {
                playCurrent(PlaybackQueue.prepend(latest, QueuedTrack(previous, first.sourceType, first.sourcePlaylistId)))
            }
        }
    }

    fun cycleRepeatMode() {
        val current = mutableState.value
        mutableState.value = current.copy(repeatMode = current.repeatMode.next())
        persist()
    }

    fun toggleShuffle() {
        val current = mutableState.value
        val enabled = !current.shuffleEnabled
        mutableState.value = current.copy(shuffleEnabled = enabled)
        if (!enabled) {
            shuffle.reset()
            persist()
            return
        }
        scope.launch {
            val after = PlaybackQueue.afterSource(mutableState.value)
            val type = after?.sourceType ?: PlaybackSource.LIBRARY
            val sourceTracks = repository.sourceTracks(type, after?.sourcePlaylistId)
            ensureShuffleCycle(mutableState.value, sourceTracks, type, after?.sourcePlaylistId)
            persist()
        }
    }

    fun setSleepTimer(mode: SleepTimerMode, deadlineMs: Long? = null) {
        if (mode == SleepTimerMode.OFF) {
            cancelSleepTimer()
            return
        }
        if (mode in setOf(SleepTimerMode.AFTER_DURATION, SleepTimerMode.AT_TIME) && deadlineMs == null) return
        mutableState.value = mutableState.value.copy(sleepTimerMode = mode, sleepTimerDeadlineMs = deadlineMs)
        persist()
    }

    fun cancelSleepTimer() {
        mutableState.value = mutableState.value.copy(sleepTimerMode = SleepTimerMode.OFF, sleepTimerDeadlineMs = null)
        persist()
    }

    // --- Queue ---

    fun playNext(track: MusicTrack, sourceType: String, sourcePlaylistId: String? = null) {
        val item = QueuedTrack(track, sourceType, sourcePlaylistId)
        editQueue { PlaybackQueue.playNext(it, item) }
    }

    fun enqueue(track: MusicTrack, sourceType: String, sourcePlaylistId: String? = null) {
        val item = QueuedTrack(track, sourceType, sourcePlaylistId)
        editQueue { PlaybackQueue.enqueue(it, item) }
    }

    /** Plays a pending entry or goes to a thread entry. */
    fun playQueueItem(entryId: String) {
        playCurrent(PlaybackQueue.select(mutableState.value, entryId) ?: return)
    }

    fun removeFromQueue(entryId: String) = editQueue { PlaybackQueue.remove(it, entryId) }

    fun moveInQueue(entryId: String, offset: Int) = editQueue { PlaybackQueue.move(it, entryId, offset) }

    fun clearQueue() = editQueue { PlaybackQueue.clear(it) }

    /** Undoes a removal from the pending queue. Tracks deleted meanwhile stay out. */
    fun restoreToQueue(before: List<QueuedTrack>, entryIds: Set<String>) {
        scope.launch {
            val existing = before.filter { it.entryId in entryIds && repository.getTrack(it.track.id) != null }
                .mapTo(HashSet()) { it.entryId }
            editQueue { PlaybackQueue.putBack(it, before, existing) }
        }
    }

    /** Applies a change to the pending tracks, waiting for the saved queue to be loaded. */
    private fun editQueue(change: (PlaybackState) -> PlaybackState?) {
        if (!restorationComplete.isCompleted) {
            scope.launch {
                restorationComplete.await()
                editQueue(change)
            }
            return
        }
        mutableState.value = change(mutableState.value) ?: return
        persist(includeQueue = true)
    }

    /** Removes deleted tracks from thread and queue, stopping playback if one of them is playing. */
    fun forgetTracks(trackIds: Set<String>) {
        val current = mutableState.value
        val currentTrackDeleted = current.track?.id in trackIds
        if (!currentTrackDeleted && (current.thread + current.queue).none { it.track.id in trackIds }) return
        if (currentTrackDeleted) {
            player.pause()
            audioFocus.abandon()
            player.clearMediaItems()
        }
        val remaining = PlaybackQueue.forget(current, trackIds)
        if (currentTrackDeleted) mutablePosition.value = 0L
        mutableState.value = if (currentTrackDeleted) remaining.copy(track = null, isPlaying = false) else remaining
        persist(includeQueue = true)
    }

    /**
     * Playlist synchronization and removal delete tracks that are still in the thread, and metadata
     * edits leave the state holding old copies.
     */
    private fun startFollowingLibrary() {
        scope.launch {
            var known = emptySet<String>()
            repository.tracks.collect { tracks ->
                val ids = tracks.mapTo(HashSet()) { it.id }
                forgetTracks(known - ids)
                known = ids
                refreshTracks(tracks)
            }
        }
    }

    private fun refreshTracks(tracks: List<MusicTrack>) {
        val current = mutableState.value
        val refreshed = PlaybackQueue.refresh(current, tracks.associateBy { it.id })
        if (refreshed === current) return
        mutableState.value = refreshed
        val old = current.track ?: return
        val track = refreshed.track ?: return
        val notificationChanged = old.title != track.title || old.artist != track.artist ||
            old.album != track.album || old.artworkUri != track.artworkUri
        if (!notificationChanged || player.currentMediaItem?.mediaId != track.id) return
        // Same file, so playback goes on while the notification metadata changes.
        player.replaceMediaItem(player.currentMediaItemIndex, mediaItemFor(track, artwork.cached(track), artwork.uriFor(track)))
        loadNotificationArtwork(track)
    }

    // --- Automatic advance ---

    private fun advance(fromNaturalEnd: Boolean) {
        if (advancing) return
        advancing = true
        scope.launch {
            try {
                val current = mutableState.value

                if (
                    fromNaturalEnd && current.repeatMode == RepeatMode.ONE && current.queue.isEmpty() &&
                    current.sleepTimerMode !in setOf(SleepTimerMode.END_OF_TRACK, SleepTimerMode.END_OF_QUEUE, SleepTimerMode.END_OF_SOURCE)
                ) {
                    player.seekTo(0L)
                    player.play()
                    mutablePosition.value = 0L
                    mutableState.value = current.copy(isPlaying = true)
                    persist(positionMs = 0L)
                    return@launch
                }

                fun stopAfter(mode: SleepTimerMode): Boolean {
                    if (!fromNaturalEnd || current.sleepTimerMode != mode) return false
                    stopForSleepTimer()
                    return true
                }

                if (stopAfter(SleepTimerMode.END_OF_TRACK)) return@launch
                PlaybackQueue.next(current)?.let {
                    playCurrent(it)
                    return@launch
                }
                if (stopAfter(SleepTimerMode.END_OF_QUEUE)) return@launch

                val last = current.thread.lastOrNull()
                val type = last?.sourceType ?: PlaybackSource.LIBRARY
                val playlistId = last?.sourcePlaylistId
                val sourceTracks = repository.sourceTracks(type, playlistId)
                val latest = mutableState.value
                // Something else started playing while the source was loading.
                if (latest.thread != current.thread || latest.threadCursor != current.threadCursor) return@launch
                PlaybackQueue.next(latest)?.let {
                    playCurrent(it)
                    return@launch
                }

                val anchorId = last?.track?.id ?: latest.track?.id
                if (latest.shuffleEnabled && sourceTracks.isNotEmpty()) {
                    ensureShuffleCycle(latest, sourceTracks, type, playlistId)
                }
                if (sourceHasFinished(sourceTracks, latest, anchorId) && stopAfter(SleepTimerMode.END_OF_SOURCE)) return@launch

                val repeatAll = latest.repeatMode == RepeatMode.ALL
                val nextTrack = if (latest.shuffleEnabled) {
                    shuffle.takeNext(sourceTracks, anchorId, repeatAll)
                } else {
                    SourceOrder.next(sourceTracks, anchorId, repeatAll)
                }
                if (nextTrack != null && (nextTrack.id != anchorId || repeatAll)) {
                    playCurrent(PlaybackQueue.play(latest, QueuedTrack(nextTrack, type, playlistId)))
                } else {
                    player.pause()
                    audioFocus.abandon()
                    player.seekTo(0L)
                    mutablePosition.value = 0L
                    mutableState.value = mutableState.value.copy(isPlaying = false)
                    persist(positionMs = 0L)
                }
            } finally {
                advancing = false
            }
        }
    }

    private fun sourceHasFinished(sourceTracks: List<MusicTrack>, state: PlaybackState, anchorId: String?): Boolean {
        if (sourceTracks.isEmpty()) return true
        if (state.shuffleEnabled) return shuffle.hasPlayedAll(sourceTracks, anchorId)
        return sourceTracks.indexOfFirst { it.id == anchorId } >= sourceTracks.lastIndex
    }

    private fun ensureShuffleCycle(state: PlaybackState, sourceTracks: List<MusicTrack>, type: String, playlistId: String?) {
        shuffle.ensure(type, playlistId, sourceTracks, ShuffleCycle.consumedIds(state, sourceTracks, type, playlistId))
    }

    private fun stopForSleepTimer() {
        player.pause()
        audioFocus.abandon()
        val position = player.currentPosition.coerceAtLeast(0L)
        mutablePosition.value = position
        mutableState.value = mutableState.value.copy(
            isPlaying = false,
            sleepTimerMode = SleepTimerMode.OFF,
            sleepTimerDeadlineMs = null,
        )
        persist(positionMs = position)
    }

    /** Previous and next tracks, so their covers can be loaded before they are needed. */
    suspend fun artworkNeighborTracks(): List<MusicTrack> {
        val current = mutableState.value
        val currentTrack = current.track ?: return emptyList()
        val entry = PlaybackQueue.current(current) ?: return emptyList()
        val repeatAll = current.repeatMode == RepeatMode.ALL

        val previousTrack = current.thread.getOrNull(current.threadCursor - 1)?.track
            ?: if (current.shuffleEnabled) {
                null
            } else {
                val source = repository.sourceTracks(entry.sourceType, entry.sourcePlaylistId)
                SourceOrder.previous(source, currentTrack.id, repeatAll)
            }

        val nextListed = current.thread.getOrNull(current.threadCursor + 1)?.track ?: current.queue.firstOrNull()?.track
        val nextTrack = nextListed ?: run {
            val last = current.thread.last()
            val source = repository.sourceTracks(last.sourceType, last.sourcePlaylistId)
            if (current.shuffleEnabled) {
                val consumed = ShuffleCycle.consumedIds(current, source, last.sourceType, last.sourcePlaylistId)
                shuffle.peek(last.sourceType, last.sourcePlaylistId, source, consumed, last.track.id, repeatAll)
            } else {
                SourceOrder.next(source, last.track.id, repeatAll)
            }
        }

        return listOfNotNull(previousTrack, nextTrack)
            .filter { it.id != currentTrack.id }
            .distinctBy { it.id }
    }

    // --- Engine ---

    /** Publishes [next] and starts the thread entry under its cursor. */
    private fun playCurrent(next: PlaybackState) {
        val track = PlaybackQueue.current(next)?.track ?: return
        shuffle.markPlayed(track.id)
        mutablePosition.value = 0L
        mutableState.value = next.copy(track = track, isPlaying = true)
        startTrackJob?.cancel()
        startTrackJob = scope.launch {
            serviceConnection.ensureReady()
            if (mutableState.value.track?.id != track.id) return@launch
            if (!audioFocus.request()) {
                player.pause()
                mutableState.value = mutableState.value.copy(isPlaying = false)
                persist()
                return@launch
            }
            load(track)
            player.playWhenReady = true
            loadNotificationArtwork(track)
        }
        persist(positionMs = 0L, includeQueue = true)
    }

    private fun load(track: MusicTrack, startPositionMs: Long = 0L) {
        player.setMediaItem(mediaItemFor(track, artwork.cached(track), artwork.uriFor(track)))
        if (startPositionMs > 0L) player.seekTo(startPositionMs)
        player.prepare()
    }

    private fun loadNotificationArtwork(track: MusicTrack) {
        artworkJob?.cancel()
        if (artwork.uriFor(track) == null) return
        artworkJob = scope.launch {
            val data = artwork.load(track) ?: return@launch
            val currentItem = player.currentMediaItem ?: return@launch
            if (currentItem.mediaId != track.id || mutableState.value.track?.id != track.id) return@launch
            player.replaceMediaItem(player.currentMediaItemIndex, currentItem.withArtwork(data))
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        mutableState.value = mutableState.value.copy(isPlaying = isPlaying)
        persist()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        audioFocus.onPlayWhenReadyChanged(playWhenReady)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) advance(fromNaturalEnd = true)
    }

    // --- Persistence ---

    private suspend fun restoreSession() {
        val (restored, positionMs) = sessionStore.restore(shuffle)
        mutableState.value = restored
        mutablePosition.value = positionMs
        // Rewrites the rows so their positions match the restored cursor.
        persist(positionMs = positionMs, includeQueue = true)
        val track = restored.track ?: return
        if (!File(track.filePath).exists()) return
        load(track, positionMs)
        player.playWhenReady = false
        loadNotificationArtwork(track)
    }

    fun checkpointPlaybackState() {
        if (!restorationComplete.isCompleted) return
        persist(includeQueue = true)
    }

    private fun persist(positionMs: Long = player.currentPosition, includeQueue: Boolean = false) {
        val snapshot = mutableState.value
        scope.launch { sessionStore.save(snapshot, positionMs, shuffle, includeQueue) }
    }

    private fun startPositionPersistence() {
        scope.launch {
            while (true) {
                delay(1_000)
                persist()
            }
        }
    }

    /** Publishes the position and fires time-based sleep timers. */
    private fun startPositionUpdates() {
        scope.launch {
            while (true) {
                delay(250L)
                val current = mutableState.value
                val deadline = current.sleepTimerDeadlineMs
                if (deadline != null && System.currentTimeMillis() >= deadline) {
                    stopForSleepTimer()
                    continue
                }
                mutablePosition.value = if (current.track == null) 0L else player.currentPosition.coerceAtLeast(0L)
            }
        }
    }

    private companion object {
        const val TAG = "LocalAudioPlayer"
    }
}
