package com.musicbox.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "playback_queue",
    primaryKeys = ["position"],
    foreignKeys = [
        ForeignKey(entity = MusicTrack::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["trackId"])],
)
data class PlaybackQueueEntry(
    val position: Int,
    val trackId: String,
    val sourcePlaylistId: String?,
    @ColumnInfo(defaultValue = "'LIBRARY'") val sourceType: String = PlaybackSource.LIBRARY,
    @ColumnInfo(defaultValue = "0") val isCompleted: Boolean = false,
)
