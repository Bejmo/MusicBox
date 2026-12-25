package com.musicbox.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** Lyrics tend to show late, so they start ahead by this much. */
const val DEFAULT_LYRICS_OFFSET_MS = 500L

/** Result of the last lyrics search of a track. A row without lyrics means that none with times were found. */
@Entity(
    tableName = "track_lyrics",
    foreignKeys = [
        ForeignKey(entity = MusicTrack::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class TrackLyrics(
    @PrimaryKey val trackId: String,
    /** LRC text, with the time of each line. */
    val synced: String?,
    /** Text without times, from when it was accepted. No longer shown nor searched for. */
    val plain: String?,
    val instrumental: Boolean,
    /** Added to the playback position: positive shows the lyrics earlier. */
    val offsetMs: Long = DEFAULT_LYRICS_OFFSET_MS,
    val checkedAt: Long = System.currentTimeMillis(),
) {
    val found: Boolean get() = synced != null || instrumental
}
