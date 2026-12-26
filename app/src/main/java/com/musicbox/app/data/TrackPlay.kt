package com.musicbox.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** Last time a song was listened to. Apart from the song, so that playing does not change the library. */
@Entity(
    tableName = "track_plays",
    foreignKeys = [
        ForeignKey(entity = MusicTrack::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class TrackPlay(@PrimaryKey val trackId: String, val playedAt: Long)
