package com.musicbox.app.data

import androidx.room.Entity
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
