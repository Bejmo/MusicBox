package com.musicbox.app.download

import com.musicbox.app.data.PlaylistTrack
import com.musicbox.app.youtube.UNKNOWN_ARTIST
import com.musicbox.app.youtube.YouTubePlaylistItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistDiffTest {
    private fun item(id: String, title: String = "Title $id", artist: String = "Artist", durationMs: Long = 1_000L) =
        YouTubePlaylistItem(id, title, artist, durationMs)

    private fun stored(vararg items: YouTubePlaylistItem) = items.mapIndexed { index, item ->
        PlaylistTrack("playlist", item.videoId, index, item.title, item.artist, item.durationMs)
    }

    private val a = item("a")
    private val b = item("b")
    private val c = item("c")

    @Test
    fun `same listing has no changes`() {
        val diff = PlaylistDiff.between(stored(a, b, c), listOf(a, b, c))

        assertFalse(diff.hasChanges)
    }

    @Test
    fun `new tracks are added without moving the rest`() {
        val diff = PlaylistDiff.between(stored(a, c), listOf(b, a, c))

        assertEquals(listOf("b"), diff.added)
        assertTrue(diff.removed.isEmpty() && diff.moved.isEmpty() && diff.changed.isEmpty())
    }

    @Test
    fun `missing tracks are removed without moving the rest`() {
        val diff = PlaylistDiff.between(stored(a, b, c), listOf(a, c))

        assertEquals(listOf("b"), diff.removed)
        assertTrue(diff.added.isEmpty() && diff.moved.isEmpty() && diff.changed.isEmpty())
    }

    @Test
    fun `reordered tracks are moved`() {
        val diff = PlaylistDiff.between(stored(a, b, c), listOf(b, a, c))

        assertEquals(listOf("b", "a"), diff.moved)
        assertTrue(diff.added.isEmpty() && diff.removed.isEmpty() && diff.changed.isEmpty())
    }

    @Test
    fun `different title, artist or duration is a change`() {
        val diff = PlaylistDiff.between(
            stored(a, b, c),
            listOf(a.copy(title = "Renamed"), b.copy(artist = "Other"), c.copy(durationMs = 2_000L)),
        )

        assertEquals(listOf("a", "b", "c"), diff.changed)
    }

    @Test
    fun `values YouTube leaves out are not a change`() {
        val diff = PlaylistDiff.between(stored(a, b), listOf(a.copy(durationMs = 0L), b.copy(artist = UNKNOWN_ARTIST)))

        assertFalse(diff.hasChanges)
    }

    @Test
    fun `first refresh without a recorded listing changes nothing`() {
        val links = listOf(PlaylistTrack("playlist", "a", 0), PlaylistTrack("playlist", "b", 1))

        val diff = PlaylistDiff.between(links, listOf(a, b))

        assertFalse(diff.hasChanges)
    }
}
