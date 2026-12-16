package com.musicbox.app.player

import android.content.Context
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.Log
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.musicbox.app.cropArtworkToSquare
import com.musicbox.app.cropYouTubeArtwork
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackQueueEntry
import com.musicbox.app.data.PlaybackSessionEntity
import com.musicbox.app.data.PlaybackSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL

data class QueuedTrack(
    val track: MusicTrack,
    val sourceType: String,
    val sourcePlaylistId: String?,
    val isCompleted: Boolean = false,
    val entryId: String = java.util.UUID.randomUUID().toString(),
)

enum class RepeatMode(val storageValue: Int) {
    OFF(0),
    ONE(1),
    ALL(2);

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    companion object {
        fun fromStorage(value: Int): RepeatMode = values().firstOrNull { it.storageValue == value } ?: OFF
    }
}

enum class SleepTimerMode {
    OFF,
    AFTER_DURATION,
    AT_TIME,
    END_OF_TRACK,
    END_OF_SOURCE,
    END_OF_QUEUE;

    companion object {
        fun fromStorage(value: String?): SleepTimerMode = values().firstOrNull { it.name == value } ?: OFF
    }
}

data class PlaybackState(
    val track: MusicTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val repeatMode: RepeatMode = RepeatMode.ALL,
    val shuffleEnabled: Boolean = false,
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF,
    val sleepTimerDeadlineMs: Long? = null,
    val queue: List<QueuedTrack> = emptyList(),
    val queueCursor: Int = -1,
    val currentSourceType: String = PlaybackSource.LIBRARY,
    val currentSourcePlaylistId: String? = null,
    val autoSourceType: String = PlaybackSource.LIBRARY,
    val autoSourcePlaylistId: String? = null,
)

