package com.musicbox.app.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

data class YouTubePlaylistItem(
    val videoId: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val album: String? = null,
    val year: Int? = null,
)

data class YouTubePlaylistPage(
    val title: String,
    val items: List<YouTubePlaylistItem>,
    val continuation: String?,
)

class YouTubePlaylistService {
    // La versión de cliente web que publica la propia página de la última playlist leída.
    @Volatile private var webClientVersion: String? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun fetchAll(input: String): Pair<String, List<YouTubePlaylistItem>> = withContext(Dispatchers.IO) {
        val playlistId = extractPlaylistId(input) ?: error("Pega un enlace de playlist de YouTube válido")
        val pageRequest = Request.Builder()
            .url("https://www.youtube.com/playlist?list=$playlistId")
            .header("User-Agent", USER_AGENT)
            .header("Cookie", "CONSENT=YES+1")
            .build()
        val response = client.newCall(pageRequest).execute()
        val html = try {
            check(response.isSuccessful) { "No se pudo abrir la playlist (HTTP ${response.code})" }
            response.body.string()
        } finally {
            response.close()
        }

        val initialData = extractInitialData(html)
        val apiKey = Regex("\\\"INNERTUBE_API_KEY\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"")
            .find(html)?.groupValues?.get(1) ?: error("YouTube no entregó la configuración de playlist")
        val clientVersion = Regex("\\\"INNERTUBE_CLIENT_VERSION\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"")
            .find(html)?.groupValues?.get(1) ?: error("YouTube no entregó una versión de cliente válida")
        webClientVersion = clientVersion
        val visitorData = Regex("\\\"VISITOR_DATA\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"")
            .find(html)?.groupValues?.get(1)

        var page = parsePage(initialData, playlistId)
        val playlistTitle = page.title
        val allItems = LinkedHashMap<String, YouTubePlaylistItem>()
        page.items.forEach { allItems[it.videoId] = it }
        var continuation = page.continuation
        val seenTokens = HashSet<String>()
        var pages = 1
        while (!continuation.isNullOrBlank() && pages < MAX_PAGES && seenTokens.add(continuation)) {
            val continuationJson = fetchContinuation(continuation, apiKey, clientVersion, visitorData)
            page = parsePage(continuationJson, playlistId)
            check(page.items.isNotEmpty()) { "YouTube no devolvió más canciones al continuar la playlist." }
            page.items.forEach { allItems.putIfAbsent(it.videoId, it) }
            continuation = page.continuation
            pages++
        }
        check(continuation.isNullOrBlank()) { "La playlist es demasiado grande o YouTube no completó la paginación; no se ha sincronizado." }
        check(allItems.isNotEmpty()) { "No se encontraron vídeos en la playlist. Comprueba que sea pública o no listada." }
        playlistTitle to allItems.values.toList()
    }

    // Solo metadatos: sin atestación la respuesta no trae audio, pero sí los datos del vídeo.
    suspend fun fetchMetadata(videoId: String): YouTubePlaylistItem = withContext(Dispatchers.IO) {
        val clientContext = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", checkNotNull(webClientVersion) { "Lee antes la playlist" })
            .put("hl", "en")
            .put("gl", "US")
        val body = JSONObject()
            .put("videoId", videoId)
            .put("context", JSONObject().put("client", clientContext))
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("Origin", "https://www.youtube.com")
            .header("User-Agent", USER_AGENT)
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "YouTube respondió con HTTP ${response.code}" }
            val root = JSONObject(response.body.string())
            val details = root.optJSONObject("videoDetails")
            check(details != null && details.optString("videoId") == videoId && details.optString("title").isNotBlank()) {
                "YouTube no devolvió los datos del vídeo"
            }
            val (album, year) = extractMusicMetadata(root, details)
            YouTubePlaylistItem(
                videoId = videoId,
                title = details.optString("title"),
                artist = details.optString("author").removeSuffix(" - Topic").ifBlank { "Artista desconocido" },
                durationMs = details.optString("lengthSeconds").toLongOrNull()?.times(1000L) ?: 0L,
                album = album,
                year = year,
            )
        }
    }

    fun extractPlaylistId(input: String): String? {
        val raw = input.trim()
        if (raw.matches(Regex("[A-Za-z0-9_-]{11}"))) return null
        if (raw.matches(Regex("[A-Za-z0-9_-]{10,80}")) &&
            listOf("PL", "UU", "LL", "FL", "RD", "OLAK", "MPREb_").any { raw.startsWith(it) }
        ) return raw
        val query = raw.substringAfter('?', "").substringBefore('#')
        return query.split('&').firstNotNullOfOrNull { part ->
            if (!part.startsWith("list=")) return@firstNotNullOfOrNull null
            runCatching { URLDecoder.decode(part.substringAfter('='), StandardCharsets.UTF_8.name()) }.getOrNull()
        }?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{10,80}")) }
    }

    private fun fetchContinuation(
        token: String,
        apiKey: String,
        clientVersion: String,
        visitorData: String?,
    ): JSONObject {
        val clientContext = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", clientVersion)
            .put("hl", "es")
            .put("gl", "ES")
            .put("originalUrl", "https://www.youtube.com")
            .put("platform", "DESKTOP")
        if (!visitorData.isNullOrBlank()) clientContext.put("visitorData", visitorData)
        val body = JSONObject()
            .put("context", JSONObject().put("client", clientContext))
            .put("continuation", token)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/browse?key=$apiKey&prettyPrint=false")
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .header("X-Origin", "https://www.youtube.com")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", clientVersion)
            .header("User-Agent", USER_AGENT)
            .header("Cookie", "CONSENT=YES+1")
            .post(body)
            .build()
        val response = client.newCall(request).execute()
        try {
            check(response.isSuccessful) { "YouTube no pudo cargar la playlist (HTTP ${response.code})" }
            return JSONObject(response.body.string())
        } finally {
            response.close()
        }
    }

    private fun parsePage(json: JSONObject, fallbackId: String): YouTubePlaylistPage {
        val title = findNamedObject(json, "playlistMetadataRenderer")?.optString("title")
            ?.takeIf { it.isNotBlank() }
            ?: findNamedObject(json, "playlistHeaderRenderer")?.let { textOf(it.optJSONObject("title")) }
            ?: "Playlist $fallbackId"
        val isAlbum = fallbackId.startsWith("OLAK", ignoreCase = true)
        val album = title.removeAlbumPrefix().takeIf { isAlbum }
        val renderers = ArrayList<JSONObject>()
        collectVideoRenderers(json, renderers)
        val items = renderers.mapNotNull { renderer ->
            val videoId = renderer.optString("videoId").takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) } ?: return@mapNotNull null
            val title = textOf(renderer.optJSONObject("title")).ifBlank { "YouTube audio" }
            val artist = textOf(renderer.optJSONObject("shortBylineText"))
                .ifBlank { textOf(renderer.optJSONObject("longBylineText")) }
                .removeSuffix(" - Topic")
                .ifBlank { "Artista desconocido" }
            val durationMs = parseDuration(textOf(renderer.optJSONObject("lengthText")))
            val publishedText = findNamedObject(renderer, "publishedTimeText")?.let(::textOf).orEmpty()
            val year = Regex("\\b(19|20)\\d{2}\\b").find(publishedText)?.value?.toIntOrNull()
            YouTubePlaylistItem(videoId, title, artist, durationMs, album, year)
        }.distinctBy { it.videoId }
        val continuation = findContinuation(json)
        return YouTubePlaylistPage(title, items, continuation)
    }

    private fun String.removeAlbumPrefix(): String =
        replace(Regex("(?i)^\\s*(?:album|álbum)\\s*[:·–—-]\\s*"), "").trim()

    private fun collectVideoRenderers(value: Any?, output: MutableList<JSONObject>) {
        when (value) {
            is JSONObject -> {
                val renderer = value.optJSONObject("playlistVideoRenderer")
                if (renderer != null) output += renderer
                value.optJSONObject("lockupViewModel")?.let(::lockupVideoRenderer)?.let { output.add(it) }
                val keys = value.keys()
                while (keys.hasNext()) collectVideoRenderers(value.opt(keys.next()), output)
            }
            is JSONArray -> for (index in 0 until value.length()) collectVideoRenderers(value.opt(index), output)
        }
    }

    private fun findNamedObject(value: Any?, key: String): JSONObject? = when (value) {
        is JSONObject -> {
            value.optJSONObject(key) ?: run {
                val keys = value.keys()
                var found: JSONObject? = null
                while (keys.hasNext() && found == null) found = findNamedObject(value.opt(keys.next()), key)
                found
            }
        }
        is JSONArray -> (0 until value.length()).firstNotNullOfOrNull { findNamedObject(value.opt(it), key) }
        else -> null
    }

    private fun findContinuation(value: Any?): String? = when (value) {
        is JSONObject -> {
            val item = value.optJSONObject("continuationItemRenderer")
                ?: value.optJSONObject("continuationItemViewModel")
            val token = item?.optJSONObject("continuationEndpoint")
                ?.optJSONObject("continuationCommand")?.optString("token")
                ?: item?.optJSONObject("continuationCommand")?.optString("token")
                ?: item?.optJSONObject("continuationCommand")?.optJSONObject("innertubeCommand")
                    ?.optJSONObject("continuationCommand")?.optString("token")
            token?.takeIf { it.isNotBlank() } ?: run {
                val keys = value.keys()
                var found: String? = null
                while (keys.hasNext() && found == null) found = findContinuation(value.opt(keys.next()))
                found
            }
        }
        is JSONArray -> (0 until value.length()).firstNotNullOfOrNull { findContinuation(value.opt(it)) }
        else -> null
    }

    private fun textOf(value: JSONObject?): String {
        if (value == null) return ""
        value.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        value.optString("content").takeIf { it.isNotBlank() }?.let { return it }
        return value.optJSONArray("runs")?.let { runs ->
            (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }
        }.orEmpty()
    }

    private fun lockupVideoRenderer(lockup: JSONObject): JSONObject? {
        val videoId = lockup.optString("contentId").takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) } ?: return null
        val contentType = lockup.optString("contentType")
        if (contentType.isNotBlank() && contentType !in setOf("LOCKUP_CONTENT_TYPE_VIDEO", "LOCKUP_CONTENT_TYPE_SHORTS")) return null
        val metadata = lockup.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
        val title = textOf(metadata?.optJSONObject("title")).takeIf { it.isNotBlank() } ?: return null
        val rows = metadata?.optJSONObject("metadata")?.optJSONObject("contentMetadataViewModel")?.optJSONArray("metadataRows")
        val byline = rows?.let { rowArray ->
            (0 until rowArray.length()).asSequence()
                .mapNotNull { rowArray.optJSONObject(it)?.optJSONArray("metadataParts") }
                .flatMap { parts -> (0 until parts.length()).asSequence().mapNotNull { parts.optJSONObject(it)?.optJSONObject("text") } }
                .map(::textOf)
                .firstOrNull { it.isNotBlank() }
        }.orEmpty()
        val badgeTexts = ArrayList<String>()
        collectBadgeTexts(lockup.optJSONObject("contentImage")?.optJSONObject("thumbnailViewModel")?.optJSONArray("overlays"), badgeTexts)
        val duration = badgeTexts.firstOrNull { it.matches(Regex("\\d{1,2}:\\d{2}(?::\\d{2})?")) }.orEmpty()
        return JSONObject()
            .put("videoId", videoId)
            .put("title", JSONObject().put("simpleText", title))
            .put("shortBylineText", JSONObject().put("simpleText", byline))
            .put("lengthText", JSONObject().put("simpleText", duration))
    }

    private fun collectBadgeTexts(value: Any?, output: MutableList<String>) {
        when (value) {
            is JSONObject -> {
                value.optJSONObject("thumbnailBadgeViewModel")?.let { badge ->
                    textOf(badge.optJSONObject("text")).takeIf { it.isNotBlank() }?.let(output::add)
                }
                val keys = value.keys()
                while (keys.hasNext()) collectBadgeTexts(value.opt(keys.next()), output)
            }
            is JSONArray -> for (index in 0 until value.length()) collectBadgeTexts(value.opt(index), output)
        }
    }

    private fun parseDuration(value: String): Long {
        val parts = value.split(':').mapNotNull(String::toLongOrNull)
        if (parts.size !in 2..3) return 0L
        val seconds = if (parts.size == 3) parts[0] * 3600 + parts[1] * 60 + parts[2] else parts[0] * 60 + parts[1]
        return seconds * 1000L
    }

    private fun extractInitialData(html: String): JSONObject {
        val marker = Regex("(?:var\\s+)?ytInitialData\\s*=\\s*").find(html)
            ?: error("YouTube no devolvió los datos de la playlist")
        val start = html.indexOf('{', marker.range.last + 1)
        check(start >= 0) { "Los datos de la playlist están vacíos" }
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until html.length) {
            val char = html[index]
            if (inString) {
                if (escaped) escaped = false
                else if (char == '\\') escaped = true
                else if (char == '"') inString = false
            } else {
                when (char) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> if (--depth == 0) return JSONObject(html.substring(start, index + 1))
                }
            }
        }
        error("YouTube devolvió datos de playlist incompletos")
    }

    private companion object {
        const val MAX_PAGES = 100
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
