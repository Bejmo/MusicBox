package com.musicbox.app.artwork

import java.io.File
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.atomic.AtomicInteger

class ArtworkStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val downloads = AtomicInteger()
    private val url = "https://example.com/cover.jpg"

    private fun store(isImage: Boolean = true, answer: () -> ByteArray? = { byteArrayOf(1, 2, 3) }) =
        ArtworkStore(File(folder.root, "artwork"), { downloads.incrementAndGet(); answer() }, { isImage })

    @Test
    fun `a cover is downloaded once and survives a restart`() = runBlocking {
        store().fetch(url)
        val restarted = store()
        assertTrue(restarted.contains(url))
        assertArrayEquals(byteArrayOf(1, 2, 3), restarted.fetch(url))
        assertEquals(1, downloads.get())
        assertEquals(1, File(folder.root, "artwork").list()?.size)
    }

    @Test
    fun `simultaneous requests share one download`() = runBlocking {
        val store = store { Thread.sleep(50); byteArrayOf(1) }
        List(8) { async(Dispatchers.IO) { store.fetch(url) } }.awaitAll()
        assertEquals(1, downloads.get())
    }

    @Test
    fun `an answer that is not an image is not stored`() = runBlocking {
        val store = store(isImage = false)
        assertNull(store.fetch(url))
        assertFalse(store.contains(url))
    }

    @Test
    fun `a failed download can be tried again`() = runBlocking {
        val store = store { if (downloads.get() == 1) throw IOException() else byteArrayOf(4) }
        assertTrue(runCatching { store.fetch(url) }.isFailure)
        assertArrayEquals(byteArrayOf(4), store.fetch(url))
    }
}
