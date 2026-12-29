package com.musicbox.app.ui.navigation

import com.musicbox.app.data.CollectionKind

/** COLLECTION is the songs of one artist, album or year, and BACKUP a part of the settings. */
enum class Destination { HOME, SEARCH, LIBRARY, FAVORITES, QUEUE, DOWNLOADS, PLAYER, PLAYLIST, COLLECTION, SETTINGS, BACKUP }

enum class LibraryTab(val label: String) {
    SONGS("Canciones"),
    PLAYLISTS("Playlists"),
    ARTISTS("Artistas"),
    ALBUMS("Álbumes"),
}

/** Which artist, album or year is open. */
data class CollectionRef(val kind: CollectionKind, val name: String)

/** Screens reached from the library, which keep its button lit. */
internal val Destination.isInLibrary: Boolean
    get() = this == Destination.LIBRARY || this == Destination.FAVORITES || this == Destination.PLAYLIST || this == Destination.COLLECTION

/** The settings and what is opened from them. */
internal val Destination.isInSettings: Boolean
    get() = this == Destination.SETTINGS || this == Destination.BACKUP

/** Screens with the back button at the top left. */
internal val Destination.hasBackButton: Boolean
    get() = isInSettings || isInLibrary && this != Destination.LIBRARY

/** Title of the screens that do not draw their own bar; null for the others. */
internal fun screenTitle(destination: Destination): String? = when (destination) {
    Destination.QUEUE -> "Cola"
    Destination.DOWNLOADS -> "Descargas"
    Destination.SETTINGS -> "Ajustes"
    Destination.BACKUP -> "Copia de seguridad"
    else -> null
}
