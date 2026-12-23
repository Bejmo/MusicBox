package com.musicbox.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreRemovedTest {
    private fun restore(current: String, before: String, removed: String) =
        restoreRemoved(current.toList(), before.toList(), removed.toSet()) { it }.joinToString("")

    @Test
    fun `removed items go back to their places`() {
        assertEquals("abcde", restore(current = "bd", before = "abcde", removed = "ace"))
        assertEquals("abc", restore(current = "", before = "abc", removed = "abc"))
    }

    @Test
    fun `items added or reordered meanwhile are kept`() {
        assertEquals("abxy", restore(current = "xy", before = "ab", removed = "ab"))
        assertEquals("cabx", restore(current = "cax", before = "abc", removed = "b"))
    }

    @Test
    fun `items still there or not removed are not duplicated`() {
        assertEquals("abc", restore(current = "abc", before = "abc", removed = "b"))
        assertEquals("ac", restore(current = "c", before = "abc", removed = "a"))
    }
}
