package com.musicbox.app.player

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource

/** What happens after the current track: decided once, then preloaded and applied as is. */
internal sealed interface NextStep {
    /** The first pending entry or, without any, the next one of the thread. */
    data class Queued(val item: QueuedTrack) : NextStep

    /** The source that was playing goes on with [item], which comes after [anchorId]. */
    data class FromSource(val item: QueuedTrack, val anchorId: String?, val source: List<MusicTrack>) : NextStep

    data object Replay : NextStep
    data object SleepStop : NextStep

    /** Nothing follows. */
    data object End : NextStep

    companion object {
        private val STOP_MODES =
            setOf(SleepTimerMode.END_OF_TRACK, SleepTimerMode.END_OF_QUEUE, SleepTimerMode.END_OF_SOURCE)

        /**
         * [naturalEnd] is true when the track finishes by itself, false for the next button, which
         * ignores repeat-one and the sleep timer. [source] is only read once thread and pending
         * tracks run out. [shuffle] is not changed: the pick does not count as played yet.
         */
        fun decide(
            state: PlaybackState,
            naturalEnd: Boolean,
            source: List<MusicTrack>,
            shuffle: ShuffleCycle,
        ): NextStep {
            fun stopsAfter(mode: SleepTimerMode) = naturalEnd && state.sleepTimerMode == mode

            if (
                naturalEnd && state.repeatMode == RepeatMode.ONE && state.queue.isEmpty() &&
                state.sleepTimerMode !in STOP_MODES
            ) {
                return Replay
            }
            if (stopsAfter(SleepTimerMode.END_OF_TRACK)) return SleepStop
            PlaybackQueue.next(state)?.let { next ->
                return PlaybackQueue.current(next)?.let(::Queued) ?: End
            }
            if (stopsAfter(SleepTimerMode.END_OF_QUEUE)) return SleepStop

            val after = PlaybackQueue.afterSource(state)
            val type = after?.sourceType ?: PlaybackSource.LIBRARY
            val playlistId = after?.sourcePlaylistId
            val anchorId = after?.track?.id ?: state.track?.id
            val consumed = ShuffleCycle.consumedIds(state, source, type, playlistId)
            if (stopsAfter(SleepTimerMode.END_OF_SOURCE)) {
                val finished = when {
                    source.isEmpty() -> true
                    state.shuffleEnabled -> shuffle.hasPlayedAll(type, playlistId, source, consumed, anchorId)
                    else -> source.indexOfFirst { it.id == anchorId } >= source.lastIndex
                }
                if (finished) return SleepStop
            }

            val repeatAll = state.repeatMode == RepeatMode.ALL
            val track = if (state.shuffleEnabled) {
                shuffle.upcoming(type, playlistId, source, consumed, anchorId, repeatAll).firstOrNull()
            } else {
                SourceOrder.next(source, anchorId, repeatAll)
            }
            return if (track != null && (track.id != anchorId || repeatAll)) {
                FromSource(QueuedTrack(track, type, playlistId), anchorId, source)
            } else {
                End
            }
        }
    }
}
