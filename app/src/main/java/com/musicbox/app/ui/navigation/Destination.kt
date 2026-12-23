package com.musicbox.app.ui.navigation

import com.musicbox.app.data.MusicPlaylist

enum class Destination { LIBRARY, FAVORITES, QUEUE, DOWNLOADS, PLAYER, PLAYLIST, SETTINGS }

/** Screens built on the track list; they embed the mini player themselves. */
internal val Destination.hasTrackList: Boolean
    get() = this == Destination.LIBRARY || this == Destination.FAVORITES || this == Destination.PLAYLIST

internal fun screenTitle(destination: Destination, playlist: MusicPlaylist?): String = when (destination) {
    Destination.LIBRARY -> "Biblioteca"
    Destination.FAVORITES -> "Favoritos"
    Destination.QUEUE -> "Cola"
    Destination.DOWNLOADS -> "Descargas"
    Destination.SETTINGS -> "Ajustes"
    Destination.PLAYER -> "Reproductor"
    Destination.PLAYLIST -> playlist?.name ?: "Playlist"
}
