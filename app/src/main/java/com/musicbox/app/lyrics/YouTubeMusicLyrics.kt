package com.musicbox.app.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Reads the synchronized lyrics that YouTube Music shows for a video. */
class YouTubeMusicLyrics {
    private val client = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    /** LRC text, or null when the video has no lyrics with times; throws when they could not be read. */
    suspend fun find(videoId: String): String? = withContext(Dispatchers.IO) {
        val lyricsId = lyricsId(post("next", "WEB_REMIX", WEB_VERSION, "videoId", videoId)) ?: return@withContext null
        // Only the mobile client receives the times.
        toLrc(post("browse", "ANDROID_MUSIC", ANDROID_VERSION, "browseId", lyricsId))
    }

    private fun post(endpoint: String, clientName: String, clientVersion: String, key: String, value: String): String {
        val clientContext = JSONObject()
            .put("clientName", clientName)
            .put("clientVersion", clientVersion)
            .put("hl", "es")
            .put("gl", "ES")
        val body = JSONObject()
            .put("context", JSONObject().put("client", clientContext))
            .put(key, value)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0")
            .post(body)
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("YouTube Music respondió HTTP ${response.code}")
            response.body.string()
        }
    }

    internal companion object {
        private const val WEB_VERSION = "1.20261201.01.00"
        private const val ANDROID_VERSION = "7.21.50"
        private const val GAP = "♪"
        private val LYRICS_ID = Regex(""""browseId"\s*:\s*"(MPLY[^"]+)"""")

        /** Identifier of the lyrics tab in the response of `next`. */
        fun lyricsId(body: String): String? = LYRICS_ID.find(body)?.groupValues?.get(1)

        /** LRC text of the response of `browse`. The lines of some videos come without times: those are left out. */
        fun toLrc(body: String): String? {
            val lines = findTimedLyrics(JSONObject(body)) ?: return null
            return (0 until lines.length()).mapNotNull { index ->
                val line = lines.optJSONObject(index) ?: return@mapNotNull null
                val start = line.optJSONObject("cueRange")?.optString("startTimeMilliseconds")?.toLongOrNull()
                    ?: return@mapNotNull null
                val text = line.optString("lyricLine").replace(Regex("\\s+"), " ").trim().takeUnless { it == GAP }.orEmpty()
                String.format(Locale.ROOT, "[%02d:%02d.%03d]%s", start / 60_000, start / 1_000 % 60, start % 1_000, text)
            }.joinToString("\n").takeIf(LrcParser::hasVerses)
        }

        private fun findTimedLyrics(value: Any?): JSONArray? = when (value) {
            is JSONObject -> value.optJSONArray("timedLyricsData")
                ?: value.keys().asSequence().firstNotNullOfOrNull { findTimedLyrics(value.opt(it)) }
            is JSONArray -> (0 until value.length()).firstNotNullOfOrNull { findTimedLyrics(value.opt(it)) }
            else -> null
        }
    }
}
