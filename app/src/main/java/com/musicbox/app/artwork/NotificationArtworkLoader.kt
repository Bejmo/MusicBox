package com.musicbox.app.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.youtube.YouTubeIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Square JPEG cover art for the media notification, cached in memory. */
internal class NotificationArtworkLoader(private val context: Context) {
    private val cache = object : LruCache<String, ByteArray>(4 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = (value.size / 1024).coerceAtLeast(1)
    }

    /** Prefers the high resolution YouTube thumbnail over the small one. */
    fun uriFor(track: MusicTrack): Uri? {
        val uri = track.artworkUri?.let(Uri::parse)
            ?: track.id.takeIf(YouTubeIds::isVideoId)?.let { Uri.parse(YouTubeIds.thumbnailUrl(it)) }
            ?: return null
        if (uri.host?.endsWith("ytimg.com") != true) return uri
        val path = uri.path.orEmpty()
        return if (path.endsWith("hqdefault.jpg") || path.endsWith("mqdefault.jpg")) {
            uri.buildUpon().path(path.substringBeforeLast('/') + "/maxresdefault.jpg").build()
        } else {
            uri
        }
    }

    fun cached(track: MusicTrack): ByteArray? = cache.get(cacheKey(track))

    suspend fun load(track: MusicTrack): ByteArray? {
        val uri = uriFor(track) ?: return null
        val key = cacheKey(track)
        cache.get(key)?.let { return it }
        val data = withContext(Dispatchers.IO) { runCatching { render(uri) }.getOrNull() } ?: return loadStored(track)
        cache.put(key, data)
        return data
    }

    /** The smaller cover the app keeps on disk, for when there is no connection. Not cached, to try the large one again. */
    private suspend fun loadStored(track: MusicTrack): ByteArray? {
        val cover = ArtworkLoader.load(context, track, STORED_SIZE_DP) ?: return null
        return withContext(Dispatchers.IO) { cover.toJpeg() }
    }

    private fun cacheKey(track: MusicTrack): String = "${track.id}:${uriFor(track)}"

    private fun render(uri: Uri): ByteArray? {
        val input = openArtworkStream(context, uri) ?: return null
        val imageBytes = input.use { it.readBytes() }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > 2048 || bounds.outHeight / sampleSize > 2048) sampleSize *= 2
        val decoded = BitmapFactory.decodeByteArray(
            imageBytes,
            0,
            imageBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        ) ?: return null
        val isYouTubeArtwork = uri.host?.endsWith("ytimg.com") == true
        val cropped = if (isYouTubeArtwork) cropYouTubeArtwork(decoded) else cropArtworkToSquare(decoded)
        val outputSize = cropped.width.coerceAtMost(1024).coerceAtLeast(512)
        val output = if (cropped.width == outputSize) cropped else Bitmap.createScaledBitmap(cropped, outputSize, outputSize, true)
        val data = output.toJpeg()
        if (output !== cropped) output.recycle()
        if (cropped !== decoded) cropped.recycle()
        decoded.recycle()
        return data
    }

    private fun Bitmap.toJpeg(): ByteArray = ByteArrayOutputStream().use { stream ->
        compress(Bitmap.CompressFormat.JPEG, 92, stream)
        stream.toByteArray()
    }

    private companion object {
        const val STORED_SIZE_DP = 192
    }
}
