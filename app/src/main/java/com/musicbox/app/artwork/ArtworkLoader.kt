package com.musicbox.app.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.core.graphics.scale
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.youtube.YouTubeIds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** Waits before each new attempt at a cover that could not be downloaded. */
private val RETRY_DELAYS_MS = longArrayOf(2_000, 5_000, 15_000)

/** How many covers are decoded, and how many downloaded, at once. */
private const val PARALLEL_LOADS = 4

/** In-app cover art: downloaded once to disk, decoded to the requested size and cached in memory. */
internal object ArtworkLoader {
    private val decoding = Dispatchers.IO.limitedParallelism(PARALLEL_LOADS)
    private val downloading = Dispatchers.IO.limitedParallelism(PARALLEL_LOADS)

    @Volatile
    private var store: ArtworkStore? = null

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
        val uri = sourceUri(track) ?: return null
        val url = remoteUrl(track)
        // Apart from the downloads, so that covers already on the device never wait for the network.
        val local = attempt(decoding) {
            cached(key) ?: (if (url != null) store(context).read(url) else openArtworkStream(context, uri)?.use { it.readBytes() })
                ?.let { decode(context, uri, it, sizeDp) }
        }
        val bitmap = local ?: url?.let {
            val bytes = attempt(downloading) { store(context).fetch(it) } ?: return null
            attempt(decoding) { decode(context, uri, bytes, sizeDp) }
        }
        return bitmap?.also { cache.put(key, it) }
    }

    /** Address of the cover when it comes from the network. */
    fun remoteUrl(track: MusicTrack): String? =
        sourceUri(track)?.takeIf { it.scheme == "http" || it.scheme == "https" }?.toString()

    suspend fun isStored(context: Context, url: String): Boolean = withContext(decoding) { store(context).contains(url) }

    /** Downloads a cover to disk without decoding it. Returns false if it could not be read. */
    suspend fun saveToDisk(context: Context, url: String): Boolean =
        attempt(Dispatchers.IO) { store(context).fetch(url) } != null

    /** Tries again after a failed [load]. Only covers from the network can start working by themselves. */
    suspend fun retry(context: Context, track: MusicTrack, sizeDp: Int): Bitmap? {
        if (remoteUrl(track) == null) return null
        for (wait in RETRY_DELAYS_MS) {
            delay(wait)
            load(context, track, sizeDp)?.let { return it }
        }
        return null
    }

    private fun sourceUri(track: MusicTrack): Uri? = track.artworkUri?.let(Uri::parse)
        ?: track.id.takeIf(YouTubeIds::isVideoId)?.let { Uri.parse(YouTubeIds.thumbnailUrl(it)) }

    /** Null if [block] fails. Rows that scroll away are cancelled before their turn comes. */
    private suspend fun <T> attempt(dispatcher: CoroutineDispatcher, block: suspend () -> T?): T? = withContext(dispatcher) {
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            null
        }
    }

    private fun store(context: Context): ArtworkStore = store ?: synchronized(this) {
        store ?: ArtworkStore(
            directory = File(context.cacheDir, "artwork"),
            download = { url -> openArtworkStream(context, Uri.parse(url))?.use { it.readBytes() } },
            isImage = { bytes -> boundsOf(bytes).outWidth > 0 },
        ).also { store = it }
    }

    private fun boundsOf(bytes: ByteArray) = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, this)
    }

    private fun decode(context: Context, uri: Uri, bytes: ByteArray, sizeDp: Int): Bitmap? {
        val fromYouTube = uri.host?.endsWith("ytimg.com") == true
        val target = (sizeDp * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
        val bounds = boundsOf(bytes)
        val options = BitmapFactory.Options().apply {
            inSampleSize = artworkSampleSize(bounds.outWidth, bounds.outHeight, target, if (fromYouTube) YOUTUBE_MIN_CONTENT else 1f)
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val cropped = if (fromYouTube) cropYouTubeArtwork(decoded) else decoded
        val (width, height) = artworkScaledSize(cropped.width, cropped.height, target) ?: return cropped
        return cropped.scale(width, height)
    }
}
