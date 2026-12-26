package com.musicbox.app.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadQueueTest {
    private fun item(id: String) = DownloadQueueItem(id, id, "")

    private fun failedItem(id: String, unavailable: Boolean = false) =
        item(id).copy(status = "Error", error = "fallo", unavailable = unavailable)

    private fun playlist(id: String, vararg tracks: DownloadQueueItem, status: RequestStatus = RequestStatus.WAITING) =
        DownloadRequest(id, "url-$id", isPlaylist = true, status = status, tracks = tracks.toList(), listed = true)

    private fun video(id: String) = DownloadRequest(id, "url-$id", isPlaylist = false, tracks = listOf(item(id)))

    private fun DownloadQueue.ids() = requests.map { it.id }

    @Test
    fun `the same playlist is not queued twice`() {
        val queue = DownloadQueue(listOf(playlist("a", status = RequestStatus.RUNNING), playlist("b")))

        assertNull(queue.add(playlist("a")))
        assertNull(queue.add(playlist("b")))
        assertEquals(listOf("a", "b", "c"), queue.add(playlist("c"))?.ids())
    }

    @Test
    fun `a waiting playlist can still be asked for all its metadata`() {
        val queue = DownloadQueue(listOf(playlist("a"))).add(playlist("a").copy(allMetadata = true))

        assertEquals(true, queue?.get("a")?.allMetadata)
        assertEquals(1, queue?.requests?.size)
    }

    @Test
    fun `adding a failed playlist starts it over at the end`() {
        val queue = DownloadQueue(listOf(playlist("a", failedItem("1"), status = RequestStatus.FAILED), playlist("b")))
            .add(playlist("a"))

        assertEquals(listOf("b", "a"), queue?.ids())
        assertEquals(0, queue?.failed?.size)
    }

    @Test
    fun `a song in several playlists counts once`() {
        val queue = DownloadQueue(listOf(playlist("a", item("1"), item("2")), playlist("b", item("2"), item("3"))))

        assertEquals(3, queue.pendingCount)
    }

    @Test
    fun `a downloaded song leaves every active request`() {
        val queue = DownloadQueue(
            listOf(
                playlist("a", item("1"), item("2"), status = RequestStatus.RUNNING),
                playlist("b", item("1"), item("3")),
                video("1"),
                playlist("c", failedItem("1"), status = RequestStatus.FAILED),
            ),
        ).trackDownloaded("1")

        assertEquals(listOf("a", "b", "c"), queue.ids())
        assertEquals(listOf("2"), queue["a"]?.tracks?.map { it.id })
        assertEquals(2, queue["a"]?.totalCount)
        assertEquals(1, queue["b"]?.totalCount)
        assertEquals(1, queue["c"]?.failedTracks?.size)
    }

    @Test
    fun `only waiting requests are reordered`() {
        val queue = DownloadQueue(
            listOf(playlist("a", status = RequestStatus.RUNNING), playlist("b"), playlist("c"), playlist("d")),
        )

        assertEquals(listOf("a", "d", "b", "c"), queue.move("d", -2).ids())
        assertEquals(listOf("a", "c", "d", "b"), queue.move("b", 9).ids())
        assertEquals(queue, queue.move("a", 1))
    }

    @Test
    fun `a finished playlist stays only if something failed`() {
        val clean = DownloadQueue(listOf(playlist("a", status = RequestStatus.RUNNING)))
        val broken = DownloadQueue(listOf(playlist("a", failedItem("1"), status = RequestStatus.RUNNING)))

        assertEquals(emptyList<String>(), clean.finish("a").ids())
        assertEquals(RequestStatus.FAILED, broken.finish("a")["a"]?.status)
    }

    @Test
    fun `finishing does not touch a request that was queued again`() {
        val queue = DownloadQueue(listOf(playlist("a", item("1"))))

        assertEquals(queue, queue.finish("a"))
    }

    @Test
    fun `cancelling keeps only what had failed`() {
        val queue = DownloadQueue(
            listOf(playlist("a", failedItem("1"), item("2"), status = RequestStatus.RUNNING), playlist("b", item("3"))),
        ).cancelAll()

        assertEquals(listOf("a"), queue.ids())
        assertEquals(listOf("1"), queue["a"]?.tracks?.map { it.id })
    }

    @Test
    fun `a paused request is the next one`() {
        val running = playlist("b", item("1").copy(status = "Descargando…", progress = 0.5f), status = RequestStatus.RUNNING)
        val queue = DownloadQueue(listOf(playlist("a"), running)).pause()

        assertEquals(listOf("b", "a"), queue.waiting.map { it.id })
        assertNull(queue["b"]?.tracks?.single()?.progress)
    }

    @Test
    fun `a postponed request waits aside until it is continued`() {
        val running = playlist("a", item("1").copy(status = "Descargando…", progress = 0.5f), status = RequestStatus.RUNNING)
        val postponed = DownloadQueue(listOf(running, playlist("b", item("2")), playlist("c", item("3")))).postpone("a")

        assertNull(postponed.running)
        assertEquals(listOf("b", "c"), postponed.waiting.map { it.id })
        assertNull(postponed["a"]?.tracks?.single()?.progress)
        assertEquals(2, postponed.pendingCount)
        assertEquals(0, postponed.retryableCount)
        assertEquals(listOf("a"), postponed.move("c", -1).postponed.map { it.id })
        assertEquals(listOf("a"), postponed.cancelAll().ids())
        assertEquals(listOf("b", "c", "a"), postponed.goOn("a").waiting.map { it.id })
    }

    @Test
    fun `a song downloaded by another request leaves the postponed ones`() {
        val queue = DownloadQueue(listOf(playlist("a", item("1"), item("2")), video("1"))).postpone("a").postpone("1")

        assertEquals(listOf("a"), queue.trackDownloaded("1").ids())
        assertEquals(listOf("2"), queue.trackDownloaded("1")["a"]?.tracks?.map { it.id })
    }

    @Test
    fun `adding a postponed playlist queues it again`() {
        val queue = DownloadQueue(listOf(playlist("a"), playlist("b"))).postpone("a").add(playlist("a"))

        assertEquals(listOf("b", "a"), queue?.waiting?.map { it.id })
    }

    @Test
    fun `the pause of the user lasts while something is left in the queue`() {
        val paused = DownloadQueue(listOf(playlist("a"), playlist("b")), pausedByUser = true).postpone("b")

        assertEquals(true, paused.add(playlist("c"))?.pausedByUser)
        assertEquals(true, paused.goOn("b").pausedByUser)
        assertEquals(false, paused.remove("a").add(playlist("c"))?.pausedByUser)
        assertEquals(false, paused.remove("a").goOn("b").pausedByUser)
    }

    @Test
    fun `a postponed request is still postponed after a restart`() {
        val queue = DownloadQueue(listOf(newDownloadRequest("https://youtu.be/12345678901"))).postpone("12345678901")

        assertEquals(queue, DownloadQueueJson.decode(DownloadQueueJson.encode(queue)))
    }

    @Test
    fun `retrying skips the videos YouTube does not offer and keeps them in sight`() {
        val failed = playlist("a", failedItem("1"), failedItem("2", unavailable = true), status = RequestStatus.FAILED)
        val onlyUnavailable = playlist("b", failedItem("3", unavailable = true), status = RequestStatus.FAILED)
        val before = DownloadQueue(listOf(failed, onlyUnavailable))
        val queue = before.retryFailed()

        assertEquals(1, before.retryableCount)
        assertEquals(setOf("2"), queue["a"]?.skippedIds)
        assertEquals(listOf("1"), queue["a"]?.pendingTracks?.map { it.id })
        assertEquals(RequestStatus.FAILED, queue["b"]?.status)

        val listed = queue.setTracks("a", "A", null, listOf(item("1")))
        assertEquals(listOf("2", "1"), listed["a"]?.tracks?.map { it.id })
    }

    @Test
    fun `a request that failed as a whole can be retried`() {
        val queue = DownloadQueue(listOf(playlist("a", status = RequestStatus.FAILED).copy(error = "sin red")))

        assertEquals(1, queue.retryableCount)
        assertNull(queue.retryFailed().waiting.single().error)
    }

    @Test
    fun `the queue is restored with the running request waiting`() {
        val list = "PLabcdefghij1234567890"
        val queue = DownloadQueue(
            listOf(
                newDownloadRequest("https://www.youtube.com/playlist?list=$list")
                    .copy(title = "Verano", coverId = "abcdefghijk", status = RequestStatus.RUNNING, tracks = listOf(item("1"))),
                newDownloadRequest("https://youtu.be/12345678901"),
                newDownloadRequest("https://www.youtube.com/playlist?list=${list}2").copy(
                    status = RequestStatus.FAILED,
                    tracks = listOf(failedItem("1", unavailable = true)),
                    totalCount = 48,
                    skippedIds = setOf("1"),
                ),
            ),
        )
        val restored = DownloadQueueJson.decode(DownloadQueueJson.encode(queue))

        assertEquals(queue.ids(), restored.ids())
        assertEquals(listOf(list, "12345678901"), restored.waiting.map { it.id })
        assertEquals("Verano", restored[list]?.title)
        assertEquals("abcdefghijk", restored[list]?.coverId)
        assertEquals(1, restored["12345678901"]?.pendingTracks?.size)
        assertEquals(queue.failed, restored.failed)
        assertNull(restored.failed.single().error)
    }

    @Test
    fun `unreadable content gives an empty queue`() {
        assertNotNull(DownloadQueueJson.decode("{nope"))
        assertEquals(DownloadQueue(), DownloadQueueJson.decode("[{}]"))
    }

    @Test
    fun `asking again for a song adds its playlist to the request`() {
        val queue = DownloadQueue().add(video("a").copy(targetPlaylistIds = setOf("p")))
        val both = queue?.add(video("a").copy(targetPlaylistIds = setOf("q")))

        assertEquals(setOf("p", "q"), both?.get("a")?.targetPlaylistIds)
        assertEquals(1, both?.requests?.size)
        assertNull(both?.add(video("a").copy(targetPlaylistIds = setOf("p"))))
    }

    @Test
    fun `the playlists waiting for a song survive a restart`() {
        val queue = DownloadQueue(listOf(newDownloadRequest("https://youtu.be/dQw4w9WgXcQ").copy(targetPlaylistIds = setOf("p"))))

        assertEquals(setOf("p"), DownloadQueueJson.decode(DownloadQueueJson.encode(queue)).requests.single().targetPlaylistIds)
    }
}
