package com.musicbox.app.playlistfile

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads and writes the playlist files that the user picks. */
class PlaylistFiles(private val contentResolver: ContentResolver) {
    /** Null if it is not a playlist that can be read. */
    suspend fun read(uri: Uri): PlaylistFile? = withContext(Dispatchers.IO) {
        val content = contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
                // Any file can be picked, a song too.
                if (output.size() > MAX_BYTES) return@withContext null
            }
            output.toByteArray()
        } ?: return@withContext null
        PlaylistFile.parse(content, displayName(uri))
    }

    suspend fun write(target: Uri, playlist: PlaylistFile) = withContext(Dispatchers.IO) {
        // Truncated, in case it takes the place of a longer file.
        val output = checkNotNull(contentResolver.openOutputStream(target, "wt")) { "Could not open the file to write" }
        output.use { it.write(playlist.toM3u8().toByteArray()) }
    }

    private fun displayName(uri: Uri): String =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }.orEmpty()

    private companion object {
        const val MAX_BYTES = 5 * 1024 * 1024
    }
}
