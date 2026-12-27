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

/** What YouTube Music is asked for. [params] is the value its own website sends for each filter. */
enum class YouTubeKind(internal val params: String) {
    SONGS("EgWKAQIIAWoOEAMQBRAEEAkQChAVEBA="),
    VIDEOS("EgWKAQIQAWoOEAMQBRAEEAkQChAVEBA="),
    ALBUMS("EgWKAQIYAWoOEAMQBRAEEAkQChAVEBA="),
    PLAYLISTS("EgeKAQQoAEABag4QAxAFEAQQCRAKEBUQEA=="),
}

/** A song, or a list of them, found on YouTube Music. */
data class YouTubeResult(
    val id: String,
    val title: String,
    val author: String,
    /** "Playlist", "Álbum", "Single"… Empty for a song. */
    val listType: String = "",
    /** Its duration, or the year of an album, as YouTube writes it. */
    val detail: String = "",
    val album: String = "",
    /** Only of the lists: the cover of a song comes from its ID. */
    val coverUrl: String? = null,
) {
    val isPlaylist: Boolean get() = listType.isNotEmpty()
    val url: String get() = "https://www.youtube.com/" + if (isPlaylist) "playlist?list=$id" else "watch?v=$id"
}

/** @param continuation asks for the next page; null on the last one. */
data class YouTubeResults(val items: List<YouTubeResult>, val continuation: String?)

/** Google refuses the searches of this connection for a while, after too many of them. */
class SearchRefusedException : IOException("YouTube ha limitado las búsquedas desde tu conexión. Prueba más tarde")

/** Milliseconds of a text like "5:04" or "1:02:03"; 0 if it is something else. */
internal fun durationMs(text: String): Long {
    val parts = text.split(':').map { it.toLongOrNull() ?: return 0L }
    return if (parts.size < 2) 0L else parts.fold(0L) { total, part -> total * 60 + part } * 1_000L
}

/** Searches only music, through the private API of the YouTube Music website, without a key. */
class YouTubeSearch {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    suspend fun search(query: String, kind: YouTubeKind): YouTubeResults =
        post(kind, JSONObject().put("query", query).put("params", kind.params))

    suspend fun next(continuation: String, kind: YouTubeKind): YouTubeResults =
        post(kind, JSONObject().put("continuation", continuation))

    private suspend fun post(kind: YouTubeKind, json: JSONObject): YouTubeResults = runInterruptible(Dispatchers.IO) {
        val clientContext = JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", CLIENT_VERSION)
            .put("hl", "es")
            .put("gl", "ES")
        val body = json.put("context", JSONObject().put("client", clientContext))
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("Origin", "https://music.youtube.com")
            .header("User-Agent", "Mozilla/5.0")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 403 || response.code == 429) throw SearchRefusedException()
            if (!response.isSuccessful) throw IOException("YouTube respondió HTTP ${response.code}")
            parse(response.body.string(), kind)
        }
    }

    internal companion object {
        private const val CLIENT_VERSION = "1.20261201.01.00"
        private const val SEPARATOR = " • "
        private val duration = Regex("\\d{1,2}(?::\\d{2}){1,2}")
        private val year = Regex("(?:19|20)\\d{2}")

        fun parse(body: String, kind: YouTubeKind): YouTubeResults {
            val root = JSONObject(body)
            // The first page comes in one, and the following ones in the other.
            val content = root.opt("continuationContents") ?: root.opt("contents")
            val items = findAll(content, "musicResponsiveListItemRenderer").mapNotNull { item ->
                if (kind == YouTubeKind.ALBUMS || kind == YouTubeKind.PLAYLISTS) list(item, kind) else song(item)
            }
            val continuation = findAll(content, "nextContinuationData").firstOrNull()
                ?.optString("continuation")?.takeIf { it.isNotBlank() }
            return YouTubeResults(items.distinctBy { it.id }.toList(), continuation)
        }

        /** Second line of a song: artists, album or number of views, and duration. */
        private fun song(item: JSONObject): YouTubeResult? {
            val id = item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf(YouTubeIds::isVideoId) ?: return null
            val details = runs(item, 1)
            val parts = textOf(details).split(SEPARATOR)
            return YouTubeResult(
                id = id,
                title = textOf(runs(item, 0)).ifBlank { return null },
                // One by one, as the text joins the last two with a word.
                author = linksTo(details, "ARTIST").joinToString(", ").ifBlank { parts.first() }.trim(),
                detail = parts.last().trim().takeIf(duration::matches).orEmpty(),
                album = linksTo(details, "ALBUM").firstOrNull().orEmpty().trim(),
            )
        }

        /** Null for the mixes, which YouTube makes up for each user and never end. */
        private fun list(item: JSONObject, kind: YouTubeKind): YouTubeResult? {
            val id = findAll(item.opt("overlay"), "watchPlaylistEndpoint").firstOrNull()?.optString("playlistId")
                ?.takeIf { YouTubeIds.extractPlaylistId(it) != null && !it.startsWith("RD") } ?: return null
            val parts = textOf(runs(item, 1)).split(SEPARATOR).map { it.trim() }
            val isAlbum = kind == YouTubeKind.ALBUMS
            val thumbnails = findAll(item.opt("thumbnail"), "thumbnail").firstNotNullOfOrNull { it.optJSONArray("thumbnails") }
            return YouTubeResult(
                id = id,
                title = textOf(runs(item, 0)).ifBlank { return null },
                author = parts.getOrNull(if (isAlbum) 1 else 0).orEmpty(),
                listType = if (isAlbum) parts.first().ifBlank { "Álbum" } else "Playlist",
                detail = parts.last().takeIf { isAlbum && year.matches(it) }.orEmpty(),
                coverUrl = thumbnails?.let(::cover),
            )
        }

        /** The smallest that looks sharp in a row, or else the largest. */
        private fun cover(thumbnails: JSONArray): String? {
            val images = (0 until thumbnails.length()).mapNotNull { thumbnails.optJSONObject(it) }.sortedBy { it.optInt("width") }
            return (images.firstOrNull { it.optInt("width") >= MIN_COVER_PX } ?: images.lastOrNull())
                ?.optString("url")?.takeIf { it.isNotBlank() }
        }

        private fun runs(item: JSONObject, column: Int): List<JSONObject> {
            val runs = item.optJSONArray("flexColumns")?.optJSONObject(column)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")?.optJSONArray("runs") ?: return emptyList()
            return (0 until runs.length()).mapNotNull { runs.optJSONObject(it) }
        }

        private fun textOf(runs: List<JSONObject>) = runs.joinToString("") { it.optString("text") }

        /** The texts that lead to a page of that type. */
        private fun linksTo(runs: List<JSONObject>, page: String): List<String> = runs.filter { run ->
            findAll(run, "browseEndpointContextMusicConfig").any { it.optString("pageType") == "MUSIC_PAGE_TYPE_$page" }
        }.map { it.optString("text") }

        /** Every object under [key], in order. */
        private fun findAll(value: Any?, key: String): Sequence<JSONObject> = when (value) {
            is JSONObject -> value.keys().asSequence().flatMap { name ->
                val child = value.opt(name)
                if (name == key && child is JSONObject) sequenceOf(child) else findAll(child, key)
            }
            is JSONArray -> (0 until value.length()).asSequence().flatMap { findAll(value.opt(it), key) }
            else -> emptySequence()
        }

        private const val MIN_COVER_PX = 190
    }
}
