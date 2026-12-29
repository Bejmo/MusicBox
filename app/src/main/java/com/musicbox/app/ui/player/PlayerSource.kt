package com.musicbox.app.ui.player

import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.ui.navigation.CollectionRef
import com.musicbox.app.ui.navigation.Destination
import com.musicbox.app.ui.navigation.Place

/** Name of the list a song was played from. Artists, albums and years keep it where the playlists keep their ID. */
internal fun playbackSourceName(sourceType: String?, sourceId: String?, playlists: List<MusicPlaylist>): String = when (sourceType) {
    PlaybackSource.FAVORITES -> "Favoritos"
    PlaybackSource.PLAYLIST -> playlists.firstOrNull { it.id == sourceId }?.name ?: "Playlist"
    PlaybackSource.ARTIST, PlaybackSource.ALBUM, PlaybackSource.YEAR -> sourceId.orEmpty().ifEmpty { "Biblioteca" }
    PlaybackSource.YOUTUBE -> "YouTube"
    else -> "Biblioteca"
}

/** Where the songs that follow the queue come from. */
internal fun upcomingSourceLabel(sourceType: String, sourceId: String?, playlists: List<MusicPlaylist>): String {
    val name = playbackSourceName(sourceType, sourceId, playlists)
    return when (sourceType) {
        PlaybackSource.PLAYLIST -> "De la playlist «$name»"
        PlaybackSource.ALBUM -> "Del álbum «$name»"
        PlaybackSource.FAVORITES, PlaybackSource.ARTIST, PlaybackSource.YEAR, PlaybackSource.YOUTUBE -> "De $name"
        else -> "De la biblioteca"
    }
}

/** Screen of the list a song was played from; null when it does not have one of its own. */
internal fun playbackSourcePlace(sourceType: String?, sourceId: String?, playlists: List<MusicPlaylist>): Place? = when (sourceType) {
    PlaybackSource.FAVORITES -> Place(Destination.FAVORITES)
    PlaybackSource.PLAYLIST -> playlists.firstOrNull { it.id == sourceId }?.let { Place(Destination.PLAYLIST, playlist = it) }
    PlaybackSource.ARTIST -> collectionPlace(CollectionKind.ARTIST, sourceId)
    PlaybackSource.ALBUM -> collectionPlace(CollectionKind.ALBUM, sourceId)
    PlaybackSource.YEAR -> collectionPlace(CollectionKind.YEAR, sourceId)
    else -> null
}

private fun collectionPlace(kind: CollectionKind, name: String?): Place? =
    name?.takeIf { it.isNotEmpty() }?.let { Place(Destination.COLLECTION, collection = CollectionRef(kind, it)) }
