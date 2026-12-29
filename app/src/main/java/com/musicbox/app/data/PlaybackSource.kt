package com.musicbox.app.data

object PlaybackSource {
    const val LIBRARY = "LIBRARY"
    const val FAVORITES = "FAVORITES"
    const val PLAYLIST = "PLAYLIST"

    // These keep the name of the artist or album, or the year, where the others keep the playlist ID.
    const val ARTIST = "ARTIST"
    const val ALBUM = "ALBUM"
    const val YEAR = "YEAR"

    /** Songs that are not in the library, alone or in the YouTube playlist whose ID is kept. */
    const val YOUTUBE = "YOUTUBE"

    fun of(kind: CollectionKind): String = when (kind) {
        CollectionKind.ARTIST -> ARTIST
        CollectionKind.ALBUM -> ALBUM
        CollectionKind.YEAR -> YEAR
    }
}
