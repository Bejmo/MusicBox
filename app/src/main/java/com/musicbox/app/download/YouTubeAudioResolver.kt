package com.musicbox.app.download

import android.content.Context
import android.util.Log
import com.musicbox.app.download.attestation.PagePoToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.time.ZoneId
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
        val zone = ZoneId.systemDefault()
        val clientContext = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", attestation.clientVersion)
            .put("hl", "es")
            .put("gl", "ES")
            .put("visitorData", attestation.visitorData)
            .put("originalUrl", "https://www.youtube.com")
            .put("platform", "DESKTOP")
            .put("timeZone", zone.id)
            .put("utcOffsetMinutes", zone.rules.getOffset(java.time.Instant.now()).totalSeconds / 60)
        val requestContext = JSONObject().put("client", clientContext)
        val signatureTimestamp = YouTubeSignatureTimestamp.get()
        val bodyJson = JSONObject()
            .put("videoId", videoId)
            .put("context", requestContext)
            .put("serviceIntegrityDimensions", JSONObject().put("poToken", attestation.token))
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
        if (signatureTimestamp != null) {
            bodyJson.put(
                "playbackContext",
                JSONObject().put(
                    "contentPlaybackContext",
                    JSONObject()
                        .put("signatureTimestamp", signatureTimestamp)
                        .put("referer", "https://www.youtube.com/watch?v=$videoId")
                        .put("vis", 0)
                        .put("splay", false)
                        .put("lactMilliseconds", "-1")
                        .put("html5Preference", "HTML5_PREF_WANTS"),
                ),
            )
        }
        val body = bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .header("X-Origin", "https://www.youtube.com")
            .header("X-Goog-Api-Format-Version", "1")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", attestation.clientVersion)
            .header("X-Goog-Visitor-Id", attestation.visitorData)
            .header("User-Agent", WEB_USER_AGENT)
            .post(body)
            .build()
        val response = client.newCall(request).execute()
        response.use {
            check(it.isSuccessful) { "YouTube respondió con HTTP ${it.code}" }
            val root = JSONObject(it.body.string())
            val playability = root.optJSONObject("playabilityStatus")
            val status = playability?.optString("status")
            val reason = playability?.optString("reason").orEmpty()
            val errorCode = playability?.optInt("errorCode")
            Log.i(TAG, "Player response video=$videoId status=$status errorCode=$errorCode reason=$reason")
            check(status == "OK") {
                reason.ifBlank { "YouTube no permite reproducir este vídeo (status=$status, errorCode=$errorCode)" }
            }
            val details = root.getJSONObject("videoDetails")
            val streamingData = root.optJSONObject("streamingData")
            val formats = streamingData?.optJSONArray("adaptiveFormats")
                ?: error("YouTube no devolvió formatos de audio para este vídeo")
            val formatObjects = (0 until formats.length()).map { formats.getJSONObject(it) }
            val formatSummary = formatObjects.take(20).joinToString { format ->
                "${format.optString("mimeType")}[url=${format.has("url")},cipher=${format.has("signatureCipher") || format.has("cipher")}]"
            }
            Log.i(
                TAG,
                "Player formats=${formats.length()} SABR=${streamingData.has("serverAbrStreamingUrl")} $formatSummary",
            )
            val chosen = formatObjects
                .filter { it.optString("mimeType").startsWith("audio/mp4") && it.has("url") }
                .maxByOrNull { it.optInt("bitrate") }
                ?: error("YouTube devolvió formatos, pero ninguno contiene una URL AAC directa (puede requerir descifrado o streaming SABR)")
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

    private companion object {
        const val TAG = "YouTubeAudioResolver"
        const val WEB_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    }
}
