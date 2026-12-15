package com.musicbox.app.data

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class MusicPlaylist(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0,
    val sourcePlaylistId: String? = null,
    val sourceUrl: String? = null,
    val lastSyncedAt: Long? = null,
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(entity = MusicPlaylist::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = MusicTrack::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("trackId")],
)
data class PlaylistTrack(
    val playlistId: String,
    val trackId: String,
    val position: Int,
)

@Entity(
    tableName = "playback_queue",
    primaryKeys = ["position"],
    foreignKeys = [
        ForeignKey(entity = MusicTrack::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["trackId"], unique = true)],
)
data class PlaybackQueueEntry(
    val position: Int,
    val trackId: String,
    val sourcePlaylistId: String?,
    @ColumnInfo(defaultValue = "'LIBRARY'") val sourceType: String = PlaybackSource.LIBRARY,
    @ColumnInfo(defaultValue = "0") val isCompleted: Boolean = false,
)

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
