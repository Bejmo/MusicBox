package com.musicbox.app.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.Closeable
import java.io.File
import java.io.FileNotFoundException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Why a song cannot be played from YouTube. A [FileNotFoundException] because Media3 does not insist on those. */
class StreamFailedException(val videoId: String, override val cause: Exception) :
    FileNotFoundException(cause.message ?: "No se pudo reproducir la canción")

/**
 * Songs that are played while they are downloaded to a cache, without entering the library. Each one goes to a file
 * that its readers follow as it grows. Thread safe.
 *
 * @param fetch downloads a video. It reports the file after each write to it, or null when it starts over, and returns
 * the finished file, which must be in [directory] and named after the video.
 */
class AudioStreams(
    private val directory: File,
    private val scope: CoroutineScope,
    private val maxBytes: Long = MAX_CACHE_BYTES,
    private val fetch: suspend (videoId: String, report: (File?) -> Unit) -> File,
) {
    private val streams = HashMap<String, Stream>()
    private var latest: Stream? = null

    /** The last download of each video. A cancelled one takes a moment to let go of its file. */
    private val jobs = HashMap<String, Job>()

    /** Follows the audio of a video from [position], and starts its download if it is not in the cache. */
    fun open(videoId: String, position: Long): Reader = synchronized(streams) {
        val stream = streams[videoId]?.takeIf { it.isUsable() } ?: start(videoId).also { streams[videoId] = it }
        stream.readers++
        latest = stream
        cancelAbandoned()
        Reader(stream, position)
    }

    private fun start(videoId: String): Stream {
        val stream = Stream(videoId)
        val cached = directory.listFiles().orEmpty().firstOrNull { it.nameWithoutExtension == videoId && it.extension != PARTIAL }
        trimCache(keep = cached)
        if (cached != null) {
            cached.setLastModified(System.currentTimeMillis())
            stream.finish(cached)
            return stream
        }
        val previous = jobs[videoId]
        val job = scope.launch {
            previous?.join()
            try {
                stream.finish(fetch(videoId, stream::report))
            } catch (error: Exception) {
                // A cancelled one has no readers left to tell.
                stream.fail(error)
            }
        }
        jobs.values.removeAll { it.isCompleted }
        jobs[videoId] = job
        stream.job = job
        return stream
    }

    /** Stops the downloads that nobody reads any more, other than the last one asked for. */
    private fun cancelAbandoned() {
        streams.values.removeAll { stream ->
            val abandoned = stream.readers == 0 && stream !== latest
            if (abandoned) stream.job?.cancel()
            abandoned
        }
    }

    /** Deletes what a closed app left halfway and, over the limit, what was played longest ago. */
    private fun trimCache(keep: File?) {
        var total = 0L
        directory.listFiles().orEmpty().filterNot { it == keep || streams[it.name.substringBefore('.')] != null }
            .sortedByDescending { it.lastModified() }
            .forEach { file ->
                total += file.length()
                if (file.extension == PARTIAL || total > maxBytes) file.delete()
            }
    }

    private fun release(stream: Stream) = synchronized(streams) {
        stream.readers--
        cancelAbandoned()
    }

    /** One song. Its fields are guarded by [lock], except [readers] and [job]. */
    internal class Stream(val videoId: String) {
        private val lock = ReentrantLock()
        private val changed = lock.newCondition()
        private var file: File? = null
        private var available = 0L
        private var finished = false
        private var error: Exception? = null

        /** Changes when the download starts over, in another file. */
        private var attempt = 0
        var readers = 0
        var job: Job? = null

        fun isUsable(): Boolean = lock.withLock { error == null && (!finished || file?.exists() == true) }

        fun report(partial: File?) = change {
            if (partial == null) attempt++
            file = partial
            available = partial?.length() ?: 0L
        }

        fun finish(result: File) = change {
            file = result
            available = result.length()
            finished = true
        }

        fun fail(cause: Exception) = change { error = cause }

        private fun change(block: () -> Unit) = lock.withLock {
            block()
            changed.signalAll()
        }

        /** Waits until there is something after [position]. Null at the end of the song. */
        fun awaitBeyond(position: Long): Pair<File, Int>? = lock.withLock {
            while (available <= position) {
                if (finished) return null
                error?.let { throw StreamFailedException(videoId, it) }
                changed.await()
            }
            file?.let { it to attempt }
        }

        /** The file just got its final name, or is about to. */
        fun awaitRename() = lock.withLock {
            if (finished) throw StreamFailedException(videoId, FileNotFoundException("Se ha borrado el audio temporal"))
            changed.await(RENAME_WAIT_MS, TimeUnit.MILLISECONDS)
        }
    }

    /** Reads a song in order. Used by one thread at a time; interrupting it ends the wait. */
    inner class Reader internal constructor(private val stream: Stream, private var position: Long) : Closeable {
        private var input: RandomAccessFile? = null
        private var openAttempt = -1
        private var closed = false

        /** Waits for the audio if it is not there yet. Returns -1 at the end of the song. */
        fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            while (true) {
                val (file, attempt) = stream.awaitBeyond(position) ?: return -1
                val source = input?.takeIf { openAttempt == attempt } ?: reopen(file, attempt) ?: continue
                val count = source.read(buffer, offset, length)
                if (count > 0) {
                    position += count
                    return count
                }
                // The download started over since the wait.
                input = null
                source.close()
            }
        }

        private fun reopen(file: File, attempt: Int): RandomAccessFile? {
            input?.close()
            input = null
            val opened = try {
                RandomAccessFile(file, "r")
            } catch (_: FileNotFoundException) {
                stream.awaitRename()
                return null
            }
            opened.seek(position)
            openAttempt = attempt
            input = opened
            return opened
        }

        override fun close() {
            if (closed) return
            closed = true
            input?.close()
            release(stream)
        }
    }

    private companion object {
        const val PARTIAL = "part"
        const val MAX_CACHE_BYTES = 300L * 1024 * 1024
        const val RENAME_WAIT_MS = 50L
    }
}
