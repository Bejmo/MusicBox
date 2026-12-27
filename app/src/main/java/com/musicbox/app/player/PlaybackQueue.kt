package com.musicbox.app.player

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.restoreRemoved

/**
 * The AIMP-style queue: a thread of the tracks actually played, with a cursor on the current one,
 * followed by the pending tracks. Pure functions: they never touch the audio engine.
 */
internal object PlaybackQueue {
    const val MAX_THREAD_SIZE = 200

    /** One row of the saved queue: [played] rows belong to the thread, the rest are pending. */
    data class SavedEntry(val position: Int, val item: QueuedTrack, val played: Boolean)

    fun current(state: PlaybackState): QueuedTrack? = state.thread.getOrNull(state.threadCursor)

    /**
     * Entry whose source playback continues from once the thread and the pending tracks run out. The
     * pending tracks do not change it, whatever list they were added from.
     */
    fun afterSource(state: PlaybackState): QueuedTrack? = state.sourceAnchor ?: state.thread.lastOrNull()

    /**
     * Plays [item] at the end of the thread, wherever the cursor is, and goes on from it through its
     * source. A track that is already last is not repeated in the thread.
     */
    fun play(state: PlaybackState, item: QueuedTrack): PlaybackState {
        val last = state.thread.lastOrNull()
        val thread = if (last?.track?.id == item.track.id) {
            state.thread.dropLast(1) + item.copy(entryId = last.entryId)
        } else {
            state.thread + item
        }
        return state.copy(sourceAnchor = item).withThread(thread, thread.lastIndex)
    }

    /** Puts [item] before the whole thread and moves the cursor to it. */
    fun prepend(state: PlaybackState, item: QueuedTrack): PlaybackState =
        state.withThread(listOf(item) + state.thread, 0)

    /**
     * The first pending track, skipping what is left of the thread after going back. Without pending
     * tracks, forward through the thread. Null if the source has to continue.
     */
    fun next(state: PlaybackState): PlaybackState? {
        state.queue.firstOrNull()?.let { return select(state, it.entryId) }
        return if (state.threadCursor < state.thread.lastIndex) state.copy(threadCursor = state.threadCursor + 1) else null
    }

    /** One step back in the thread. Null at its start. */
    fun back(state: PlaybackState): PlaybackState? =
        if (state.threadCursor > 0) state.copy(threadCursor = state.threadCursor - 1) else null

    /** Moves to an entry of the thread. Null if it is not there. */
    fun goTo(state: PlaybackState, entryId: String): PlaybackState? {
        val index = state.thread.indexOfFirst { it.entryId == entryId }
        return if (index < 0) null else state.copy(threadCursor = index)
    }

    /**
     * Plays a pending entry: it leaves the queue for the end of the thread. Null if it is not pending.
     * Its source only counts when nothing had been played before.
     */
    fun select(state: PlaybackState, entryId: String): PlaybackState? {
        val pending = state.queue.firstOrNull { it.entryId == entryId } ?: return null
        val thread = state.thread + pending
        return state.copy(queue = state.queue - pending, sourceAnchor = afterSource(state) ?: pending).withThread(thread, thread.lastIndex)
    }

    fun playNext(state: PlaybackState, item: QueuedTrack): PlaybackState = state.copy(queue = listOf(item) + state.queue)

    fun enqueue(state: PlaybackState, item: QueuedTrack): PlaybackState = state.copy(queue = state.queue + item)

    /** Removes a pending entry. Null if it is not pending. */
    fun remove(state: PlaybackState, entryId: String): PlaybackState? {
        val queue = state.queue.filterNot { it.entryId == entryId }
        return if (queue.size == state.queue.size) null else state.copy(queue = queue)
    }

    /** Puts back entries removed from the pending queue [before]. Null if there is nothing to restore. */
    fun putBack(state: PlaybackState, before: List<QueuedTrack>, entryIds: Set<String>): PlaybackState? {
        val queue = restoreRemoved(state.queue, before, entryIds, QueuedTrack::entryId)
        return if (queue.size == state.queue.size) null else state.copy(queue = queue)
    }

