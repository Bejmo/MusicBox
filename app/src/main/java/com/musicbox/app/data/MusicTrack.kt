package com.musicbox.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.musicbox.app.youtube.YouTubeIds
import java.io.File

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
    // Sin uso: se conserva porque la columna ya existe en la base de datos (versión 10).
    @ColumnInfo(defaultValue = "0") val albumChecked: Boolean = false,
) {
    /** It is not in the library: it is played from YouTube, without a file of its own. */
    val isStreamed: Boolean get() = filePath.isEmpty()

    /** Its audio is not on the device: also a song of the library that a restored backup has still to download. */
    val playsFromYouTube: Boolean get() = isStreamed || YouTubeIds.isVideoId(id) && !File(filePath).exists()
}
