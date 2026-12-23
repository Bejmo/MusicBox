package com.musicbox.app.player

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import java.util.UUID

data class QueuedTrack(
    val track: MusicTrack,
    val sourceType: String,
    val sourcePlaylistId: String?,
    val isCompleted: Boolean = false,
    val entryId: String = UUID.randomUUID().toString(),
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
    val positionMs: Long = 0L,
    val repeatMode: RepeatMode = RepeatMode.ALL,
    val shuffleEnabled: Boolean = false,
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF,
    val sleepTimerDeadlineMs: Long? = null,
    val queue: List<QueuedTrack> = emptyList(),
    val queueCursor: Int = -1,
    /** Where the playing track came from; drives "previous". */
    val currentSourceType: String = PlaybackSource.LIBRARY,
    val currentSourcePlaylistId: String? = null,
    /** Where automatic playback continues once the manual queue is exhausted. */
    val autoSourceType: String = PlaybackSource.LIBRARY,
    val autoSourcePlaylistId: String? = null,
)
