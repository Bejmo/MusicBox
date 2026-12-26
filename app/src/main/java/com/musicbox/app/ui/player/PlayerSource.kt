package com.musicbox.app.ui.player

import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.PlaybackSource

/** Name of the list a song was played from. Artists and albums keep it where the playlists keep their ID. */
internal fun playbackSourceName(sourceType: String?, sourceId: String?, playlists: List<MusicPlaylist>): String = when (sourceType) {
    PlaybackSource.FAVORITES -> "Favoritos"
    PlaybackSource.PLAYLIST -> playlists.firstOrNull { it.id == sourceId }?.name ?: "Playlist"
    PlaybackSource.ARTIST, PlaybackSource.ALBUM -> sourceId.orEmpty().ifEmpty { "Biblioteca" }
    PlaybackSource.YOUTUBE -> "YouTube"
    else -> "Biblioteca"
}