    /** Moves a pending entry [offset] places. Null if it cannot move. */
    fun move(state: PlaybackState, entryId: String, offset: Int): PlaybackState? {
        val from = state.queue.indexOfFirst { it.entryId == entryId }
        val to = from + offset
        if (from < 0 || to !in state.queue.indices) return null
        return state.copy(queue = state.queue.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Removes the pending tracks; the thread stays. */
    fun clear(state: PlaybackState): PlaybackState = state.copy(queue = emptyList())

    /**
     * Drops every entry of the deleted tracks. The cursor stays on the current entry, or moves to the
     * one before it if that was deleted. The source goes on from the last track of it that is left.
     */
    fun forget(state: PlaybackState, trackIds: Set<String>): PlaybackState {
        val thread = state.thread.filterNot { it.track.id in trackIds }
        val anchor = state.sourceAnchor
        return state.copy(
            thread = thread,
            threadCursor = state.thread.take(state.threadCursor + 1).count { it.track.id !in trackIds } - 1,
            queue = state.queue.filterNot { it.track.id in trackIds },
            sourceAnchor = if (anchor == null || anchor.track.id !in trackIds) {
                anchor
            } else {
                thread.lastOrNull { it.sourceType == anchor.sourceType && it.sourcePlaylistId == anchor.sourcePlaylistId } ?: anchor
            },
        )
    }

    /**
     * Swaps the copies of the tracks held by the state for their latest version, after a metadata
     * edit. Returns [state] itself if nothing changed; tracks absent from [tracks] are kept.
     */
    fun refresh(state: PlaybackState, tracks: Map<String, MusicTrack>): PlaybackState {
        fun QueuedTrack.latest(): QueuedTrack {
            val updated = tracks[track.id]
            return if (updated == null || updated == track) this else copy(track = updated)
        }
        val track = state.track?.let { tracks[it.id] ?: it }
        val thread = state.thread.map { it.latest() }
        val queue = state.queue.map { it.latest() }
        val anchor = state.sourceAnchor?.latest()
        return if (track == state.track && thread == state.thread && queue == state.queue && anchor == state.sourceAnchor) {
            state
        } else {
            state.copy(track = track, thread = thread, queue = queue, sourceAnchor = anchor)
        }
    }

    /**
     * Rebuilds thread and queue from the saved rows, which can have gaps where a track was deleted.
     * [savedCursor] is a row position and [current] the track that was playing, if it still exists.
     * Also reads sessions saved before the thread existed, where the playing queued track was still
     * pending and a track picked from a list was not stored at all.
     */
    fun restore(entries: List<SavedEntry>, savedCursor: Int, current: QueuedTrack?): PlaybackState {
        val thread = entries.filter { it.played }.map { it.item }.toMutableList()
        val queue = entries.filterNot { it.played }.map { it.item }.toMutableList()
        var cursor = entries.count { it.played && it.position <= savedCursor } - 1
        if (current != null) {
            val atCursor = entries.firstOrNull { it.position == savedCursor && it.item.track.id == current.track.id }
            if (atCursor == null || !atCursor.played) {
                val item = atCursor?.item?.also { queue.remove(it) } ?: current
                if (thread.lastOrNull()?.track?.id != item.track.id) thread.add(item)
                cursor = thread.lastIndex
            }
        }
        return PlaybackState(track = current?.track, queue = queue).withThread(thread, cursor)
    }

    /** Applies the size limit, dropping the oldest entries first but never the one at [cursor]. */
    private fun PlaybackState.withThread(thread: List<QueuedTrack>, cursor: Int): PlaybackState {
        val excess = (thread.size - MAX_THREAD_SIZE).coerceAtLeast(0)
        val fromStart = excess.coerceAtMost(cursor.coerceAtLeast(0))
        return copy(
            thread = thread.subList(fromStart, thread.size - (excess - fromStart)).toList(),
            threadCursor = cursor - fromStart,
        )
    }
}
