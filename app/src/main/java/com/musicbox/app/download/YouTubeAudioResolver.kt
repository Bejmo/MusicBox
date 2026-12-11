package com.musicbox.app.download

import android.content.Context
import com.musicbox.app.download.attestation.PagePoToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ResolvedYouTubeAudio(
    val videoId: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val audioUrl: String,
    val mimeType: String,
)

class YouTubeAudioResolver(private val appContext: Context) {
    private val pagePoToken = PagePoToken(appContext.applicationContext)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun resolve(input: String): ResolvedYouTubeAudio {
        val videoId = extractVideoId(input) ?: error("Pega un enlace de vídeo válido de YouTube")
        val attestation = pagePoToken.mint(videoId)
        return withContext(Dispatchers.IO) {
        val clientContext = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", attestation.clientVersion)
            .put("hl", "es")
            .put("gl", "ES")
            .put("visitorData", attestation.visitorData)
        val requestContext = JSONObject().put("client", clientContext)
        val body = JSONObject()
            .put("videoId", videoId)
            .put("context", requestContext)
            .put("serviceIntegrityDimensions", JSONObject().put("poToken", attestation.token))
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("Origin", "https://www.youtube.com")
            .header("X-Goog-Visitor-Id", attestation.visitorData)
            .header("User-Agent", com.musicbox.app.download.attestation.PoTokenWebView.webViewUserAgent(appContext))
            .post(body)
            .build()
        val response = client.newCall(request).execute()
        response.use {
            check(it.isSuccessful) { "YouTube respondió con HTTP ${it.code}" }
            val root = JSONObject(it.body.string())
            val status = root.optJSONObject("playabilityStatus")?.optString("status")
            check(status == "OK") {
                root.optJSONObject("playabilityStatus")?.optString("reason") ?: "YouTube no permite reproducir este vídeo"
            }
            val details = root.getJSONObject("videoDetails")
            val formats = root.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
                ?: error("YouTube no devolvió formatos de audio para este vídeo")
            val chosen = (0 until formats.length())
                .map { formats.getJSONObject(it) }
                .filter { it.optString("mimeType").startsWith("audio/mp4") && it.has("url") }
                .maxByOrNull { it.optInt("bitrate") }
                ?: error("No se encontró un stream AAC directo disponible para este vídeo")
            ResolvedYouTubeAudio(
                videoId = videoId,
                title = details.optString("title", "YouTube audio"),
                artist = details.optString("author", "Unknown artist"),
                durationMs = details.optString("lengthSeconds").toLongOrNull()?.times(1000L) ?: 0L,
                audioUrl = chosen.getString("url"),
                mimeType = chosen.optString("mimeType").substringBefore(';'),
            )
        }
        }
    }

    private fun extractVideoId(input: String): String? {
        val value = input.trim()
        if (value.matches(Regex("[A-Za-z0-9_-]{11}"))) return value
        val match = Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?.*v=|shorts/|embed/))([A-Za-z0-9_-]{11})")
            .find(value) ?: return null
        return match.groupValues[1]
    }
}
