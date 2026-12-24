package com.musicbox.app.car

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource

/** A place or a song in the tree the car shows. [id] is what the car sends back to open or play it. */
internal sealed interface CarNode {
    val id: String

    data object Root : CarNode {
        override val id = "root"
    }

    data object Playlists : CarNode {
        override val id = "playlists"
    }

    /** The songs of a source, or only its [part] when there are too many for one screen. */
    data class Songs(val sourceType: String, val playlistId: String? = null, val part: Int? = null) : CarNode {
        override val id = "songs/$sourceType/${part ?: ""}/${playlistId.orEmpty()}"
    }

    data class Song(val sourceType: String, val playlistId: String?, val trackId: String) : CarNode {
        override val id = "song/$sourceType/$trackId/${playlistId.orEmpty()}"
    }

    companion object {
        val LIBRARY = Songs(PlaybackSource.LIBRARY)
        val FAVORITES = Songs(PlaybackSource.FAVORITES)

        /** Null if [id] was not made by a node. */
        fun parse(id: String): CarNode? {
            if (id == Root.id) return Root
            if (id == Playlists.id) return Playlists
            val fields = id.split("/", limit = 4)
            if (fields.size != 4) return null
            val (kind, sourceType, detail, playlist) = fields
            val playlistId = playlist.ifEmpty { null }
            return when (kind) {
                "songs" -> Songs(sourceType, playlistId, detail.toIntOrNull())
                "song" -> Song(sourceType, playlistId, detail)
                else -> null
            }
        }
    }
}

/** A row on the car screen. [songCover] is the track whose cover it shows. */
internal data class CarEntry(
    val node: CarNode,
    val title: String,
    val subtitle: String = "",
    val album: String = "",
    val songCover: MusicTrack? = null,
)
