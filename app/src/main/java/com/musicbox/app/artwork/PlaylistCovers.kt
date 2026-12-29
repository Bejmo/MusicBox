package com.musicbox.app.artwork

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.scale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** The covers that the user cuts from a picture for the playlists. */
internal class PlaylistCovers(private val contentResolver: ContentResolver, private val directory: File) {
    /** The picture, reduced if it is very large, or null if it cannot be read. */
    suspend fun read(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= 28) decode(uri) else decodeOld(uri)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            null
        }
    }

    /** Returns the address of the file. Each cover has its own, as they are kept in memory by it. */
    suspend fun save(cover: Bitmap): String = withContext(Dispatchers.IO) {
        directory.mkdirs()
        val file = newFile(directory)
        val sized = if (cover.width > MAX_COVER_PX) cover.scale(MAX_COVER_PX, MAX_COVER_PX) else cover
        val written = file.outputStream().use { sized.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        if (!written) {
            file.delete()
            error("Could not write the cover")
        }
        Uri.fromFile(file).toString()
    }

    @RequiresApi(28)
    private fun decode(uri: Uri): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
        // One of the graphics memory cannot be cut.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height))
    }

    /** The turn that some cameras only write down is lost: the editor can turn the picture. */
    private fun decodeOld(uri: Uri): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        if (options.outWidth <= 0) return null
        options.inSampleSize = sampleSize(options.outWidth, options.outHeight)
        options.inJustDecodeBounds = false
        return contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun sampleSize(width: Int, height: Int): Int {
        var size = 1
        while (maxOf(width, height) / size > MAX_PICTURE_PX) size *= 2
        return size
    }

    companion object {
        private const val MAX_PICTURE_PX = 4_096
        private const val MAX_COVER_PX = 1_024

        fun newFile(directory: File) = File(directory, "playlist-${UUID.randomUUID()}.jpg")
    }
}
