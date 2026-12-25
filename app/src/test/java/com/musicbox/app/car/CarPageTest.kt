package com.musicbox.app.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPageTest {
    @Test
    fun `a list that fits is not split`() {
        assertEquals(CarPage((1..10).toList(), 0, hasPrevious = false, hasNext = false), CarPage.of((1..10).toList(), 3, 10))
        assertTrue(CarPage.of(emptyList<Int>(), 0, 10).items.isEmpty())
    }

    @Test
    fun `the pages have every row once and leave room to change page`() {
        val all = (1..25).toList()
        val pages = (0..3).map { CarPage.of(all, it, 10) }
        assertEquals(all, pages.flatMap { it.items })
        assertTrue(pages.all { it.items.size <= 8 })
        assertEquals(listOf(false, true, true, true), pages.map { it.hasPrevious })
        assertEquals(listOf(true, true, true, false), pages.map { it.hasNext })
    }

    @Test
    fun `a page that no longer exists gives the last one`() {
        val page = CarPage.of((1..11).toList(), 9, 10)
        assertEquals(1, page.index)
        assertEquals(listOf(9, 10, 11), page.items)
        assertFalse(page.hasNext)
    }
}
