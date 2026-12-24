package com.musicbox.app.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.youtube.YouTubeIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Waits before each new attempt at a cover that could not be downloaded. */
private val RETRY_DELAYS_MS = longArrayOf(2_000, 5_000, 15_000)

/** In-app cover art: decoded to the requested size and cached in memory. */
internal object ArtworkLoader {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun cacheKey(track: MusicTrack, sizeDp: Int): String {
        val sourceKey = track.artworkUri?.let(Uri::parse)?.toString()
            ?: if (YouTubeIds.isVideoId(track.id)) YouTubeIds.thumbnailUrl(track.id) else track.filePath
        return "${track.id}:$sourceKey@$sizeDp"
    }

    fun cached(key: String): Bitmap? = cache.get(key)

    /** Returns null when the track has no readable cover. */
    suspend fun load(context: Context, track: MusicTrack, sizeDp: Int): Bitmap? {
        val key = cacheKey(track, sizeDp)
        cached(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            cached(key) ?: runCatching { decode(context, track, sizeDp) }
                .getOrNull()
                ?.also { cache.put(key, it) }
        }
    }

    /** Tries again after a failed [load]. Only covers from the network can start working by themselves. */
    suspend fun retry(context: Context, track: MusicTrack, sizeDp: Int): Bitmap? {
        if (sourceUri(track)?.scheme !in setOf("http", "https")) return null
        for (wait in RETRY_DELAYS_MS) {
            delay(wait)
            load(context, track, sizeDp)?.let { return it }
        }
        return null
    }

    private fun sourceUri(track: MusicTrack): Uri? = track.artworkUri?.let(Uri::parse)
        ?: track.id.takeIf(YouTubeIds::isVideoId)?.let { Uri.parse(YouTubeIds.thumbnailUrl(it)) }

    private fun decode(context: Context, track: MusicTrack, sizeDp: Int): Bitmap? {
        val uri = sourceUri(track) ?: return null
        val bytes = openArtworkStream(context, uri)?.use { it.readBytes() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val targetPixels = (sizeDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > targetPixels * 2 || bounds.outHeight / sampleSize > targetPixels * 2) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        return if (uri.host?.endsWith("ytimg.com") == true) cropYouTubeArtwork(decoded) else decoded
    }
}
