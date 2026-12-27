package com.musicbox.app.player

import com.musicbox.app.data.MusicTrack
import java.util.UUID

data class QueuedTrack(
    val track: MusicTrack,
    val sourceType: String,
    val sourcePlaylistId: String?,
    val entryId: String = UUID.randomUUID().toString(),
)

/** What the previous and next buttons lead to from the entry [entryId]. Null where they do not change the track. */
data class TrackNeighbors(val entryId: String, val previous: MusicTrack?, val next: MusicTrack?)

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
        fun fromStorage(value: Int): RepeatMode = entries.firstOrNull { it.storageValue == value } ?: OFF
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
        fun fromStorage(value: String?): SleepTimerMode = entries.firstOrNull { it.name == value } ?: OFF
    }
}

data class PlaybackState(
    val track: MusicTrack? = null,
    val isPlaying: Boolean = false,
    /** It is going to play, but the audio of YouTube has not arrived yet. */
    val isLoading: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.ALL,
    val shuffleEnabled: Boolean = false,
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF,
    val sleepTimerDeadlineMs: Long? = null,
    /** Tracks actually played, oldest first; [threadCursor] points at the current one. */
    val thread: List<QueuedTrack> = emptyList(),
    val threadCursor: Int = -1,
    /** Pending tracks, played once the thread runs out. */
    val queue: List<QueuedTrack> = emptyList(),
    /** The last track played from its own list and not from [queue]: that list goes on after it. */
    val sourceAnchor: QueuedTrack? = null,
)
