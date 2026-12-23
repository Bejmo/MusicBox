package com.musicbox.app.player

import android.content.Context
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.PlaybackQueueEntry
import com.musicbox.app.data.PlaybackSessionEntity
import com.musicbox.app.data.PlaybackSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Saves and restores what was playing across app restarts. */
internal class PlaybackSessionStore(
    private val context: Context,
    private val repository: MusicLibraryRepository,
) {
    private val mutex = Mutex()

    /** Restores the last session into [shuffle] and returns the state plus its anchor track. */
    suspend fun restore(shuffle: ShuffleCycle): Pair<PlaybackState, String?> {
        val session = repository.playbackSession()
        shuffle.restore(session?.shuffleCycleSourceType, session?.shuffleCyclePlaylistId, session?.shufflePlayedTrackIds)
        val queue = repository.playbackQueue().mapNotNull { entry ->
            repository.getTrack(entry.trackId)?.let {
                QueuedTrack(it, entry.sourceType, entry.sourcePlaylistId, entry.isCompleted)
            }
        }
        val track = session?.currentTrackId?.let { repository.getTrack(it) }
        val savedCursor = session?.manualQueueCursor?.coerceIn(-1, queue.lastIndex) ?: -1
        val cursor = savedCursor.takeIf { it in queue.indices && queue[it].track.id == track?.id }
            ?: queue.indexOfFirst { it.track.id == track?.id }.takeIf { it >= 0 }
            ?: savedCursor
        val state = PlaybackState(
            track = track,
            positionMs = session?.positionMs?.coerceAtLeast(0L) ?: 0L,
            repeatMode = restoreRepeatMode(session),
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
        return state to session?.autoAnchorTrackId
    }

    suspend fun save(
        state: PlaybackState,
        positionMs: Long,
        anchorTrackId: String?,
        shuffle: ShuffleCycle,
        includeQueue: Boolean,
    ) {
        val session = PlaybackSessionEntity(
            currentTrackId = state.track?.id,
            currentSourceType = state.currentSourceType,
            currentSourcePlaylistId = state.currentSourcePlaylistId,
            autoSourceType = state.autoSourceType,
            autoSourcePlaylistId = state.autoSourcePlaylistId,
            autoAnchorTrackId = anchorTrackId ?: state.track?.id,
            manualQueueCursor = state.queueCursor,
            positionMs = positionMs.coerceAtLeast(0L),
            repeatMode = state.repeatMode.storageValue,
            shuffleEnabled = state.shuffleEnabled,
            shuffleCycleSourceType = shuffle.sourceType,
            shuffleCyclePlaylistId = shuffle.playlistId,
            shufflePlayedTrackIds = shuffle.serializedPlayedIds,
            sleepTimerMode = state.sleepTimerMode.name,
            sleepTimerDeadlineMs = state.sleepTimerDeadlineMs,
        )
        mutex.withLock {
            if (includeQueue) {
                repository.replacePlaybackQueue(
                    state.queue.mapIndexed { index, item ->
                        PlaybackQueueEntry(index, item.track.id, item.sourcePlaylistId, item.sourceType, item.isCompleted)
                    },
                )
            }
            repository.savePlaybackSession(session)
        }
    }

    /** Repeat-all became the default once; installs that predate it are migrated here. */
    private suspend fun restoreRepeatMode(session: PlaybackSessionEntity?): RepeatMode {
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
        return repeatMode
    }
}
