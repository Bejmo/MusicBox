package com.musicbox.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Which song of MusicBox is one of another service, found or chosen by the user. It is kept without the playlist, and
 * the song may not be downloaded yet.
 */
@Entity(tableName = "song_matches")
data class SongMatch(
    /** The Spotify URI. */
    @PrimaryKey val sourceId: String,
    val trackId: String,
)
