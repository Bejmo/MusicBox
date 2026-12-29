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
    /** File of the cover chosen by the user. */
    val artworkUri: String? = null,
) {
    /** Covers are drawn from tracks. Null if it takes the one of its songs. */
    val customCover: MusicTrack?
        get() = artworkUri?.let { MusicTrack(id, name, artist = "", album = "", durationMs = 0L, filePath = "", artworkUri = it, addedAt = createdAt) }

    /** The service it is synchronized with; null in the local ones. */
    val sourceName: String? get() = sourcePlaylistId?.let { if (SpotifyLinks.isSourceId(it)) "Spotify" else "YouTube" }
}
