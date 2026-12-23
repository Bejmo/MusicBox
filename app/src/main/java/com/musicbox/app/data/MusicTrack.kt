package com.musicbox.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class MusicTrack(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val filePath: String,
    val artworkUri: String?,
    val mimeType: String = "audio/mp4",
    val addedAt: Long = System.currentTimeMillis(),
    val year: Int? = null,
    @ColumnInfo(defaultValue = "0") val isFavorite: Boolean = false,
    // true cuando ya se ha consultado el álbum en YouTube, aunque no lo tenga.
    @ColumnInfo(defaultValue = "0") val albumChecked: Boolean = false,
)
