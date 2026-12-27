package com.musicbox.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A song of an imported playlist that is not in the library. It keeps the place of the song in the playlist. */
@Entity(
    tableName = "missing_tracks",
    foreignKeys = [
        ForeignKey(entity = MusicPlaylist::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("playlistId")],
)
data class MissingTrack(
    @PrimaryKey val id: String,
    override val playlistId: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    /** Shares its numbering with [PlaylistTrack.position]. */
    override val position: Int,
    /** The song that takes this place once it joins the playlist, chosen by the user. */
    val chosenId: String? = null,
    /** What [SongMatch] knows it by; null if it does not come from a synchronized playlist. */
    val sourceId: String? = null,
) : PlaylistEntry

/** @param songsBefore how many songs of the playlist go before it. */
data class PlaylistGap(@Embedded val track: MissingTrack, val songsBefore: Int)
