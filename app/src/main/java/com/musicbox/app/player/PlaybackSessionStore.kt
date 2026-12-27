package com.musicbox.app.player

import android.content.Context
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.PlaybackQueueEntry
import com.musicbox.app.data.PlaybackSessionEntity
import com.musicbox.app.data.PlaybackSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A saved session: the player state and where in the current track it was. */
internal data class RestoredSession(val state: PlaybackState, val positionMs: Long)

/** Saves and restores what was playing across app restarts. */
internal class PlaybackSessionStore(
    context: Context,
    private val repository: MusicLibraryRepository,
) {
    private val mutex = Mutex()
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private var savedSeed: Long? = null

    /** Restores the last session into [shuffle] and returns its state and position. */
    suspend fun restore(shuffle: ShuffleCycle): RestoredSession {
        val session = repository.playbackSession()
        shuffle.restore(session?.shuffleCycleSourceType, session?.shuffleCyclePlaylistId, session?.shufflePlayedTrackIds, savedShuffleSeed())
        val entries = repository.playbackQueue().mapNotNull { entry ->
            repository.getTrack(entry.trackId)?.let {
                val item = QueuedTrack(it, entry.sourceType, entry.sourcePlaylistId)
                PlaybackQueue.SavedEntry(entry.position, item, played = entry.isCompleted)
            }
        }
        val current = session?.currentTrackId?.let { repository.getTrack(it) }?.let {
            QueuedTrack(it, session.currentSourceType, session.currentSourcePlaylistId)
        }
        val anchor = session?.autoAnchorTrackId?.let { repository.getTrack(it) }?.let {
            QueuedTrack(it, session.autoSourceType, session.autoSourcePlaylistId)
        }
        val state = PlaybackQueue.restore(entries, session?.manualQueueCursor ?: -1, current).copy(
            repeatMode = restoreRepeatMode(session),
            shuffleEnabled = session?.shuffleEnabled ?: false,
            sleepTimerMode = SleepTimerMode.fromStorage(session?.sleepTimerMode),
            sleepTimerDeadlineMs = session?.sleepTimerDeadlineMs,
            sourceAnchor = anchor,
        )
        return RestoredSession(state, session?.positionMs?.coerceAtLeast(0L) ?: 0L)
    }

    suspend fun save(
        state: PlaybackState,
        positionMs: Long,
        shuffle: ShuffleCycle,
        includeQueue: Boolean,
    ) {
        val current = PlaybackQueue.current(state)
        val after = PlaybackQueue.afterSource(state)
        val session = PlaybackSessionEntity(
            currentTrackId = state.track?.id,
            currentSourceType = current?.sourceType ?: PlaybackSource.LIBRARY,
            currentSourcePlaylistId = current?.sourcePlaylistId,
            autoSourceType = after?.sourceType ?: PlaybackSource.LIBRARY,
            autoSourcePlaylistId = after?.sourcePlaylistId,
            autoAnchorTrackId = after?.track?.id,
            manualQueueCursor = state.threadCursor,
            positionMs = positionMs.coerceAtLeast(0L),
            repeatMode = state.repeatMode.storageValue,
            shuffleEnabled = state.shuffleEnabled,
            shuffleCycleSourceType = shuffle.sourceType,
            shuffleCyclePlaylistId = shuffle.playlistId,
            shufflePlayedTrackIds = shuffle.serializedPlayedIds,
            sleepTimerMode = state.sleepTimerMode.name,
            sleepTimerDeadlineMs = state.sleepTimerDeadlineMs,
        )
        saveShuffleSeed(shuffle.seed)
        mutex.withLock {
            if (includeQueue) {
                val entries = state.thread.map { it to true } + state.queue.map { it to false }
                repository.replacePlaybackQueue(
                    entries.mapIndexed { index, (item, played) ->
                        PlaybackQueueEntry(index, item.track.id, item.sourcePlaylistId, item.sourceType, played)
                    },
                )
            }
            repository.savePlaybackSession(session)
        }
    }

    private fun savedShuffleSeed(): Long? =
        if (preferences.contains(SHUFFLE_SEED)) preferences.getLong(SHUFFLE_SEED, 0L) else null

    /** The session is saved every second, and the order hardly ever changes. */
    private fun saveShuffleSeed(seed: Long) {
        if (seed == savedSeed) return
        savedSeed = seed
        preferences.edit().putLong(SHUFFLE_SEED, seed).apply()
    }

    /** Repeat-all became the default once; installs that predate it are migrated here. */
    private suspend fun restoreRepeatMode(session: PlaybackSessionEntity?): RepeatMode {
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

    private companion object {
        const val SHUFFLE_SEED = "shuffle_seed"
    }
}
