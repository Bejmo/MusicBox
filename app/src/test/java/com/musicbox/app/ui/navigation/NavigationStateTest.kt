package com.musicbox.app.ui.navigation

import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MusicPlaylist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationStateTest {
    private val playlist = Place(Destination.PLAYLIST, playlist = MusicPlaylist("p", "Mía"))
    private val artist = Place(Destination.COLLECTION, collection = CollectionRef(CollectionKind.ARTIST, "Uno"))
    private val album = Place(Destination.COLLECTION, collection = CollectionRef(CollectionKind.ALBUM, "Dos"))

    @Test
    fun `back returns through what was opened`() {
        var state = NavigationState(Destination.LIBRARY, libraryTab = LibraryTab.PLAYLISTS).enter(playlist).enter(artist).enter(album)

        state = state.back()
        assertEquals(artist.collection, state.selectedCollection)
        state = state.back()
        assertEquals(Destination.PLAYLIST, state.destination)
        state = state.back()
        assertEquals(Destination.LIBRARY, state.destination)
        assertEquals(LibraryTab.PLAYLISTS, state.libraryTab)
    }

    @Test
    fun `without history, back goes to the start`() {
        assertEquals(Destination.HOME, NavigationState().switchTo(Destination.DOWNLOADS).back().destination)
    }

    @Test
    fun `opening the artist from the player returns to the player, over the same screen`() {
        val state = NavigationState().enter(playlist)
            .copy(destination = Destination.PLAYER, destinationBeforePlayer = Destination.PLAYLIST, playerQueueVisible = true)
            .enter(artist)

        assertEquals(Destination.COLLECTION, state.destination)
        assertEquals(false, state.playerQueueVisible)
        val back = state.back()
        assertEquals(Destination.PLAYER, back.destination)
        assertEquals(Destination.PLAYLIST, back.backgroundDestination)
        assertEquals(playlist.playlist, back.selectedPlaylist)
        assertEquals(Destination.PLAYLIST, state.back(playerAvailable = false).destination)
    }

    @Test
    fun `opening what is already open adds nothing to go back to`() {
        val state = NavigationState().enter(artist)

        assertEquals(state, state.enter(artist))
    }

    @Test
    fun `the bottom bar forgets the history`() {
        assertTrue(NavigationState().enter(playlist).switchTo(Destination.DOWNLOADS).origins.isEmpty())
    }

    @Test
    fun `the library opens as it was left, and pressed again goes to its tabs`() {
        val left = NavigationState(Destination.LIBRARY).enter(playlist).switchTo(Destination.DOWNLOADS).switchTo(Destination.HOME)

        val returned = left.switchTo(Destination.LIBRARY)
        assertEquals(Destination.PLAYLIST, returned.destination)
        assertEquals(playlist.playlist, returned.selectedPlaylist)
        assertEquals(Destination.LIBRARY, returned.back().destination)

        val tabs = returned.switchTo(Destination.LIBRARY)
        assertEquals(Destination.LIBRARY, tabs.destination)
        assertEquals(Destination.LIBRARY, tabs.switchTo(Destination.HOME).switchTo(Destination.LIBRARY).destination)
    }

    @Test
    fun `the library does not return to a playlist deleted meanwhile`() {
        val state = NavigationState(Destination.LIBRARY).enter(playlist).switchTo(Destination.HOME).without("p")

        assertEquals(Destination.LIBRARY, state.switchTo(Destination.LIBRARY).destination)
    }

    @Test
    fun `the backups go back to the settings and keep the button of the bar`() {
        val state = NavigationState().switchTo(Destination.DOWNLOADS).enter(Place(Destination.SETTINGS)).enter(Place(Destination.BACKUP))
        assertEquals(Destination.DOWNLOADS, state.barDestination)
        assertEquals(Destination.SETTINGS, state.back().destination)
        assertEquals(Destination.DOWNLOADS, state.back().back().destination)
    }

    @Test
    fun `the settings return to the tab they were opened from, which stays lit`() {
        val state = NavigationState().switchTo(Destination.DOWNLOADS).enter(Place(Destination.SETTINGS))

        assertEquals(Destination.DOWNLOADS, state.barDestination)
        assertEquals(Destination.DOWNLOADS, state.back().destination)
    }

    @Test
    fun `a deleted playlist is left and never returned to`() {
        assertEquals(Destination.HOME, NavigationState().enter(playlist).without("p").destination)
        val state = NavigationState().enter(playlist).enter(artist).without("p")
        assertEquals(Destination.COLLECTION, state.destination)
        assertEquals(Destination.HOME, state.back().destination)
    }
}
