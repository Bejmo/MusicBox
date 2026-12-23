package com.musicbox.app.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.media.MediaMetadataRetriever
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalAudioImporter(
    private val contentResolver: ContentResolver,
    private val audioDirectory: File,
) {
    suspend fun import(uri: Uri): MusicTrack = withContext(Dispatchers.IO) {
        audioDirectory.mkdirs()
        val file = File(audioDirectory, "${UUID.randomUUID()}.${extension(uri)}")
        contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Could not open the selected audio file" }
            file.outputStream().use(input::copyTo)
        }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?: displayName(uri).substringBeforeLast('.')
            MusicTrack(
                id = file.nameWithoutExtension,
                title = title,
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Unknown artist",
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: "Local audio",
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                filePath = file.absolutePath,
                artworkUri = null,
                mimeType = contentResolver.getType(uri) ?: "audio/mp4",
            )
        } finally {
            retriever.release()
        }
    }

    private fun extension(uri: Uri): String =
        contentResolver.getType(uri)?.substringAfter('/')?.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) } ?: "m4a"

    private fun displayName(uri: Uri): String =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else "Audio"
        } ?: "Audio"
}
