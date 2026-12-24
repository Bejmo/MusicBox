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

    /** The songs of a source. */
    data class Songs(val sourceType: String, val playlistId: String? = null) : CarNode {
        override val id = "songs/$sourceType/${playlistId.orEmpty()}"
    }

    /** A song and the list it is in, which is what plays after it. */
    data class Song(val sourceType: String, val playlistId: String?, val trackId: String) : CarNode {
        override val id = "song/$sourceType/$trackId/${playlistId.orEmpty()}"
    }

    companion object {
        val LIBRARY = Songs(PlaybackSource.LIBRARY)
        val FAVORITES = Songs(PlaybackSource.FAVORITES)

        /** Null if [id] was not made by a node. */
        fun parse(id: String): CarNode? = when (id.substringBefore('/')) {
            Root.id -> Root
            Playlists.id -> Playlists
            "songs" -> id.split("/", limit = 3).takeIf { it.size == 3 }
                ?.let { (_, sourceType, playlistId) -> Songs(sourceType, playlistId.ifEmpty { null }) }
            "song" -> id.split("/", limit = 4).takeIf { it.size == 4 }
                ?.let { (_, sourceType, trackId, playlistId) -> Song(sourceType, playlistId.ifEmpty { null }, trackId) }
            else -> null
        }
    }
}

/** A row on the car screen. [songCover] is the track whose cover it shows. */
internal data class CarEntry(
    val node: CarNode,
    val title: String,
    val subtitle: String = "",
    val songCover: MusicTrack? = null,
)
