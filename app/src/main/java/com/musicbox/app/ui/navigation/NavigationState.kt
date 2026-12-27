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

data class NavigationState(
    val destination: Destination = Destination.HOME,
    val destinationBeforePlayer: Destination = Destination.HOME,
    val libraryTab: LibraryTab = LibraryTab.SONGS,
    /** Where the open screen was reached from, the latest at the end. */
    val origins: List<Place> = emptyList(),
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
        get() = if (backgroundDestination == Destination.SETTINGS) origins.lastOrNull()?.destination ?: Destination.HOME else backgroundDestination

    /** Goes to one of the screens of the bottom bar, which have nothing to go back to. */
    fun switchTo(destination: Destination) = copy(destination = destination, origins = emptyList())

    /** Opens a screen inside another one. From the player, it closes the player until going back. */
    fun enter(place: Place): NavigationState {
        val current = when (backgroundDestination) {
            Destination.PLAYLIST -> Place(Destination.PLAYLIST, playlist = selectedPlaylist)
            Destination.COLLECTION -> Place(Destination.COLLECTION, collection = selectedCollection)
            else -> Place(backgroundDestination)
        }
        val from = current.copy(underPlayer = destination == Destination.PLAYER)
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
        val cleaned = copy(origins = origins.filterNot { it.playlist?.id == playlistId })
        return if (selectedPlaylist?.id == playlistId && backgroundDestination == Destination.PLAYLIST) cleaned.back() else cleaned
    }

    /** What is not needed is kept: the screen that leaves still draws it while it fades out. */
    private fun show(place: Place) = copy(
        destination = place.destination,
        selectedPlaylist = place.playlist ?: selectedPlaylist,
        selectedCollection = place.collection ?: selectedCollection,
        playerQueueVisible = false,
        playerLyricsVisible = false,
    )
}
