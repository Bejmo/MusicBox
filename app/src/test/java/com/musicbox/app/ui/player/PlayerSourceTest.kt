package com.musicbox.app.ui.player

import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.ui.navigation.CollectionRef
import com.musicbox.app.ui.navigation.Destination
import com.musicbox.app.ui.navigation.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerSourceTest {
    private val playlist = MusicPlaylist("p", "Mía")

    private fun place(type: String?, id: String? = null) = playbackSourcePlace(type, id, listOf(playlist))

    @Test
    fun `each list opens its screen`() {
        assertEquals(Place(Destination.FAVORITES), place(PlaybackSource.FAVORITES))
        assertEquals(Place(Destination.PLAYLIST, playlist = playlist), place(PlaybackSource.PLAYLIST, "p"))
        assertEquals(Place(Destination.COLLECTION, collection = CollectionRef(CollectionKind.ALBUM, "Disco")), place(PlaybackSource.ALBUM, "Disco"))
        assertEquals(Place(Destination.COLLECTION, collection = CollectionRef(CollectionKind.YEAR, "2001")), place(PlaybackSource.YEAR, "2001"))
    }

    @Test
    fun `without a screen there is nothing to open`() {
        assertNull(place(PlaybackSource.PLAYLIST, "deleted"))
        assertNull(place(PlaybackSource.ARTIST))
        assertNull(place(PlaybackSource.YOUTUBE, "list"))
        assertNull(place(PlaybackSource.LIBRARY))
    }
}
