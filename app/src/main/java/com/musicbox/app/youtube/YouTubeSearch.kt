package com.musicbox.app.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A video or playlist found on YouTube. */
data class YouTubeResult(
    val id: String,
    val title: String,
    val author: String,
    val isPlaylist: Boolean,
    /** Its duration, or how many videos a playlist has, as YouTube writes it. */
    val length: String,
    val coverId: String?,
) {
    val url: String get() = "https://www.youtube.com/" + if (isPlaylist) "playlist?list=$id" else "watch?v=$id"
}

/** @param continuation asks for the next page; null on the last one. */
data class YouTubeResults(val items: List<YouTubeResult>, val continuation: String?)

/** Searches videos and playlists through the private API of the YouTube website, without a key. */
class YouTubeSearch {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    suspend fun search(query: String): YouTubeResults = post("query", query)

    suspend fun next(continuation: String): YouTubeResults = post("continuation", continuation)

    private suspend fun post(key: String, value: String): YouTubeResults = runInterruptible(Dispatchers.IO) {
        val clientContext = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", CLIENT_VERSION)
            .put("hl", "es")
            .put("gl", "ES")
        val body = JSONObject()
            .put("context", JSONObject().put("client", clientContext))
            .put(key, value)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("Origin", "https://www.youtube.com")
            .header("User-Agent", "Mozilla/5.0")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("YouTube respondió HTTP ${response.code}")
            parse(response.body.string())
        }
    }

    internal companion object {
        private const val CLIENT_VERSION = "2.20261201.01.00"
        private val thumbnailId = Regex("/vi(?:_webp)?/([A-Za-z0-9_-]{11})/")

        fun parse(body: String): YouTubeResults {
            val items = ArrayList<YouTubeResult>()
            var continuation: String? = null
            fun visit(value: Any?) {
                when (value) {
                    is JSONObject -> value.keys().forEach { key ->
                        val child = value.opt(key)
                        when (key) {
                            "videoRenderer" -> (child as? JSONObject)?.let(::video)?.let(items::add)
                            "lockupViewModel" -> (child as? JSONObject)?.let(::playlist)?.let(items::add)
                            "continuationItemRenderer" -> continuation = token(child as? JSONObject) ?: continuation
                            else -> visit(child)
                        }
                    }
                    is JSONArray -> for (index in 0 until value.length()) visit(value.opt(index))
                }
            }
            val root = JSONObject(body)
            // The first page comes in one, and the following ones in the other.
            visit(root.opt("contents"))
            visit(root.opt("onResponseReceivedCommands"))
            return YouTubeResults(items.distinctBy { it.id }, continuation)
        }

        private fun video(json: JSONObject): YouTubeResult? {
            val id = json.optString("videoId").takeIf(YouTubeIds::isVideoId) ?: return null
            // Live streams have no duration, and cannot be downloaded.
            val length = text(json.optJSONObject("lengthText")).ifBlank { return null }
            val author = text(json.optJSONObject("ownerText")).trim().removeSuffix(" - Topic")
            return YouTubeResult(id, text(json.optJSONObject("title")), author, isPlaylist = false, length = length, coverId = id)
        }

        /** Null for what is not a playlist, and for the mixes, which YouTube makes up for each user and never end. */
        private fun playlist(json: JSONObject): YouTubeResult? {
            val id = json.optString("contentId")
            if (json.optString("contentType") != "LOCKUP_CONTENT_TYPE_PLAYLIST" || id.startsWith("RD")) return null
            val image = json.optJSONObject("contentImage")
            val metadata = json.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
            val author = metadata?.optJSONObject("metadata")?.optJSONObject("contentMetadataViewModel")
                ?.optJSONArray("metadataRows")?.optJSONObject(0)?.optJSONArray("metadataParts")?.optJSONObject(0)?.optJSONObject("text")
            return YouTubeResult(
                id = id,
                title = text(metadata?.optJSONObject("title")).ifBlank { return null },
                author = text(author).trim(),
                isPlaylist = true,
                length = find(image, "thumbnailBadgeViewModel")?.optString("text").orEmpty(),
                coverId = image?.toString()?.replace("\\/", "/")?.let { thumbnailId.find(it) }?.groupValues?.get(1),
            )
        }

        private fun token(json: JSONObject?): String? = json?.optJSONObject("continuationEndpoint")
            ?.optJSONObject("continuationCommand")?.optString("token")?.takeIf { it.isNotBlank() }

        private fun text(json: JSONObject?): String {
            if (json == null) return ""
            val runs = json.optJSONArray("runs") ?: return json.optString("simpleText").ifBlank { json.optString("content") }
            return (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }
        }

        private fun find(value: Any?, key: String): JSONObject? = when (value) {
            is JSONObject -> value.optJSONObject(key) ?: value.keys().asSequence().firstNotNullOfOrNull { find(value.opt(it), key) }
            is JSONArray -> (0 until value.length()).firstNotNullOfOrNull { find(value.opt(it), key) }
            else -> null
        }
    }
}
