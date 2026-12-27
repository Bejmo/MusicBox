package com.musicbox.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistEntryTest {
    private fun song(id: String, position: Int) = PlaylistTrack("p", id, position)

    private fun missing(id: String, position: Int, chosenId: String? = null) = MissingTrack(id, "p", id, "", 0L, position, chosenId)

    @Test
    fun `songs move past the missing ones`() {
        val entries = listOf(song("1", 0), missing("a", 4), song("2", 7))
        val moved = moveEntry(entries, "2", -1)!!
        assertEquals(listOf("1", "2", "a"), moved.map { it.entryId })
        assertEquals(listOf(0, 1, 2), moved.map { it.position })
        assertEquals(listOf("a", "1", "2"), moveEntry(entries, "a", -1)!!.map { it.entryId })
        assertNull(moveEntry(entries, "2", 1))
        assertNull(moveEntry(entries, "x", 1))
    }

    @Test
    fun `an added song takes the place it was chosen for or goes last`() {
        val entries = listOf(song("1", 0), missing("a", 1, chosenId = "2"), missing("b", 2))
        assertEquals(listOf(song("3", 3), song("2", 1)), linksToAdd("p", entries, listOf("3", "1", "2", "2")))
        assertEquals(listOf(song("1", 0)), linksToAdd("p", emptyList(), listOf("1")))
    }

    @Test
    fun `a removed missing song goes back to its place`() {
        val before = listOf(song("1", 0), missing("a", 1), song("2", 2))
        val current = listOf(song("1", 0), song("2", 2))
        assertEquals(before, restoreRemoved(current, before, setOf("a"), PlaylistEntry::entryId).numbered())
    }
}
