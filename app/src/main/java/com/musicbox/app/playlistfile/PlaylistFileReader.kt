package com.musicbox.app.playlistfile

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the playlist file that the user picks. */
class PlaylistFileReader(private val contentResolver: ContentResolver) {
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

    private fun displayName(uri: Uri): String =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }.orEmpty()

    private companion object {
        const val MAX_BYTES = 5 * 1024 * 1024
    }
}
