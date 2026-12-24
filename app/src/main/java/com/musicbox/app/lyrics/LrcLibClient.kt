package com.musicbox.app.lyrics

import android.os.SystemClock
import com.musicbox.app.BuildConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.random.Random

@Serializable
data class LrcLibRecord(
    val trackName: String = "",
    val artistName: String = "",
    val duration: Double? = null,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
) {
    val synced: String? get() = syncedLyrics?.takeIf { it.isNotBlank() }
    val plain: String? get() = plainLyrics?.takeIf { it.isNotBlank() }
    val hasContent: Boolean get() = instrumental || synced != null || plain != null
}

/** Reads lyrics from lrclib.net. Requests go one at a time: callers must not overlap them. */
class LrcLibClient {
    private val client = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()
    private var lastRequestAt = 0L

    /** Returns null when there are no lyrics; throws when the search could not be made. */
    suspend fun find(queries: List<LyricsQuery>): LrcLibRecord? {
        var unsynced: LrcLibRecord? = null
        queries.forEach { query ->
            val record = get(query)?.takeIf { it.hasContent }
            if (record != null && (record.synced != null || record.instrumental)) return record
            val best = LyricsMatcher.choose(query, search(query))
            if (best?.synced != null) return best
            unsynced = unsynced ?: record ?: best
        }
        return unsynced
    }

    private suspend fun get(query: LyricsQuery): LrcLibRecord? {
        if (query.durationSeconds !in 1..3600) return null
        val url = "$BASE_URL/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", query.title)
            .addQueryParameter("artist_name", query.artist)
            .addQueryParameter("duration", query.durationSeconds.toString())
        if (query.album.isNotBlank()) url.addQueryParameter("album_name", query.album)
        return request(url.build())?.let { json.decodeFromString<LrcLibRecord>(it) }
    }

    private suspend fun search(query: LyricsQuery): List<LrcLibRecord> {
        val url = "$BASE_URL/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", query.title)
            .addQueryParameter("artist_name", query.mainArtist)
            .build()
        return request(url)?.let(::parseResults).orEmpty()
    }

    /** Body of the response, or null if not found. Waits once when the server asks to slow down. */
    private suspend fun request(url: HttpUrl): String? {
        repeat(2) { attempt ->
            delay(lastRequestAt + MIN_INTERVAL_MS - SystemClock.elapsedRealtime())
            lastRequestAt = SystemClock.elapsedRealtime()
            val reply = client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).await()
            when {
                reply.code == 404 -> return null
                reply.code in 200..299 -> return reply.body
                reply.code !in RETRYABLE || attempt > 0 || reply.retryAfterSeconds > MAX_WAIT_SECONDS ->
                    throw IOException("LRCLIB respondió HTTP ${reply.code}")
            }
            delay((reply.retryAfterSeconds * 1_000L * Random.nextDouble(1.0, 1.3)).toLong())
        }
        return null
    }

    private class Reply(val code: Int, val body: String, val retryAfterSeconds: Long)

    private suspend fun Call.await(): Reply = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

            override fun onResponse(call: Call, response: Response) {
                val reply = runCatching {
                    response.use { Reply(it.code, it.body.string(), it.header("Retry-After")?.toLongOrNull() ?: 1L) }
                }
                reply.fold(continuation::resume, continuation::resumeWithException)
            }
        })
    }

    internal companion object {
        private const val BASE_URL = "https://lrclib.net/api"
        private const val USER_AGENT = "MusicBox/${BuildConfig.VERSION_NAME}"
        private const val MIN_INTERVAL_MS = 300L
        private const val MAX_WAIT_SECONDS = 30L
        private val RETRYABLE = setOf(429, 503)
        private val json = Json { ignoreUnknownKeys = true }

        fun parseResults(body: String): List<LrcLibRecord> = json.decodeFromString(body)
    }
}
