package com.musicbox.app.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackQueueEntry
import com.musicbox.app.data.PlaybackSessionEntity
import com.musicbox.app.data.PlaybackSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class QueuedTrack(
    val track: MusicTrack,
    val sourceType: String,
    val sourcePlaylistId: String?,
)

data class PlaybackState(
    val track: MusicTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val queue: List<QueuedTrack> = emptyList(),
    val queueCursor: Int = -1,
    val currentSourceType: String = PlaybackSource.LIBRARY,
    val currentSourcePlaylistId: String? = null,
    val autoSourceType: String = PlaybackSource.LIBRARY,
    val autoSourcePlaylistId: String? = null,
)

class LocalAudioPlayer(
    context: Context,
    private val repository: MusicLibraryRepository,
) : Player.Listener {
    private val player = ExoPlayer.Builder(context.applicationContext).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(PlaybackState())
    val state = mutableState.asStateFlow()
    private var persistJob: Job? = null
    private var positionJob: Job? = null
    private var advancing = false
    private var autoAnchorTrackId: String? = null

    init {
        player.addListener(this)
        scope.launch {
            val session = repository.playbackSession()
            autoAnchorTrackId = session?.autoAnchorTrackId
            val queue = resolveQueue(repository.playbackQueue())
            val trackId = session?.currentTrackId
            val track = if (trackId != null) repository.getTrack(trackId) else null
            val cursor = session?.manualQueueCursor?.coerceIn(-1, queue.lastIndex) ?: -1
            mutableState.value = PlaybackState(
                track = track,
                positionMs = session?.positionMs?.coerceAtLeast(0L) ?: 0L,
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
            }
            startPositionPersistence()
            startPositionUpdates()
        }
    }

    fun playNow(
        track: MusicTrack,
        sourceType: String = PlaybackSource.LIBRARY,
        sourcePlaylistId: String? = null,
    ) {
        startTrack(track, sourceType, sourcePlaylistId, sourceType, sourcePlaylistId, track.id)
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
        val current = mutableState.value
        if (current.track?.id == track.id || current.queue.any { it.track.id == track.id }) return
        val item = QueuedTrack(track, sourceType, sourcePlaylistId)
        val insertAt = if (playImmediatelyAfterCurrent) (current.queueCursor + 1).coerceIn(0, current.queue.size) else current.queue.size
        val queue = current.queue.toMutableList().apply { add(insertAt, item) }
        val newCursor = if (current.queueCursor >= insertAt) current.queueCursor + 1 else current.queueCursor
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

    fun playQueueItem(trackId: String) {
        val current = mutableState.value
        val index = current.queue.indexOfFirst { it.track.id == trackId }
        if (index < 0) return
        val item = current.queue[index]
        val tail = current.queue.last()
        autoAnchorTrackId = tail.track.id
        mutableState.value = current.copy(
            queueCursor = index,
            autoSourceType = tail.sourceType,
            autoSourcePlaylistId = tail.sourcePlaylistId,
        )
        startTrack(item.track, item.sourceType, item.sourcePlaylistId, tail.sourceType, tail.sourcePlaylistId, tail.track.id)
    }

    fun removeFromQueue(trackId: String) {
        val current = mutableState.value
        val index = current.queue.indexOfFirst { it.track.id == trackId }
        if (index < 0) return
        val queue = current.queue.toMutableList().apply { removeAt(index) }
        val cursor = when {
            index < current.queueCursor -> current.queueCursor - 1
            index == current.queueCursor -> current.queueCursor - 1
            else -> current.queueCursor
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
        val oldCursor = current.queueCursor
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

    fun moveInQueue(trackId: String, offset: Int) {
        val current = mutableState.value
        val from = current.queue.indexOfFirst { it.track.id == trackId }
        val to = from + offset
        if (from < 0 || to !in current.queue.indices) return
        val playingQueueTrackId = current.queue.getOrNull(current.queueCursor)?.track?.id
        val queue = current.queue.toMutableList().apply { add(to, removeAt(from)) }
        val cursor = playingQueueTrackId?.let { id -> queue.indexOfFirst { it.track.id == id } } ?: current.queueCursor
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
        player.setMediaItem(mediaItem(track))
        player.prepare()
        player.playWhenReady = true
        persistCurrentState(positionMs = 0L)
    }

    fun togglePlayback() {
        if (player.isPlaying) player.pause() else if (player.currentMediaItem != null) player.play()
    }

    fun seekTo(positionMs: Long) {
        val current = mutableState.value
        val duration = player.duration.takeIf { it > 0L } ?: current.track?.durationMs ?: 0L
        val target = positionMs.coerceIn(0L, duration.coerceAtLeast(0L))
        player.seekTo(target)
        mutableState.value = current.copy(positionMs = target)
        persistCurrentState(positionMs = target)
    }

    fun skipToNext() {
        advancePlayback()
    }

    fun skipToPrevious() {
        val current = mutableState.value
        val queueIndex = current.queueCursor.takeIf {
            it in current.queue.indices && current.queue[it].track.id == current.track?.id
        }
        if (queueIndex != null && queueIndex > 0) {
            playQueueItem(current.queue[queueIndex - 1].track.id)
            return
        }
        if (queueIndex == null && current.queueCursor in current.queue.indices) {
            playQueueItem(current.queue[current.queueCursor].track.id)
            return
        }
        scope.launch {
            val source = repository.sourceTracks(current.currentSourceType, current.currentSourcePlaylistId)
            val currentIndex = source.indexOfFirst { it.id == current.track?.id }
            val previous = source.getOrNull(currentIndex - 1)
            if (previous != null) {
                startTrack(previous, current.currentSourceType, current.currentSourcePlaylistId,
                    current.autoSourceType, current.autoSourcePlaylistId, autoAnchorTrackId)
            } else {
                seekTo(0L)
            }
        }
    }

    private fun advancePlayback() {
        if (advancing) return
        advancing = true
        scope.launch {
            try {
                val current = mutableState.value
                val nextQueueIndex = current.queueCursor + 1
                if (nextQueueIndex in current.queue.indices) {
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
                    return@launch
                }

                val sourceTracks = repository.sourceTracks(current.autoSourceType, current.autoSourcePlaylistId)
                val anchorId = autoAnchorTrackId ?: current.track?.id
                val anchorIndex = sourceTracks.indexOfFirst { it.id == anchorId }
                val nextTrack = sourceTracks.getOrNull((anchorIndex + 1).coerceAtLeast(0))
                if (nextTrack != null && nextTrack.id != anchorId) {
                    startTrack(nextTrack, current.autoSourceType, current.autoSourcePlaylistId,
                        current.autoSourceType, current.autoSourcePlaylistId, nextTrack.id)
                } else {
                    player.pause()
                    player.seekTo(0L)
                    mutableState.value = mutableState.value.copy(positionMs = 0L, isPlaying = false)
                    persistCurrentState(positionMs = 0L)
                }
            } finally {
                advancing = false
            }
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        mutableState.value = mutableState.value.copy(isPlaying = isPlaying)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) advancePlayback()
    }

    private fun startPositionPersistence() {
        persistJob?.cancel()
        persistJob = scope.launch {
            while (true) {
                delay(5_000)
                persistCurrentState(player.currentPosition)
            }
        }
    }

    private fun startPositionUpdates() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (true) {
                delay(250L)
                val current = mutableState.value
                val position = if (current.track == null) 0L else player.currentPosition.coerceAtLeast(0L)
                if (current.positionMs != position) {
                    mutableState.value = current.copy(positionMs = position)
                }
            }
        }
    }

    private fun persistCurrentState(positionMs: Long = player.currentPosition, persistQueue: Boolean = false) {
        val state = mutableState.value
        scope.launch {
            if (persistQueue) {
                repository.replacePlaybackQueue(
                    state.queue.mapIndexed { index, item ->
                        PlaybackQueueEntry(index, item.track.id, item.sourcePlaylistId, item.sourceType)
                    },
                )
            }
            saveSession(state, positionMs)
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
            ),
        )
    }

    private suspend fun resolveQueue(entries: List<PlaybackQueueEntry>): List<QueuedTrack> =
        entries.mapNotNull { entry ->
            repository.getTrack(entry.trackId)?.let { QueuedTrack(it, entry.sourceType, entry.sourcePlaylistId) }
        }

    private fun mediaItem(track: MusicTrack) = MediaItem.fromUri(Uri.fromFile(File(track.filePath)))

    fun release() {
        persistJob?.cancel()
        positionJob?.cancel()
        scope.launch {
            saveSession(mutableState.value, player.currentPosition)
            player.removeListener(this@LocalAudioPlayer)
            player.release()
            scope.cancel()
        }
    }
}
