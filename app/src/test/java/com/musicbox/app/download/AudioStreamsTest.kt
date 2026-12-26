package com.musicbox.app.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.rules.Timeout
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

class AudioStreamsTest {
    @get:Rule val folder = TemporaryFolder()
    @get:Rule val limit: Timeout = Timeout.seconds(20)
    private val scope = CoroutineScope(Dispatchers.IO)

    @After
    fun stop() = scope.cancel()

    private fun streams(maxBytes: Long = 1_000, fetch: suspend (String, (File?) -> Unit) -> File) =
        AudioStreams(folder.root, scope, maxBytes, fetch)

    private fun partial(id: String) = File(folder.root, "$id.m4a.part")

    private fun finish(id: String) = File(folder.root, "$id.m4a").also { partial(id).copyTo(it, overwrite = true) }

    private fun AudioStreams.Reader.text(): String {
        val buffer = ByteArray(4)
        return buildString {
            while (true) {
                val count = read(buffer, 0, buffer.size)
                if (count < 0) break
                append(String(buffer, 0, count))
            }
        }
    }

    @Test
    fun `reads what there is and waits for the rest`() {
        val rest = CompletableDeferred<Unit>()
        val streams = streams { id, report ->
            partial(id).writeText("first ")
            report(partial(id))
            rest.await()
            partial(id).appendText("second")
            report(partial(id))
            finish(id)
        }
        val reader = streams.open("song", 0)
        val buffer = ByteArray(100)
        assertEquals("first ", String(buffer, 0, reader.read(buffer, 0, 100)))

        val next = CompletableFuture.supplyAsync { reader.text() }
        assertThrows(TimeoutException::class.java) { next.get(200, TimeUnit.MILLISECONDS) }
        rest.complete(Unit)

        assertEquals("second", next.get())
        assertEquals("ond", streams.open("song", 9).text())
        assertEquals("", streams.open("song", 12).text())
    }

    @Test
    fun `goes on from the same place when the download starts over`() {
        val again = CompletableDeferred<Unit>()
        val streams = streams { id, report ->
            partial(id).writeText("abc")
            report(partial(id))
            again.await()
            partial(id).writeText("")
            report(null)
            partial(id).writeText("abcdef")
            report(partial(id))
            finish(id)
        }
        val reader = streams.open("song", 0)
        reader.read(ByteArray(3), 0, 3)
        again.complete(Unit)

        assertEquals("def", reader.text())
    }

    @Test
    fun `tells why it failed, and tries again when it is opened again`() {
        val attempts = AtomicInteger()
        val streams = streams { id, _ ->
            if (attempts.incrementAndGet() == 1) error("No disponible")
            partial(id).writeText("ok")
            finish(id)
        }
        val failed = assertThrows(StreamFailedException::class.java) { streams.open("song", 0).text() }

        assertEquals("song", failed.videoId)
        assertEquals("No disponible", failed.message)
        assertEquals("ok", streams.open("song", 0).text())
    }

    @Test
    fun `a song in the cache is not downloaded again`() {
        File(folder.root, "song.webm").writeText("cached")

        assertEquals("cached", streams { _, _ -> error("Not needed") }.open("song", 0).text())
    }

    @Test
    fun `stops the download of a song that was left for another`() {
        val stopped = CompletableFuture<Boolean>()
        val streams = streams { id, _ ->
            if (id == "left") {
                try {
                    awaitCancellation()
                } catch (error: CancellationException) {
                    stopped.complete(true)
                    throw error
                }
            }
            partial(id).writeText("other")
            finish(id)
        }
        val left = streams.open("left", 0)
        // Closed while it is the last one, it goes on: moving through a song also closes it.
        left.close()
        assertThrows(TimeoutException::class.java) { stopped.get(200, TimeUnit.MILLISECONDS) }

        assertEquals("other", streams.open("other", 0).text())
        assertTrue(stopped.get())
    }

    @Test
    fun `over the limit, deletes what was played longest ago and what was left halfway`() {
        val old = File(folder.root, "old.m4a").apply { writeText("x".repeat(60)); setLastModified(1_000_000) }
        val recent = File(folder.root, "recent.m4a").apply { writeText("x".repeat(60)); setLastModified(2_000_000) }
        val halfway = partial("halfway").apply { writeText("x") }
        val streams = streams(maxBytes = 100) { id, _ ->
            partial(id).writeText("new")
            finish(id)
        }

        assertEquals("new", streams.open("song", 0).text())
        assertFalse(old.exists())
        assertFalse(halfway.exists())
        assertTrue(recent.exists())
    }
}
