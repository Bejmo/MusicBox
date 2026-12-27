package com.musicbox.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.musicbox.app.spotify.SpotifyLinks

@Entity(tableName = "playlists")
data class MusicPlaylist(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0,
    val sourcePlaylistId: String? = null,
    val sourceUrl: String? = null,
    val lastSyncedAt: Long? = null,
) {
    /** The service it is synchronized with; null in the local ones. */
    val sourceName: String? get() = sourcePlaylistId?.let { if (SpotifyLinks.isSourceId(it)) "Spotify" else "YouTube" }
}
