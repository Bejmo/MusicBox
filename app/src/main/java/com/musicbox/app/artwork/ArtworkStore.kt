package com.musicbox.app.artwork

import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Covers from the network, kept on disk as they were downloaded.
 *
 * @param isImage rejects answers that are not a picture, such as the login page of a public Wi-Fi.
 */
internal class ArtworkStore(
    private val directory: File,
    private val download: (url: String) -> ByteArray?,
    private val isImage: (ByteArray) -> Boolean,
) {
    // A cover requested twice at once is downloaded once.
    private val locks = Array(16) { Mutex() }

    fun contains(url: String): Boolean = fileFor(url).exists()

    fun read(url: String): ByteArray? = fileFor(url).takeIf { it.exists() }?.readBytes()

    /** Downloads the cover unless it is already stored. Null if the answer is not an image. */
    suspend fun fetch(url: String): ByteArray? = locks[url.hashCode().mod(locks.size)].withLock {
        read(url) ?: download(url)?.takeIf(isImage)?.also { bytes ->
            // A cover that cannot be saved, for example without free space, is still shown.
            runCatching { save(fileFor(url), bytes) }
        }
    }

    /** Written apart and renamed, so that an interrupted write never leaves half a cover. */
    private fun save(target: File, bytes: ByteArray) {
        directory.mkdirs()
        val partial = File(directory, "${target.name}.part")
        partial.writeBytes(bytes)
        if (!partial.renameTo(target)) partial.delete()
    }

    private fun fileFor(url: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        return File(directory, digest.joinToString("") { "%02x".format(it) })
    }
}
