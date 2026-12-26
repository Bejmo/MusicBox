package com.musicbox.app.data

object PlaybackSource {
    const val LIBRARY = "LIBRARY"
    const val FAVORITES = "FAVORITES"
    const val PLAYLIST = "PLAYLIST"

    // These two keep the name of the artist or album where the others keep the playlist ID.
    const val ARTIST = "ARTIST"
    const val ALBUM = "ALBUM"

    fun of(kind: CollectionKind): String = when (kind) {
        CollectionKind.ARTIST -> ARTIST
        CollectionKind.ALBUM -> ALBUM
    }
}
