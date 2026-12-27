package com.musicbox.app.youtube

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Reads every artist of a song from YouTube Music. YouTube itself only gives the channel, which is one of them. */
class YouTubeArtists {
    private val client = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    /** The artists separated by commas, or null when YouTube Music does not have the video; throws when it cannot be read. */
    suspend fun read(videoId: String): String? = withContext(Dispatchers.IO) { parse(next(videoId), videoId) }

    /** The same, or null when they could not be read. */
    suspend fun find(videoId: String): String? = try {
        read(videoId)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.w("YouTubeArtists", "Could not read the artists of $videoId", error)
        null
    }

    private fun next(videoId: String): String {
        val clientContext = JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", CLIENT_VERSION)
            .put("hl", "es")
            .put("gl", "ES")
        val body = JSONObject()
            .put("context", JSONObject().put("client", clientContext))
            .put("videoId", videoId)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/next?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0")
            .post(body)
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("YouTube Music respondió HTTP ${response.code}")
            response.body.string()
        }
    }

    internal companion object {
        private const val CLIENT_VERSION = "1.20261201.01.00"

        /** The byline is "A, B y C • album • year", with each name and each separator apart. */
        fun parse(body: String, videoId: String): String? {
            val runs = song(JSONObject(body), videoId)?.optJSONObject("longBylineText")?.optJSONArray("runs") ?: return null
            return (0 until runs.length()).map { runs.optJSONObject(it)?.optString("text").orEmpty() }
                .takeWhile { it.trim() != "•" }
                .filterIndexed { index, _ -> index % 2 == 0 }
                .map { it.trim().removeSuffix(" - Topic") }
                .filter { it.isNotEmpty() }
                .joinToString(", ")
                .ifEmpty { null }
        }

        private fun song(value: Any?, videoId: String): JSONObject? = when (value) {
            is JSONObject -> value.optJSONObject("playlistPanelVideoRenderer")?.takeIf { it.optString("videoId") == videoId }
                ?: value.keys().asSequence().firstNotNullOfOrNull { song(value.opt(it), videoId) }
            is JSONArray -> (0 until value.length()).firstNotNullOfOrNull { song(value.opt(it), videoId) }
            else -> null
        }
    }
}
