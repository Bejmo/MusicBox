package com.musicbox.app.ui.player

import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.ui.navigation.CollectionRef
import com.musicbox.app.ui.navigation.Destination
import com.musicbox.app.ui.navigation.Place

/** Name of the list a song was played from. Artists and albums keep it where the playlists keep their ID. */
internal fun playbackSourceName(sourceType: String?, sourceId: String?, playlists: List<MusicPlaylist>): String = when (sourceType) {
    PlaybackSource.FAVORITES -> "Favoritos"
    PlaybackSource.PLAYLIST -> playlists.firstOrNull { it.id == sourceId }?.name ?: "Playlist"
    PlaybackSource.ARTIST, PlaybackSource.ALBUM -> sourceId.orEmpty().ifEmpty { "Biblioteca" }
    PlaybackSource.YOUTUBE -> "YouTube"
    else -> "Biblioteca"
}

/** Screen of the list a song was played from; null when it does not have one of its own. */
internal fun playbackSourcePlace(sourceType: String?, sourceId: String?, playlists: List<MusicPlaylist>): Place? = when (sourceType) {
    PlaybackSource.FAVORITES -> Place(Destination.FAVORITES)
    PlaybackSource.PLAYLIST -> playlists.firstOrNull { it.id == sourceId }?.let { Place(Destination.PLAYLIST, playlist = it) }
    PlaybackSource.ARTIST -> collectionPlace(CollectionKind.ARTIST, sourceId)
    PlaybackSource.ALBUM -> collectionPlace(CollectionKind.ALBUM, sourceId)
    else -> null
}

private fun collectionPlace(kind: CollectionKind, name: String?): Place? =
    name?.takeIf { it.isNotEmpty() }?.let { Place(Destination.COLLECTION, collection = CollectionRef(kind, it)) }
