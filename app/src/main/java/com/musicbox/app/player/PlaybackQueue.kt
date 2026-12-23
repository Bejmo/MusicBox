package com.musicbox.app.player

/** Operations on the manual queue. Pure functions: they never touch the audio engine. */
internal object PlaybackQueue {
    data class Change(val queue: List<QueuedTrack>, val cursor: Int)

    /** Source that automatic playback continues from, and the track it continues after. */
    data class Continuation(val sourceType: String, val sourcePlaylistId: String?, val anchorTrackId: String?)

    /** The stored cursor can lag behind the playing track, so the playing track wins. */
    fun effectiveCursor(state: PlaybackState): Int {
        val preferred = state.queueCursor.takeIf { index ->
            index in state.queue.indices && state.queue[index].track.id == state.track?.id
        } ?: -1
        val activeIndex = if (preferred >= 0) preferred else {
            state.track?.id?.let { id -> state.queue.indexOfFirst { it.track.id == id } } ?: -1
        }
        return (activeIndex.takeIf { it >= 0 } ?: state.queueCursor).coerceIn(-1, state.queue.lastIndex)
    }

    fun insert(state: PlaybackState, item: QueuedTrack, afterCurrent: Boolean): Change {
        val cursor = effectiveCursor(state)
        val insertAt = if (afterCurrent) (cursor + 1).coerceIn(0, state.queue.size) else state.queue.size
        val queue = state.queue.toMutableList().apply { add(insertAt, item) }
        return Change(queue, if (cursor >= insertAt) cursor + 1 else cursor)
    }

    /**
     * Selects an entry for playback. With [moveToNextPosition] it is moved right after the cursor.
     * The returned cursor points at the selected entry. Null if the entry is not queued.
     */
    fun select(state: PlaybackState, entryId: String, moveToNextPosition: Boolean): Change? {
        val originalIndex = state.queue.indexOfFirst { it.entryId == entryId }
        if (originalIndex < 0) return null
        val queue = state.queue.toMutableList()
        val cursor = effectiveCursor(state)
        if (!moveToNextPosition || originalIndex == cursor) return Change(queue, originalIndex)
        val selected = queue.removeAt(originalIndex)
        val insertAt = (cursor + 1).coerceIn(0, queue.size)
        queue.add(insertAt, selected)
        return Change(queue, insertAt)
    }

    fun remove(state: PlaybackState, entryId: String): Change? {
        val currentCursor = effectiveCursor(state)
        val index = state.queue.indexOfFirst { it.entryId == entryId }
        if (index < 0) return null
        val queue = state.queue.toMutableList().apply { removeAt(index) }
        val cursor = if (index <= currentCursor) currentCursor - 1 else currentCursor
        return Change(queue, cursor.coerceAtMost(queue.lastIndex))
    }

    /** Drops every entry of the deleted tracks. */
    fun forget(state: PlaybackState, trackIds: Set<String>): Change {
        val oldCursor = effectiveCursor(state)
        val queue = state.queue.filterNot { it.track.id in trackIds }
        val oldCursorTrackId = state.queue.getOrNull(oldCursor)?.track?.id
        val cursor = if (oldCursorTrackId != null && oldCursorTrackId !in trackIds) {
            queue.indexOfFirst { it.track.id == oldCursorTrackId }
        } else if (oldCursor < 0) {
            -1
        } else {
            state.queue.take(oldCursor).count { it.track.id !in trackIds } - 1
        }
        return Change(queue, cursor.coerceAtMost(queue.lastIndex))
    }

    /** Moves a pending entry [offset] places among the pending ones. Null if it cannot move. */
    fun move(state: PlaybackState, entryId: String, offset: Int): Change? {
        val currentCursor = effectiveCursor(state)
        val pendingIndices = state.queue.indices.filter { !state.queue[it].isCompleted }
        val from = state.queue.indexOfFirst { it.entryId == entryId && !it.isCompleted }
        if (from < 0) return null
        val to = pendingIndices.getOrNull(pendingIndices.indexOf(from) + offset) ?: return null
        val playingEntryId = state.queue.getOrNull(currentCursor)
            ?.takeIf { it.track.id == state.track?.id }
            ?.entryId
        val queue = state.queue.toMutableList().apply { add(to, removeAt(from)) }
        val cursor = playingEntryId?.let { id -> queue.indexOfFirst { it.entryId == id } } ?: currentCursor
        return Change(queue, cursor.coerceAtMost(queue.lastIndex))
    }

    fun completeCurrent(state: PlaybackState): PlaybackState {
        val index = effectiveCursor(state)
        if (index !in state.queue.indices || state.queue[index].isCompleted) return state
        val queue = state.queue.toMutableList()
        queue[index] = queue[index].copy(isCompleted = true)
        return state.copy(queue = queue)
    }

    /** Where playback continues after the queue was edited. */
    fun continuation(state: PlaybackState, change: Change): Continuation {
        val (queue, cursor) = change
        val tail = queue.lastOrNull()
        val currentIsQueuedTrack = cursor in queue.indices && queue[cursor].track.id == state.track?.id
        val queueHasUpcomingTrack = cursor + 1 < queue.size
        return if (tail != null && (queueHasUpcomingTrack || currentIsQueuedTrack)) {
            Continuation(tail.sourceType, tail.sourcePlaylistId, tail.track.id)
        } else {
            Continuation(state.currentSourceType, state.currentSourcePlaylistId, state.track?.id)
        }
    }
}
