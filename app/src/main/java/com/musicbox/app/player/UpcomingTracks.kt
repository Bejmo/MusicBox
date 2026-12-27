package com.musicbox.app.player

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource

/** What plays after the current track and the pending ones, in order. */
data class UpcomingTracks(
    /** Rest of the thread after going back. Empty with pending tracks, which skip it. */
    val thread: List<QueuedTrack>,
    /** How the source goes on. */
    val source: List<MusicTrack>,
    val sourceType: String,
    val sourcePlaylistId: String?,
) {
    val tracks: List<MusicTrack> = thread.map { it.track } + source

    companion object {
        /** [source] has the tracks of the list of [PlaybackQueue.afterSource]. */
        internal fun of(state: PlaybackState, source: List<MusicTrack>, shuffle: ShuffleCycle): UpcomingTracks {
            val after = PlaybackQueue.afterSource(state)
            val type = after?.sourceType ?: PlaybackSource.LIBRARY
            val playlistId = after?.sourcePlaylistId
            val anchorId = after?.track?.id ?: state.track?.id
            val repeatAll = state.repeatMode == RepeatMode.ALL
            return UpcomingTracks(
                thread = if (state.queue.isEmpty()) state.thread.drop(state.threadCursor + 1) else emptyList(),
                source = if (state.shuffleEnabled) {
                    val consumed = ShuffleCycle.consumedIds(state, source, type, playlistId)
                    shuffle.upcoming(type, playlistId, source, consumed, anchorId, repeatAll)
                } else {
                    SourceOrder.upcoming(source, anchorId, repeatAll)
                },
                sourceType = type,
                sourcePlaylistId = playlistId,
            )
        }
    }
}
