package com.musicbox.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playback_session")
data class PlaybackSessionEntity(
    @PrimaryKey val id: Int = 1,
    val currentTrackId: String? = null,
    @ColumnInfo(defaultValue = "'LIBRARY'") val currentSourceType: String = PlaybackSource.LIBRARY,
    val currentSourcePlaylistId: String? = null,
    @ColumnInfo(defaultValue = "'LIBRARY'") val autoSourceType: String = PlaybackSource.LIBRARY,
    val autoSourcePlaylistId: String? = null,
    val autoAnchorTrackId: String? = null,
    @ColumnInfo(defaultValue = "-1") val manualQueueCursor: Int = -1,
    val positionMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val repeatMode: Int = 0,
    @ColumnInfo(defaultValue = "0") val shuffleEnabled: Boolean = false,
    val shuffleCycleSourceType: String? = null,
    val shuffleCyclePlaylistId: String? = null,
    val shufflePlayedTrackIds: String? = null,
    @ColumnInfo(defaultValue = "'OFF'") val sleepTimerMode: String = "OFF",
    val sleepTimerDeadlineMs: Long? = null,
)
