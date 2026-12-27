package com.musicbox.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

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
    override val playlistId: String,
    val trackId: String,
    override val position: Int,
    // How the track came in the last YouTube listing; null in local playlists.
    val listingTitle: String? = null,
    val listingArtist: String? = null,
    val listingDurationMs: Long? = null,
) : PlaylistEntry