class LocalAudioPlayer private constructor(
    private val context: Context,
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
    private val notificationArtworkCache = object : LruCache<String, ByteArray>(4 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = (value.size / 1024).coerceAtLeast(1)
    }
    private val mutableState = MutableStateFlow(PlaybackState())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioFocusHeld = false
    private var resumeAfterAudioFocusGain = false
    private var pausingForAudioFocus = false
    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                audioFocusHeld = true
                val shouldResume = resumeAfterAudioFocusGain
                resumeAfterAudioFocusGain = false
                if (shouldResume) player.play()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                resumeAfterAudioFocusGain = player.playWhenReady
                audioFocusHeld = false
                pauseForAudioFocus()
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeAfterAudioFocusGain = false
                audioFocusHeld = false
                pauseForAudioFocus()
            }
        }
    }

    private val audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener(audioFocusListener, Handler(Looper.getMainLooper()))
        .build()
    private val restorationComplete = CompletableDeferred<Unit>()
    private val persistenceMutex = Mutex()
    val state = mutableState.asStateFlow()
    private var serviceController: MediaController? = null
    private var serviceControllerFuture: ListenableFuture<MediaController>? = null
    private var persistJob: Job? = null
    private var positionJob: Job? = null
    private var startTrackJob: Job? = null
    private var notificationArtworkJob: Job? = null
    private var advancing = false
    private var autoAnchorTrackId: String? = null
    private var shuffleCycleSourceType: String? = null
    private var shuffleCyclePlaylistId: String? = null
    private var shufflePlayedTrackIds: MutableSet<String>? = null

    init {
        player.addListener(this)
        scope.launch {
            try {
                val session = repository.playbackSession()
                autoAnchorTrackId = session?.autoAnchorTrackId
                shuffleCycleSourceType = session?.shuffleCycleSourceType
                shuffleCyclePlaylistId = session?.shuffleCyclePlaylistId
                shufflePlayedTrackIds = session?.shufflePlayedTrackIds
                    ?.split('\n')
                    ?.filter(String::isNotBlank)
                    ?.toMutableSet()
                val queue = resolveQueue(repository.playbackQueue())
                val trackId = session?.currentTrackId
                val track = if (trackId != null) repository.getTrack(trackId) else null
                val savedCursor = session?.manualQueueCursor?.coerceIn(-1, queue.lastIndex) ?: -1
                val cursor = savedCursor.takeIf { it in queue.indices && queue[it].track.id == track?.id }
                    ?: queue.indexOfFirst { it.track.id == track?.id }.takeIf { it >= 0 }
                    ?: savedCursor
                val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
                val repeatMode = if (preferences.getBoolean("repeat_all_default_v1", false)) {
                    RepeatMode.fromStorage(session?.repeatMode ?: RepeatMode.ALL.storageValue)
                } else {
                    preferences.edit().putBoolean("repeat_all_default_v1", true).apply()
                    RepeatMode.ALL
                }
                if (session != null && repeatMode != RepeatMode.fromStorage(session.repeatMode)) {
                    repository.savePlaybackSession(session.copy(repeatMode = repeatMode.storageValue))
                }
                mutableState.value = PlaybackState(
                    track = track,
                    positionMs = session?.positionMs?.coerceAtLeast(0L) ?: 0L,
                    repeatMode = repeatMode,
                    shuffleEnabled = session?.shuffleEnabled ?: false,
                    sleepTimerMode = SleepTimerMode.fromStorage(session?.sleepTimerMode),
                    sleepTimerDeadlineMs = session?.sleepTimerDeadlineMs,
                    queue = queue,
                    queueCursor = cursor,
                    currentSourceType = session?.currentSourceType ?: PlaybackSource.LIBRARY,
                    currentSourcePlaylistId = session?.currentSourcePlaylistId,
                    autoSourceType = session?.autoSourceType ?: PlaybackSource.LIBRARY,
                    autoSourcePlaylistId = session?.autoSourcePlaylistId,
                )
                if (track != null && File(track.filePath).exists()) {
                    player.setMediaItem(mediaItem(track))
                    player.seekTo(session?.positionMs?.coerceAtLeast(0L) ?: 0L)
                    player.prepare()
                    player.playWhenReady = false
                    loadNotificationArtwork(track)
                }
            } catch (error: Exception) {
                Log.e("LocalAudioPlayer", "Could not restore saved playback state", error)
            } finally {
                restorationComplete.complete(Unit)
                startPositionPersistence()
                startPositionUpdates()
            }
        }
    }

    fun playNow(
        track: MusicTrack,
        sourceType: String = PlaybackSource.LIBRARY,
        sourcePlaylistId: String? = null,
    ) {
        startTrack(track, sourceType, sourcePlaylistId, sourceType, sourcePlaylistId, track.id)
        if (mutableState.value.shuffleEnabled) {
            scope.launch {
                val sourceTracks = repository.sourceTracks(sourceType, sourcePlaylistId)
                ensureShuffleCycle(sourceType, sourcePlaylistId, sourceTracks, setOf(track.id))
                persistCurrentState()
            }
        }
    }

    fun playNext(track: MusicTrack, sourceType: String, sourcePlaylistId: String? = null) {
        updateQueue(track, sourceType, sourcePlaylistId, playImmediatelyAfterCurrent = true)
    }

    fun enqueue(track: MusicTrack, sourceType: String, sourcePlaylistId: String? = null) {
        updateQueue(track, sourceType, sourcePlaylistId, playImmediatelyAfterCurrent = false)
    }

    private fun updateQueue(
        track: MusicTrack,
        sourceType: String,
        sourcePlaylistId: String?,
        playImmediatelyAfterCurrent: Boolean,
    ) {
        if (!restorationComplete.isCompleted) {
            scope.launch {
                restorationComplete.await()
                updateQueue(track, sourceType, sourcePlaylistId, playImmediatelyAfterCurrent)
            }
            return
        }
        val current = mutableState.value
        val cursor = effectiveQueueCursor(current)
        val item = QueuedTrack(track, sourceType, sourcePlaylistId)
        val insertAt = if (playImmediatelyAfterCurrent) (cursor + 1).coerceIn(0, current.queue.size) else current.queue.size
        val queue = current.queue.toMutableList().apply { add(insertAt, item) }
        val newCursor = if (cursor >= insertAt) cursor + 1 else cursor
        val tail = queue.last()
        autoAnchorTrackId = tail.track.id
        mutableState.value = current.copy(
            queue = queue,
            queueCursor = newCursor,
            autoSourceType = tail.sourceType,
            autoSourcePlaylistId = tail.sourcePlaylistId,
        )
        persistCurrentState(persistQueue = true)
    }

    fun playQueueItem(entryId: String) {
        playQueueItemAt(entryId, moveToNextPosition = true)
    }

    private fun playQueueItemAt(entryId: String, moveToNextPosition: Boolean) {
        val current = mutableState.value
        val originalIndex = current.queue.indexOfFirst { it.entryId == entryId }
        if (originalIndex < 0) return
        val queue = current.queue.toMutableList()
        val cursor = effectiveQueueCursor(current)
        val index = if (!moveToNextPosition || originalIndex == cursor) originalIndex else {
            val selected = queue.removeAt(originalIndex)
            val insertAt = (cursor + 1).coerceIn(0, queue.size)
            queue.add(insertAt, selected)
            insertAt
        }
        val item = queue[index]
        val tail = queue.last()
        autoAnchorTrackId = tail.track.id
        mutableState.value = current.copy(
            queue = queue,
            queueCursor = index,
            autoSourceType = tail.sourceType,
            autoSourcePlaylistId = tail.sourcePlaylistId,
        )
        startTrack(item.track, item.sourceType, item.sourcePlaylistId, tail.sourceType, tail.sourcePlaylistId, tail.track.id)
        persistCurrentState(persistQueue = queue != current.queue)
    }

    fun removeFromQueue(entryId: String) {
        val current = mutableState.value
        val currentCursor = effectiveQueueCursor(current)
        val index = current.queue.indexOfFirst { it.entryId == entryId }
        if (index < 0) return
        val queue = current.queue.toMutableList().apply { removeAt(index) }
        val cursor = when {
            index < currentCursor -> currentCursor - 1
            index == currentCursor -> currentCursor - 1
            else -> currentCursor
        }.coerceAtMost(queue.lastIndex)
        val continuation = continuationFor(current, queue, cursor)
        autoAnchorTrackId = continuation.third
        mutableState.value = current.copy(
            queue = queue,
            queueCursor = cursor,
            autoSourceType = continuation.first,
            autoSourcePlaylistId = continuation.second,
        )
        persistCurrentState(persistQueue = true)
    }

    fun clearQueue() {
        val current = mutableState.value
        autoAnchorTrackId = current.track?.id
        mutableState.value = current.copy(
            queue = emptyList(),
            queueCursor = -1,
            autoSourceType = current.currentSourceType,
            autoSourcePlaylistId = current.currentSourcePlaylistId,
        )
        persistCurrentState(persistQueue = true)
    }

    fun forgetTracks(trackIds: Set<String>) {
        if (trackIds.isEmpty()) return
        val current = mutableState.value
        val oldCursor = effectiveQueueCursor(current)
        val queue = current.queue.filterNot { it.track.id in trackIds }
        val oldCursorTrackId = current.queue.getOrNull(oldCursor)?.track?.id
        val cursor = if (oldCursorTrackId != null && oldCursorTrackId !in trackIds) {
            queue.indexOfFirst { it.track.id == oldCursorTrackId }
        } else if (oldCursor < 0) {
            -1
        } else {
            current.queue.take(oldCursor).count { it.track.id !in trackIds } - 1
        }
        val currentTrackDeleted = current.track?.id in trackIds
        if (currentTrackDeleted) {
            player.pause()
            abandonAudioFocus()
            player.clearMediaItems()
            autoAnchorTrackId = null
        }
        val tail = queue.lastOrNull()
        mutableState.value = current.copy(
            track = if (currentTrackDeleted) null else current.track,
            isPlaying = if (currentTrackDeleted) false else current.isPlaying,
            positionMs = if (currentTrackDeleted) 0L else current.positionMs,
            queue = queue,
            queueCursor = cursor.coerceAtMost(queue.lastIndex),
            autoSourceType = if (tail == null) current.currentSourceType else tail.sourceType,
            autoSourcePlaylistId = if (tail == null) current.currentSourcePlaylistId else tail.sourcePlaylistId,
        )
        if (!currentTrackDeleted) autoAnchorTrackId = tail?.track?.id ?: current.track?.id
        persistCurrentState(persistQueue = true)
    }

    fun moveInQueue(entryId: String, offset: Int) {
        val current = mutableState.value
        val currentCursor = effectiveQueueCursor(current)
        val pendingIndices = current.queue.indices.filter { !current.queue[it].isCompleted }
        val from = current.queue.indexOfFirst { it.entryId == entryId && !it.isCompleted }
        val visibleFrom = pendingIndices.indexOf(from)
        val to = pendingIndices.getOrNull(visibleFrom + offset) ?: return
        if (from < 0 || visibleFrom < 0) return
        val playingQueueEntryId = current.queue.getOrNull(currentCursor)
            ?.takeIf { it.track.id == current.track?.id }
            ?.entryId
        val queue = current.queue.toMutableList().apply { add(to, removeAt(from)) }
        val cursor = playingQueueEntryId?.let { id -> queue.indexOfFirst { it.entryId == id } } ?: currentCursor
        val continuation = continuationFor(current, queue, cursor)
        autoAnchorTrackId = continuation.third
        mutableState.value = current.copy(
            queue = queue,
            queueCursor = cursor.coerceAtMost(queue.lastIndex),
            autoSourceType = continuation.first,
            autoSourcePlaylistId = continuation.second,
        )
        persistCurrentState(persistQueue = true)
    }

    private fun continuationFor(
        state: PlaybackState,
        queue: List<QueuedTrack>,
        cursor: Int,
    ): Triple<String, String?, String?> {
        val tail = queue.lastOrNull()
        val currentIsQueuedTrack = cursor in queue.indices && queue[cursor].track.id == state.track?.id
        val queueHasUpcomingTrack = cursor + 1 < queue.size
        return if (queueHasUpcomingTrack || currentIsQueuedTrack) {
            if (tail != null) Triple(tail.sourceType, tail.sourcePlaylistId, tail.track.id)
            else Triple(state.currentSourceType, state.currentSourcePlaylistId, state.track?.id)
        } else {
            Triple(state.currentSourceType, state.currentSourcePlaylistId, state.track?.id)
        }
    }

    private fun effectiveQueueCursor(state: PlaybackState): Int {
        val preferred = state.queueCursor.takeIf { index ->
            index in state.queue.indices && state.queue[index].track.id == state.track?.id
        } ?: -1
        val activeIndex = if (preferred >= 0) preferred else {
            state.track?.id?.let { id -> state.queue.indexOfFirst { it.track.id == id } } ?: -1
        }
        return (activeIndex.takeIf { it >= 0 } ?: state.queueCursor).coerceIn(-1, state.queue.lastIndex)
    }

    private fun completeCurrentQueueTrack(state: PlaybackState): PlaybackState {
        val cursor = effectiveQueueCursor(state)
        val index = cursor.takeIf { it in state.queue.indices && !state.queue[it].isCompleted } ?: -1
        if (index < 0) return state
        val queue = state.queue.toMutableList()
        queue[index] = queue[index].copy(isCompleted = true)
        return state.copy(queue = queue)
    }

    private fun startTrack(
        track: MusicTrack,
        sourceType: String,
        sourcePlaylistId: String?,
        autoSourceType: String,
        autoSourcePlaylistId: String?,
        autoAnchorTrackId: String?,
    ) {
        this.autoAnchorTrackId = autoAnchorTrackId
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
            ensurePlaybackServiceReady()
            if (mutableState.value.track?.id != track.id) return@launch
            if (!requestAudioFocus()) {
                player.pause()
                mutableState.value = mutableState.value.copy(isPlaying = false)
                persistCurrentState()
                return@launch
            }
            player.setMediaItem(mediaItem(track))
            player.prepare()
            player.playWhenReady = true
            loadNotificationArtwork(track)
        }
        persistCurrentState(positionMs = 0L)
    }

    fun togglePlayback() {
        if (player.isPlaying) {
            player.pause()
            abandonAudioFocus()
        } else if (player.currentMediaItem != null) {
            scope.launch {
                ensurePlaybackServiceReady()
                if (player.currentMediaItem != null && requestAudioFocus()) player.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val current = mutableState.value
        val duration = player.duration.takeIf { it > 0L } ?: current.track?.durationMs ?: 0L
        val target = positionMs.coerceIn(0L, duration.coerceAtLeast(0L))
        player.seekTo(target)
        mutableState.value = current.copy(positionMs = target)
        persistCurrentState(positionMs = target)
    }

    fun cycleRepeatMode() {
        val current = mutableState.value
        mutableState.value = current.copy(repeatMode = current.repeatMode.next())
        persistCurrentState()
    }

    fun setSleepTimer(mode: SleepTimerMode, deadlineMs: Long? = null) {
        if (mode == SleepTimerMode.OFF) {
            cancelSleepTimer()
            return
        }
        if (mode in setOf(SleepTimerMode.AFTER_DURATION, SleepTimerMode.AT_TIME) && deadlineMs == null) return
        mutableState.value = mutableState.value.copy(sleepTimerMode = mode, sleepTimerDeadlineMs = deadlineMs)
        persistCurrentState()
    }

    fun cancelSleepTimer() {
        mutableState.value = mutableState.value.copy(
            sleepTimerMode = SleepTimerMode.OFF,
            sleepTimerDeadlineMs = null,
        )
        persistCurrentState()
    }

    fun toggleShuffle() {
        val current = mutableState.value
        val enabled = !current.shuffleEnabled
        if (!enabled) {
            shuffleCycleSourceType = null
            shuffleCyclePlaylistId = null
            shufflePlayedTrackIds = null
            mutableState.value = current.copy(shuffleEnabled = false)
            persistCurrentState()
            return
        }

        mutableState.value = current.copy(shuffleEnabled = true)
        scope.launch {
            val latest = mutableState.value
            val sourceTracks = repository.sourceTracks(latest.autoSourceType, latest.autoSourcePlaylistId)
            ensureShuffleCycle(
                latest.autoSourceType,
                latest.autoSourcePlaylistId,
                sourceTracks,
                consumedIdsForSource(latest, sourceTracks.map { it.id }.toSet(), latest.autoSourceType, latest.autoSourcePlaylistId),
            )
            persistCurrentState()
        }
    }

    fun skipToNext() {
        advancePlayback(fromNaturalEnd = false)
    }

    fun skipToPrevious() {
        val current = mutableState.value
        val queueIndex = effectiveQueueCursor(current).takeIf { it >= 0 }
        if (queueIndex != null && queueIndex > 0) {
            playQueueItemAt(current.queue[queueIndex - 1].entryId, moveToNextPosition = false)
            return
        }
        if (queueIndex == 0) {
            seekTo(0L)
            return
        }
        val cursor = effectiveQueueCursor(current)
        if (queueIndex == null && cursor in current.queue.indices) {
            playQueueItemAt(current.queue[cursor].entryId, moveToNextPosition = false)
            return
        }
        scope.launch {
            val source = repository.sourceTracks(current.currentSourceType, current.currentSourcePlaylistId)
            val currentIndex = source.indexOfFirst { it.id == current.track?.id }
            val previous = when {
                currentIndex > 0 -> source.getOrNull(currentIndex - 1)
                currentIndex == 0 && current.repeatMode == RepeatMode.ALL -> source.lastOrNull()
                else -> null
            }
            if (previous != null) {
                val nextAnchor = if (
                    current.currentSourceType == current.autoSourceType &&
                    current.currentSourcePlaylistId == current.autoSourcePlaylistId
                ) previous.id else autoAnchorTrackId
                startTrack(previous, current.currentSourceType, current.currentSourcePlaylistId,
                    current.autoSourceType, current.autoSourcePlaylistId, nextAnchor)
            } else {
                seekTo(0L)
            }
        }
    }

    suspend fun artworkNeighborTracks(): List<MusicTrack> {
        val current = mutableState.value
        val currentTrack = current.track ?: return emptyList()
        val cursor = effectiveQueueCursor(current)
        val queueTrackIndex = cursor.takeIf { it in current.queue.indices && current.queue[it].track.id == currentTrack.id } ?: -1
        val previousQueueTrack = if (queueTrackIndex > 0) current.queue[queueTrackIndex - 1].track else null
        val nextQueueTrack = current.queue.drop((cursor + 1).coerceAtLeast(0))
            .firstOrNull { !it.isCompleted }
            ?.track

        val previousSource = repository.sourceTracks(current.currentSourceType, current.currentSourcePlaylistId)
        val previousIndex = previousSource.indexOfFirst { it.id == currentTrack.id }
        val previousTrack = previousQueueTrack ?: when {
            previousIndex > 0 -> previousSource.getOrNull(previousIndex - 1)
            previousIndex == 0 && current.repeatMode == RepeatMode.ALL -> previousSource.lastOrNull()
            else -> null
        }

        val autoSource = repository.sourceTracks(current.autoSourceType, current.autoSourcePlaylistId)
        val anchorId = autoAnchorTrackId ?: currentTrack.id
        val nextAutoTrack = if (!current.shuffleEnabled) {
            val anchorIndex = autoSource.indexOfFirst { it.id == anchorId }
            autoSource.getOrNull((anchorIndex + 1).coerceAtLeast(0))
                ?: if (current.repeatMode == RepeatMode.ALL) autoSource.firstOrNull() else null
        } else {
            val sourceIds = autoSource.map { it.id }.toSet()
            val alreadyPlayed = consumedIdsForSource(current, sourceIds, current.autoSourceType, current.autoSourcePlaylistId)
            val sameShuffleSource = shuffleCycleSourceType == current.autoSourceType &&
                shuffleCyclePlaylistId == current.autoSourcePlaylistId
            var candidates = autoSource.filter {
                it.id !in alreadyPlayed && (if (sameShuffleSource) it.id !in shufflePlayedTrackIds.orEmpty() else true)
            }
            if (candidates.isEmpty() && current.repeatMode == RepeatMode.ALL) {
                candidates = autoSource.filter { it.id != anchorId }
            }
            candidates.randomOrNull()
        }

        return listOfNotNull(previousTrack, nextQueueTrack ?: nextAutoTrack)
            .filter { it.id != currentTrack.id }
            .distinctBy { it.id }
    }

    private fun advancePlayback(fromNaturalEnd: Boolean) {
        if (advancing) return
        advancing = true
        scope.launch {
            try {
                val original = mutableState.value
                var current = original
                val cursor = effectiveQueueCursor(current)
                val nextQueueIndex = cursor + 1
                val hasNextQueueTrack = nextQueueIndex in current.queue.indices

                if (
                    fromNaturalEnd && current.repeatMode == RepeatMode.ONE && !hasNextQueueTrack &&
                    current.sleepTimerMode !in setOf(SleepTimerMode.END_OF_TRACK, SleepTimerMode.END_OF_QUEUE, SleepTimerMode.END_OF_SOURCE)
                ) {
                    player.seekTo(0L)
                    player.play()
                    mutableState.value = current.copy(positionMs = 0L, isPlaying = true)
                    persistCurrentState(positionMs = 0L)
                    return@launch
                }

                current = completeCurrentQueueTrack(current)
                if (current.queue != original.queue) mutableState.value = current

                if (fromNaturalEnd && current.sleepTimerMode == SleepTimerMode.END_OF_TRACK) {
                    if (current.queue != original.queue) persistCurrentState(persistQueue = true)
                    stopForSleepTimer()
                    return@launch
                }
                if (hasNextQueueTrack) {
                    val nextQueued = current.queue[nextQueueIndex]
                    val tail = current.queue.last()
                    autoAnchorTrackId = tail.track.id
                    mutableState.value = current.copy(
                        queueCursor = nextQueueIndex,
                        autoSourceType = tail.sourceType,
                        autoSourcePlaylistId = tail.sourcePlaylistId,
                    )
                    startTrack(nextQueued.track, nextQueued.sourceType, nextQueued.sourcePlaylistId,
                        tail.sourceType, tail.sourcePlaylistId, tail.track.id)
                    if (current.queue != original.queue) persistCurrentState(persistQueue = true)
                    return@launch
                }

                if (fromNaturalEnd && current.sleepTimerMode == SleepTimerMode.END_OF_QUEUE) {
                    if (current.queue != original.queue) persistCurrentState(persistQueue = true)
                    stopForSleepTimer()
                    return@launch
                }

                val sourceTracks = repository.sourceTracks(current.autoSourceType, current.autoSourcePlaylistId)
                val anchorId = autoAnchorTrackId ?: current.track?.id
                if (fromNaturalEnd && current.sleepTimerMode == SleepTimerMode.END_OF_SOURCE && sourceHasFinished(sourceTracks, current, anchorId)) {
                    if (current.queue != original.queue) persistCurrentState(persistQueue = true)
                    stopForSleepTimer()
                    return@launch
                }

                val nextTrack = if (current.shuffleEnabled) {
                    nextShuffledTrack(sourceTracks, current, anchorId)
                } else {
                    val anchorIndex = sourceTracks.indexOfFirst { it.id == anchorId }
                    sourceTracks.getOrNull((anchorIndex + 1).coerceAtLeast(0))
                        ?: if (current.repeatMode == RepeatMode.ALL) sourceTracks.firstOrNull() else null
                }
                if (nextTrack != null && (nextTrack.id != anchorId || current.repeatMode == RepeatMode.ALL)) {
                    startTrack(nextTrack, current.autoSourceType, current.autoSourcePlaylistId,
                        current.autoSourceType, current.autoSourcePlaylistId, nextTrack.id)
                    if (current.queue != original.queue) persistCurrentState(persistQueue = true)
                } else {
                    player.pause()
                    abandonAudioFocus()
                    player.seekTo(0L)
                    mutableState.value = mutableState.value.copy(positionMs = 0L, isPlaying = false)
                    persistCurrentState(positionMs = 0L, persistQueue = current.queue != original.queue)
                }
            } finally {
                advancing = false
            }
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        mutableState.value = mutableState.value.copy(isPlaying = isPlaying)
        persistCurrentState(player.currentPosition)
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, @Player.PlayWhenReadyChangeReason reason: Int) {
        if (playWhenReady && !requestAudioFocus()) {
            player.pause()
        } else if (!playWhenReady && !pausingForAudioFocus) {
            abandonAudioFocus()
        }
    }

    private fun pauseForAudioFocus() {
        pausingForAudioFocus = true
        player.pause()
        pausingForAudioFocus = false
    }

    private fun requestAudioFocus(): Boolean {
        if (audioFocusHeld) return true
        val result = audioManager.requestAudioFocus(audioFocusRequest)
        audioFocusHeld = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        resumeAfterAudioFocusGain = false
        return audioFocusHeld
    }

    private fun abandonAudioFocus() {
        resumeAfterAudioFocusGain = false
        if (audioFocusHeld) audioManager.abandonAudioFocusRequest(audioFocusRequest)
        audioFocusHeld = false
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) advancePlayback(fromNaturalEnd = true)
    }

    private fun startPositionPersistence() {
        persistJob?.cancel()
        persistJob = scope.launch {
            while (true) {
                delay(1_000)
                persistCurrentState(player.currentPosition)
            }
        }
    }

    fun checkpointPlaybackState() {
        if (!restorationComplete.isCompleted) return
        persistCurrentState(player.currentPosition, persistQueue = true)
    }

    private fun startPositionUpdates() {
        positionJob?.cancel()
        positionJob = scope.launch {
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

    private fun sourceHasFinished(sourceTracks: List<MusicTrack>, state: PlaybackState, anchorId: String?): Boolean {
        if (sourceTracks.isEmpty()) return true
        if (state.shuffleEnabled) {
            val played = shufflePlayedTrackIds.orEmpty() + listOfNotNull(anchorId)
            return sourceTracks.all { it.id in played }
        }
        val anchorIndex = sourceTracks.indexOfFirst { it.id == anchorId }
        return anchorIndex >= sourceTracks.lastIndex
    }

    private fun stopForSleepTimer() {
        player.pause()
        abandonAudioFocus()
        val position = player.currentPosition.coerceAtLeast(0L)
        mutableState.value = mutableState.value.copy(
            isPlaying = false,
            positionMs = position,
            sleepTimerMode = SleepTimerMode.OFF,
            sleepTimerDeadlineMs = null,
        )
        persistCurrentState(positionMs = position)
    }

    private fun persistCurrentState(positionMs: Long = player.currentPosition, persistQueue: Boolean = false) {
        val state = mutableState.value
        scope.launch {
            persistenceMutex.withLock {
                if (persistQueue) {
                    repository.replacePlaybackQueue(
                        state.queue.mapIndexed { index, item ->
                            PlaybackQueueEntry(index, item.track.id, item.sourcePlaylistId, item.sourceType, item.isCompleted)
                        },
                    )
                }
                saveSession(state, positionMs)
            }
        }
    }

    private suspend fun saveSession(state: PlaybackState, positionMs: Long) {
        repository.savePlaybackSession(
            PlaybackSessionEntity(
                currentTrackId = state.track?.id,
                currentSourceType = state.currentSourceType,
                currentSourcePlaylistId = state.currentSourcePlaylistId,
                autoSourceType = state.autoSourceType,
                autoSourcePlaylistId = state.autoSourcePlaylistId,
                autoAnchorTrackId = autoAnchorTrackId ?: state.track?.id,
                manualQueueCursor = state.queueCursor,
                positionMs = positionMs.coerceAtLeast(0L),
                repeatMode = state.repeatMode.storageValue,
                shuffleEnabled = state.shuffleEnabled,
                shuffleCycleSourceType = shuffleCycleSourceType,
                shuffleCyclePlaylistId = shuffleCyclePlaylistId,
                shufflePlayedTrackIds = shufflePlayedTrackIds?.joinToString("\n"),
                sleepTimerMode = state.sleepTimerMode.name,
                sleepTimerDeadlineMs = state.sleepTimerDeadlineMs,
            ),
        )
    }

    private fun consumedIdsForSource(
        state: PlaybackState,
        sourceIds: Set<String>,
        sourceType: String,
        playlistId: String?,
    ): Set<String> = buildSet {
        autoAnchorTrackId?.takeIf { it in sourceIds }?.let(::add)
        if (state.currentSourceType == sourceType && state.currentSourcePlaylistId == playlistId) {
            state.track?.id?.takeIf { it in sourceIds }?.let(::add)
        }
        state.queue.map { it.track.id }.filter { it in sourceIds }.forEach(::add)
    }

    private fun ensureShuffleCycle(
        sourceType: String,
        playlistId: String?,
        sourceTracks: List<MusicTrack>,
        alreadyPlayed: Set<String>,
    ) {
        val sourceIds = sourceTracks.map { it.id }.toSet()
        val sameSource = shuffleCycleSourceType == sourceType && shuffleCyclePlaylistId == playlistId
        val played = if (sameSource) shufflePlayedTrackIds.orEmpty().filter { it in sourceIds }.toMutableSet() else mutableSetOf()
        played.addAll(alreadyPlayed.filter { it in sourceIds })
        shuffleCycleSourceType = sourceType
        shuffleCyclePlaylistId = playlistId
        shufflePlayedTrackIds = played
    }

    private fun nextShuffledTrack(
        sourceTracks: List<MusicTrack>,
        state: PlaybackState,
        anchorId: String?,
    ): MusicTrack? {
        if (sourceTracks.isEmpty()) return null
        val sourceIds = sourceTracks.map { it.id }.toSet()
        ensureShuffleCycle(
            state.autoSourceType,
            state.autoSourcePlaylistId,
            sourceTracks,
            consumedIdsForSource(state, sourceIds, state.autoSourceType, state.autoSourcePlaylistId),
        )
        var candidates = sourceTracks.filter { it.id !in shufflePlayedTrackIds.orEmpty() }
        if (candidates.isEmpty()) {
            if (state.repeatMode != RepeatMode.ALL) return null
            shufflePlayedTrackIds = mutableSetOf<String>().apply {
                anchorId?.takeIf { it in sourceIds }?.let(::add)
            }
            candidates = sourceTracks.filter { it.id !in shufflePlayedTrackIds.orEmpty() }
            if (candidates.isEmpty()) candidates = sourceTracks
        }
        val next = candidates.random()
        shufflePlayedTrackIds?.add(next.id)
        return next
    }

    private suspend fun resolveQueue(entries: List<PlaybackQueueEntry>): List<QueuedTrack> =
        entries.mapNotNull { entry ->
            repository.getTrack(entry.trackId)?.let {
                QueuedTrack(it, entry.sourceType, entry.sourcePlaylistId, entry.isCompleted)
            }
        }

    internal fun mediaSessionPlayer(): ExoPlayer = player

    private suspend fun ensurePlaybackServiceReady() {
        if (serviceController != null) return
        val future = serviceControllerFuture ?: MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, MusicPlaybackService::class.java)),
        ).buildAsync().also { serviceControllerFuture = it }
        try {
            serviceController = future.awaitController()
            Log.i("LocalAudioPlayer", "Connected to playback media session")
        } catch (error: Exception) {
            serviceControllerFuture = null
            Log.e("LocalAudioPlayer", "Could not connect to playback media session", error)
        }
    }

    private suspend fun ListenableFuture<MediaController>.awaitController(): MediaController =
        suspendCancellableCoroutine { continuation ->
            addListener(
                {
                    try {
                        val controller = get()
                        if (continuation.isActive) continuation.resume(controller)
                    } catch (error: ExecutionException) {
                        if (continuation.isActive) continuation.resumeWithException(error.cause ?: error)
                    } catch (error: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                },
                MoreExecutors.directExecutor(),
            )
        }

    private fun mediaItem(track: MusicTrack): MediaItem {
        val artworkData = notificationArtworkCache.get(notificationArtworkCacheKey(track))
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.fromFile(File(track.filePath)))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(if (artworkData == null) notificationArtworkUri(track) else null)
                    .apply {
                        artworkData?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
                    }
                    .build(),
            )
            .build()
    }

    private fun loadNotificationArtwork(track: MusicTrack) {
        notificationArtworkJob?.cancel()
        val artworkUri = notificationArtworkUri(track) ?: return
        val cacheKey = notificationArtworkCacheKey(track)
        notificationArtworkJob = scope.launch {
            val artworkData = notificationArtworkCache.get(cacheKey) ?: withContext(Dispatchers.IO) {
                runCatching { loadSquareNotificationArtwork(artworkUri) }.getOrNull()
            } ?: return@launch
            notificationArtworkCache.put(cacheKey, artworkData)

            val currentItem = player.currentMediaItem ?: return@launch
            val currentIndex = player.currentMediaItemIndex
            if (currentItem.mediaId != track.id || mutableState.value.track?.id != track.id) return@launch
            val updatedItem = currentItem.buildUpon()
                .setMediaMetadata(
                    currentItem.mediaMetadata.buildUpon()
                        .setArtworkUri(null)
                        .setArtworkData(artworkData, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                        .build(),
                )
                .build()
            player.replaceMediaItem(currentIndex, updatedItem)
        }
    }

    private fun loadSquareNotificationArtwork(uri: Uri): ByteArray? {
        val input = when {
            uri.scheme == "http" || uri.scheme == "https" -> URL(uri.toString()).openConnection().apply {
                connectTimeout = 5_000
                readTimeout = 5_000
            }.getInputStream()
            uri.scheme == "file" -> File(uri.path.orEmpty()).inputStream()
            else -> context.contentResolver.openInputStream(uri)
        } ?: return null
        val imageBytes = input.use { it.readBytes() }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > 2048 || bounds.outHeight / sampleSize > 2048) sampleSize *= 2
        val decoded = BitmapFactory.decodeByteArray(
            imageBytes,
            0,
            imageBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        ) ?: return null
        val isYouTubeArtwork = uri.host?.endsWith("ytimg.com") == true
        val cropped = if (isYouTubeArtwork) cropYouTubeArtwork(decoded) else cropArtworkToSquare(decoded)
        val outputSize = cropped.width.coerceAtMost(1024).coerceAtLeast(512)
        val output = if (cropped.width == outputSize) cropped else Bitmap.createScaledBitmap(cropped, outputSize, outputSize, true)
        val data = ByteArrayOutputStream().use { stream ->
            output.compress(Bitmap.CompressFormat.JPEG, 92, stream)
            stream.toByteArray()
        }
        if (output !== cropped) output.recycle()
        if (cropped !== decoded) cropped.recycle()
        decoded.recycle()
        return data
    }

    private fun notificationArtworkCacheKey(track: MusicTrack): String =
        "${track.id}:${notificationArtworkUri(track)}"

    private fun notificationArtworkUri(track: MusicTrack): Uri? {
        val uri = track.artworkUri?.let(Uri::parse)
            ?: track.id.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
                ?.let { Uri.parse("https://i.ytimg.com/vi/$it/hqdefault.jpg") }
            ?: return null
        if (uri.host?.endsWith("ytimg.com") != true) return uri
        val path = uri.path.orEmpty()
        return if (path.endsWith("hqdefault.jpg") || path.endsWith("mqdefault.jpg")) {
            uri.buildUpon().path(path.substringBeforeLast('/') + "/maxresdefault.jpg").build()
        } else {
            uri
        }
    }

    fun release() {
        persistJob?.cancel()
        positionJob?.cancel()
        serviceController?.release()
        serviceController = null
        serviceControllerFuture?.cancel(false)
        serviceControllerFuture = null
        scope.launch {
            saveSession(mutableState.value, player.currentPosition)
            player.removeListener(this@LocalAudioPlayer)
            player.release()
            scope.cancel()
        }
    }

    companion object {
        @Volatile
        private var instance: LocalAudioPlayer? = null

        fun getInstance(context: Context, repository: MusicLibraryRepository): LocalAudioPlayer =
            instance ?: synchronized(this) {
                instance ?: LocalAudioPlayer(context.applicationContext, repository).also { instance = it }
            }

        internal fun activeInstance(): LocalAudioPlayer? = instance

        internal fun dispatchPrevious() {
            instance?.skipToPrevious()
        }

        internal fun dispatchNext() {
            instance?.skipToNext()
        }
    }
}
