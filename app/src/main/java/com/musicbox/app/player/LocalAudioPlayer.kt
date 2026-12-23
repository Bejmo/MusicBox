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

    private val audioFocus = AudioFocusController(context.applicationContext, player)
    private val sessionStore = PlaybackSessionStore(context.applicationContext, repository)
    private val serviceConnection = PlaybackServiceConnection(context.applicationContext)
    private val artwork = NotificationArtworkLoader(context.applicationContext)
    private val shuffle = ShuffleCycle()

    private val restorationComplete = CompletableDeferred<Unit>()
    private var startTrackJob: Job? = null
    private var artworkJob: Job? = null
    private var advancing = false
    /** Track that automatic playback continues after. */
    private var anchorTrackId: String? = null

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
            }
        }
    }

    internal fun mediaSessionPlayer(): ExoPlayer = player

    // --- Playback commands ---

    fun playNow(track: MusicTrack, sourceType: String = PlaybackSource.LIBRARY, sourcePlaylistId: String? = null) {
        startTrack(track, sourceType, sourcePlaylistId, sourceType, sourcePlaylistId, track.id)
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
        mutableState.value = current.copy(positionMs = target)
        persist(positionMs = target)
    }

    fun skipToNext() {
        advance(fromNaturalEnd = false)
    }

    fun skipToPrevious() {
        val current = mutableState.value
        val queueIndex = PlaybackQueue.effectiveCursor(current)
        if (queueIndex > 0) {
            playQueueItem(current.queue[queueIndex - 1].entryId, moveToNextPosition = false)
            return
        }
        if (queueIndex == 0) {
            seekTo(0L)
            return
        }
        scope.launch {
            val source = repository.sourceTracks(current.currentSourceType, current.currentSourcePlaylistId)
            val previous = SourceOrder.previous(source, current.track?.id, current.repeatMode == RepeatMode.ALL)
            if (previous == null) {
                seekTo(0L)
                return@launch
            }
            val sameSource = current.currentSourceType == current.autoSourceType &&
                current.currentSourcePlaylistId == current.autoSourcePlaylistId
            startTrack(
                previous, current.currentSourceType, current.currentSourcePlaylistId,
                current.autoSourceType, current.autoSourcePlaylistId,
                if (sameSource) previous.id else anchorTrackId,
            )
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
            val latest = mutableState.value
            val sourceTracks = repository.sourceTracks(latest.autoSourceType, latest.autoSourcePlaylistId)
            ensureShuffleCycle(latest, sourceTracks)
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
        addToQueue(QueuedTrack(track, sourceType, sourcePlaylistId), afterCurrent = true)
    }

    fun enqueue(track: MusicTrack, sourceType: String, sourcePlaylistId: String? = null) {
        addToQueue(QueuedTrack(track, sourceType, sourcePlaylistId), afterCurrent = false)
    }

    private fun addToQueue(item: QueuedTrack, afterCurrent: Boolean) {
        if (!restorationComplete.isCompleted) {
            scope.launch {
                restorationComplete.await()
                addToQueue(item, afterCurrent)
            }
            return
        }
        val current = mutableState.value
        val change = PlaybackQueue.insert(current, item, afterCurrent)
        val tail = change.queue.last()
        applyQueue(current, change, PlaybackQueue.Continuation(tail.sourceType, tail.sourcePlaylistId, tail.track.id))
    }

    fun playQueueItem(entryId: String) {
        playQueueItem(entryId, moveToNextPosition = true)
    }

    private fun playQueueItem(entryId: String, moveToNextPosition: Boolean) {
        val current = mutableState.value
        val (queue, index) = PlaybackQueue.select(current, entryId, moveToNextPosition) ?: return
        val item = queue[index]
        val tail = queue.last()
        anchorTrackId = tail.track.id
        mutableState.value = current.copy(
            queue = queue,
            queueCursor = index,
            autoSourceType = tail.sourceType,
            autoSourcePlaylistId = tail.sourcePlaylistId,
        )
        startTrack(item.track, item.sourceType, item.sourcePlaylistId, tail.sourceType, tail.sourcePlaylistId, tail.track.id)
        persist(includeQueue = queue != current.queue)
    }

    fun removeFromQueue(entryId: String) {
        val current = mutableState.value
        val change = PlaybackQueue.remove(current, entryId) ?: return
        applyQueue(current, change, PlaybackQueue.continuation(current, change))
    }

    fun moveInQueue(entryId: String, offset: Int) {
        val current = mutableState.value
        val change = PlaybackQueue.move(current, entryId, offset) ?: return
        applyQueue(current, change, PlaybackQueue.continuation(current, change))
    }

    fun clearQueue() {
        val current = mutableState.value
        applyQueue(
            current,
            PlaybackQueue.Change(emptyList(), -1),
            PlaybackQueue.Continuation(current.currentSourceType, current.currentSourcePlaylistId, current.track?.id),
        )
    }

    private fun applyQueue(base: PlaybackState, change: PlaybackQueue.Change, continuation: PlaybackQueue.Continuation) {
        anchorTrackId = continuation.anchorTrackId
        mutableState.value = base.copy(
            queue = change.queue,
            queueCursor = change.cursor,
            autoSourceType = continuation.sourceType,
            autoSourcePlaylistId = continuation.sourcePlaylistId,
        )
        persist(includeQueue = true)
    }

    /** Removes deleted tracks from the queue, stopping playback if one of them is playing. */
    fun forgetTracks(trackIds: Set<String>) {
        if (trackIds.isEmpty()) return
        val current = mutableState.value
        val (queue, cursor) = PlaybackQueue.forget(current, trackIds)
        val currentTrackDeleted = current.track?.id in trackIds
        if (currentTrackDeleted) {
            player.pause()
            audioFocus.abandon()
            player.clearMediaItems()
            anchorTrackId = null
        }
        val tail = queue.lastOrNull()
        mutableState.value = current.copy(
            track = if (currentTrackDeleted) null else current.track,
            isPlaying = if (currentTrackDeleted) false else current.isPlaying,
            positionMs = if (currentTrackDeleted) 0L else current.positionMs,
            queue = queue,
            queueCursor = cursor,
            autoSourceType = tail?.sourceType ?: current.currentSourceType,
            autoSourcePlaylistId = if (tail == null) current.currentSourcePlaylistId else tail.sourcePlaylistId,
        )
        if (!currentTrackDeleted) anchorTrackId = tail?.track?.id ?: current.track?.id
        persist(includeQueue = true)
    }

    // --- Automatic advance ---

    private fun advance(fromNaturalEnd: Boolean) {
        if (advancing) return
        advancing = true
        scope.launch {
            try {
                val original = mutableState.value
                val cursor = PlaybackQueue.effectiveCursor(original)
                val nextQueueIndex = cursor + 1
                val hasNextQueueTrack = nextQueueIndex in original.queue.indices

                if (
                    fromNaturalEnd && original.repeatMode == RepeatMode.ONE && !hasNextQueueTrack &&
                    original.sleepTimerMode !in setOf(SleepTimerMode.END_OF_TRACK, SleepTimerMode.END_OF_QUEUE, SleepTimerMode.END_OF_SOURCE)
                ) {
                    player.seekTo(0L)
                    player.play()
                    mutableState.value = original.copy(positionMs = 0L, isPlaying = true)
                    persist(positionMs = 0L)
                    return@launch
                }

                val current = PlaybackQueue.completeCurrent(original)
                val queueChanged = current.queue != original.queue
                if (queueChanged) mutableState.value = current

                fun stopAfter(mode: SleepTimerMode): Boolean {
                    if (!fromNaturalEnd || current.sleepTimerMode != mode) return false
                    if (queueChanged) persist(includeQueue = true)
                    stopForSleepTimer()
                    return true
                }

                if (stopAfter(SleepTimerMode.END_OF_TRACK)) return@launch
                if (hasNextQueueTrack) {
                    val nextQueued = current.queue[nextQueueIndex]
                    val tail = current.queue.last()
                    anchorTrackId = tail.track.id
                    mutableState.value = current.copy(
                        queueCursor = nextQueueIndex,
                        autoSourceType = tail.sourceType,
                        autoSourcePlaylistId = tail.sourcePlaylistId,
                    )
                    startTrack(nextQueued.track, nextQueued.sourceType, nextQueued.sourcePlaylistId,
                        tail.sourceType, tail.sourcePlaylistId, tail.track.id)
                    if (queueChanged) persist(includeQueue = true)
                    return@launch
                }
                if (stopAfter(SleepTimerMode.END_OF_QUEUE)) return@launch

                val sourceTracks = repository.sourceTracks(current.autoSourceType, current.autoSourcePlaylistId)
                val anchorId = anchorTrackId ?: current.track?.id
                if (sourceHasFinished(sourceTracks, current, anchorId) && stopAfter(SleepTimerMode.END_OF_SOURCE)) return@launch

                val repeatAll = current.repeatMode == RepeatMode.ALL
                val nextTrack = if (current.shuffleEnabled) {
                    if (sourceTracks.isNotEmpty()) ensureShuffleCycle(current, sourceTracks)
                    shuffle.takeNext(sourceTracks, anchorId, repeatAll)
                } else {
                    SourceOrder.next(sourceTracks, anchorId, repeatAll)
                }
                if (nextTrack != null && (nextTrack.id != anchorId || repeatAll)) {
                    startTrack(nextTrack, current.autoSourceType, current.autoSourcePlaylistId,
                        current.autoSourceType, current.autoSourcePlaylistId, nextTrack.id)
                    if (queueChanged) persist(includeQueue = true)
                } else {
                    player.pause()
                    audioFocus.abandon()
                    player.seekTo(0L)
                    mutableState.value = mutableState.value.copy(positionMs = 0L, isPlaying = false)
                    persist(positionMs = 0L, includeQueue = queueChanged)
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

    private fun ensureShuffleCycle(state: PlaybackState, sourceTracks: List<MusicTrack>) {
        val type = state.autoSourceType
        val playlistId = state.autoSourcePlaylistId
        shuffle.ensure(type, playlistId, sourceTracks, ShuffleCycle.consumedIds(state, anchorTrackId, sourceTracks, type, playlistId))
    }

    private fun stopForSleepTimer() {
        player.pause()
        audioFocus.abandon()
        val position = player.currentPosition.coerceAtLeast(0L)
        mutableState.value = mutableState.value.copy(
            isPlaying = false,
            positionMs = position,
            sleepTimerMode = SleepTimerMode.OFF,
            sleepTimerDeadlineMs = null,
        )
        persist(positionMs = position)
    }

    /** Previous and next tracks, so their covers can be loaded before they are needed. */
    suspend fun artworkNeighborTracks(): List<MusicTrack> {
        val current = mutableState.value
        val currentTrack = current.track ?: return emptyList()
        val repeatAll = current.repeatMode == RepeatMode.ALL
        val cursor = PlaybackQueue.effectiveCursor(current)
        val queueTrackIndex = cursor.takeIf { it in current.queue.indices && current.queue[it].track.id == currentTrack.id } ?: -1
        val previousQueueTrack = if (queueTrackIndex > 0) current.queue[queueTrackIndex - 1].track else null
        val nextQueueTrack = current.queue.drop((cursor + 1).coerceAtLeast(0)).firstOrNull { !it.isCompleted }?.track

        val previousSource = repository.sourceTracks(current.currentSourceType, current.currentSourcePlaylistId)
        val previousTrack = previousQueueTrack ?: SourceOrder.previous(previousSource, currentTrack.id, repeatAll)

        val type = current.autoSourceType
        val playlistId = current.autoSourcePlaylistId
        val autoSource = repository.sourceTracks(type, playlistId)
        val anchorId = anchorTrackId ?: currentTrack.id
        val nextAutoTrack = if (current.shuffleEnabled) {
            val consumed = ShuffleCycle.consumedIds(current, anchorTrackId, autoSource, type, playlistId)
            shuffle.peek(type, playlistId, autoSource, consumed, anchorId, repeatAll)
        } else {
            SourceOrder.next(autoSource, anchorId, repeatAll)
        }

        return listOfNotNull(previousTrack, nextQueueTrack ?: nextAutoTrack)
            .filter { it.id != currentTrack.id }
            .distinctBy { it.id }
    }

    // --- Engine ---

    private fun startTrack(
        track: MusicTrack,
        sourceType: String,
        sourcePlaylistId: String?,
        autoSourceType: String,
        autoSourcePlaylistId: String?,
        anchorId: String?,
    ) {
        anchorTrackId = anchorId
        mutableState.value = mutableState.value.copy(
            track = track,
            isPlaying = true,
            positionMs = 0L,
            currentSourceType = sourceType,
            currentSourcePlaylistId = sourcePlaylistId,
            autoSourceType = autoSourceType,
            autoSourcePlaylistId = autoSourcePlaylistId,
        )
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
        persist(positionMs = 0L)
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
        val (restored, anchorId) = sessionStore.restore(shuffle)
        anchorTrackId = anchorId
        mutableState.value = restored
        val track = restored.track ?: return
        if (!File(track.filePath).exists()) return
        load(track, restored.positionMs)
        player.playWhenReady = false
        loadNotificationArtwork(track)
    }

    fun checkpointPlaybackState() {
        if (!restorationComplete.isCompleted) return
        persist(includeQueue = true)
    }

    private fun persist(positionMs: Long = player.currentPosition, includeQueue: Boolean = false) {
        val snapshot = mutableState.value
        scope.launch { sessionStore.save(snapshot, positionMs, anchorTrackId, shuffle, includeQueue) }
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
                val position = if (current.track == null) 0L else player.currentPosition.coerceAtLeast(0L)
                if (current.positionMs != position) {
                    mutableState.value = current.copy(positionMs = position)
                }
            }
        }
    }

    private companion object {
        const val TAG = "LocalAudioPlayer"
    }
}
