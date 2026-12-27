package com.musicbox.app.ui.navigation

import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.ui.AppDialog

/** A screen with what it shows, to go back to it. */
data class Place(
    val destination: Destination,
    val playlist: MusicPlaylist? = null,
    val collection: CollectionRef? = null,
    /** Whether the player was open over it. */
    val underPlayer: Boolean = false,
)

/**
 * A screen as it is drawn.
 *
 * @param depth how many screens are under it.
 */
data class ShownScreen(val place: Place, val depth: Int) {
    /** The same for the same content, however it was reached. */
    val key: String
        get() = when (place.destination) {
            Destination.PLAYLIST -> "${place.destination.name}:${place.playlist?.id.orEmpty()}"
            Destination.COLLECTION -> "${place.destination.name}:${place.collection}"
            else -> place.destination.name
        }
}

data class NavigationState(
    val destination: Destination = Destination.HOME,
    val destinationBeforePlayer: Destination = Destination.HOME,
    val libraryTab: LibraryTab = LibraryTab.SONGS,
    /** Where the open screen was reached from, the latest at the end. */
    val origins: List<Place> = emptyList(),
    /** What was open in the library when it was left through the bottom bar, after where it was reached from. */
    val leftInLibrary: List<Place> = emptyList(),
    val playerQueueVisible: Boolean = false,
    /** Whole lyrics over the full player. */
    val playerLyricsVisible: Boolean = false,
    val selectedPlaylist: MusicPlaylist? = null,
    val selectedCollection: CollectionRef? = null,
    val dialog: AppDialog? = null,
) {
    /** Screen drawn under the player sheet. */
    val backgroundDestination: Destination
        get() = if (destination == Destination.PLAYER) destinationBeforePlayer else destination

    /** Screen whose button is lit in the bottom bar: the settings keep the one they were opened from. */
    val barDestination: Destination
        get() = if (backgroundDestination.isInSettings) origins.lastOrNull { !it.destination.isInSettings }?.destination ?: Destination.HOME else backgroundDestination

    /** Screen drawn under the player sheet, with what it shows. */
    val shownScreen: ShownScreen
        get() = ShownScreen(currentPlace, origins.size)

    private val currentPlace: Place
        get() = when (backgroundDestination) {
            Destination.PLAYLIST -> Place(Destination.PLAYLIST, playlist = selectedPlaylist)
            Destination.COLLECTION -> Place(Destination.COLLECTION, collection = selectedCollection)
            else -> Place(backgroundDestination)
        }

    /**
     * Goes to one of the screens of the bottom bar, which have nothing to go back to.
     * The library opens as it was left, and pressed again inside it goes to its tabs.
     */
    fun switchTo(destination: Destination): NavigationState {
        val left = when {
            backgroundDestination.isInLibrary -> origins + currentPlace
            // The settings, opened from the library.
            barDestination.isInLibrary -> emptyList()
            else -> leftInLibrary
        }
        if (destination != Destination.LIBRARY) {
            return copy(destination = destination, origins = emptyList(), leftInLibrary = left)
        }
        val place = left.lastOrNull()?.takeIf { it.destination.isInLibrary && !barDestination.isInLibrary }
            ?: return copy(destination = destination, origins = emptyList(), leftInLibrary = emptyList())
        return show(place).copy(origins = left.dropLast(1), leftInLibrary = emptyList())
    }

    /** Opens a screen inside another one. From the player, it closes the player until going back. */
    fun enter(place: Place): NavigationState {
        val from = currentPlace.copy(underPlayer = destination == Destination.PLAYER)
        return show(place).copy(origins = if (from == place) origins else origins + from)
    }

    /** @param playerAvailable whether there is a song for the player to show, if it was open. */
    fun back(playerAvailable: Boolean = true): NavigationState {
        val origin = origins.lastOrNull() ?: Place(Destination.HOME)
        val shown = show(origin).copy(origins = origins.dropLast(1))
        if (!origin.underPlayer || !playerAvailable) return shown
        return shown.copy(destination = Destination.PLAYER, destinationBeforePlayer = origin.destination)
    }

    /** Leaves the screen of a deleted playlist, and does not go back to it later. */
    fun without(playlistId: String): NavigationState {
        val cleaned = copy(
            origins = origins.filterNot { it.playlist?.id == playlistId },
            leftInLibrary = leftInLibrary.filterNot { it.playlist?.id == playlistId },
        )
        return if (selectedPlaylist?.id == playlistId && backgroundDestination == Destination.PLAYLIST) cleaned.back() else cleaned
    }

    /** With what [screen] shows in place of what is open, to draw it while it is not the current one. */
    fun showing(screen: ShownScreen) = copy(
        selectedPlaylist = screen.place.playlist ?: selectedPlaylist,
        selectedCollection = screen.place.collection ?: selectedCollection,
    )

    /** What is not needed is kept: the screen that leaves still draws it while it fades out. */
    private fun show(place: Place) = copy(
        destination = place.destination,
        selectedPlaylist = place.playlist ?: selectedPlaylist,
        selectedCollection = place.collection ?: selectedCollection,
        playerQueueVisible = false,
        playerLyricsVisible = false,
    )
}
