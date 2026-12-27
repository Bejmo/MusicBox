package com.musicbox.app.youtube

import android.content.Context
import android.util.Log
import com.musicbox.app.youtube.attestation.PagePoToken
import com.musicbox.app.youtube.sabr.core.SabrCpn
import com.musicbox.app.youtube.sabr.core.SabrBase64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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
    val audioUrl: String?,
    val mimeType: String,
    val sabr: SabrAudioRequest? = null,
    val album: String? = null,
    val year: Int? = null,
)

data class SabrAudioRequest(
    val streamingUrl: String,
    val itag: Int,
    val lastModified: Long,
    val xtags: String,
    val audioTrackId: String,
    val ustreamerConfig: ByteArray,
    val poToken: String,
    val visitorId: String,
    val cpn: String,
)

/** YouTube does not offer this video, whoever asks and however many times. */
class VideoUnavailableException(message: String) : IllegalStateException(message)

/** YouTube refuses whatever is asked, so going on with other videos is useless. */
open class DownloadsRefusedException(message: String) : IllegalStateException(message)

/** YouTube takes the device for a bot: it refuses every video for a while, and insisting may make it longer. */
class BotCheckException : DownloadsRefusedException("YouTube ha bloqueado las descargas por un tiempo")

/** YouTube does not accept the attestation sent with the request. A fresh one may work. */
class AttestationRejectedException : IllegalStateException("YouTube ha rechazado la descarga")

class YouTubeAudioResolver(private val appContext: Context) {
    private val pagePoToken = PagePoToken(appContext.applicationContext)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** Gets ready what is slow and shared by every video, without asking for any. [videoId] is one likely to be played. */
    suspend fun prepare(videoId: String) = coroutineScope {
        launch { YouTubeNParameter.prepare() }
        try {
            pagePoToken.mint(videoId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not get the attestation ready: ${error.message}")
        }
    }

    suspend fun resolve(
        input: String,
        preferredFormat: AudioFormat,
        quality: AudioQuality = AudioQuality.NORMAL,
        freshAttestation: Boolean = false,
    ): ResolvedYouTubeAudio {
        val videoId = YouTubeIds.extractVideoId(input) ?: error("Pega un enlace de vídeo válido de YouTube")
        val cpn = SabrCpn.generate()
        val attestation = pagePoToken.mint(videoId, fresh = freshAttestation)
        return withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val clientContext = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", attestation.clientVersion)
            .put("hl", "en")
            .put("gl", "US")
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
            .put("cpn", cpn)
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
            if (status != "OK") {
                if (isBotCheck(status, reason)) throw BotCheckException()
                if (isAttestationRejected(status, reason)) throw AttestationRejectedException()
                val unavailable = isVideoUnavailable(status, reason)
                val message = when {
                    unavailable && status == LOGIN_REQUIRED -> "YouTube exige iniciar sesión para esta canción"
                    else -> reason.ifBlank { "YouTube no permite reproducir este vídeo (status=$status, errorCode=$errorCode)" }
                }
                if (unavailable) throw VideoUnavailableException(message)
                error(message)
            }
            val details = root.getJSONObject("videoDetails")
            val metadata = extractMusicMetadata(root, details)
            val artist = details.optString("author", "Unknown artist").removeSuffix(" - Topic")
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
            val candidates = audioCandidates(formatObjects, preferredFormat) { it.optString("mimeType") }
            fun choose(formats: List<JSONObject>) =
                chooseAudio(formats, quality, { it.optString("mimeType") }) { it.optInt("averageBitrate", it.optInt("bitrate")) }
            val chosen = choose(candidates.filter { it.has("url") })
            if (chosen != null) {
                return@withContext ResolvedYouTubeAudio(
                    videoId = videoId,
                    title = details.optString("title", "YouTube audio"),
                    artist = artist,
                    durationMs = details.optString("lengthSeconds").toLongOrNull()?.times(1000L) ?: 0L,
                    audioUrl = chosen.getString("url"),
                    mimeType = chosen.optString("mimeType").substringBefore(';'),
                    album = metadata.first,
                    year = metadata.second,
                )
            }

            val rawSabrUrl = streamingData.optString("serverAbrStreamingUrl").takeIf { it.isNotBlank() }
                ?: error("YouTube no entregó una URL directa ni un endpoint SABR")
            val sabrUrl = YouTubeNParameter.transformUrl(rawSabrUrl)
            val audioFormat = choose(candidates)
                ?: error("El stream SABR no ofrece una pista AAC/M4A")
            check(audioFormat.optInt("itag") > 0) { "YouTube no indicó el identificador de la pista de audio de SABR" }
            val encodedUstreamerConfig = root.optJSONObject("playerConfig")
                ?.optJSONObject("mediaCommonConfig")
                ?.optJSONObject("mediaUstreamerRequestConfig")
                ?.optString("videoPlaybackUstreamerConfig")
                .orEmpty()
            check(encodedUstreamerConfig.isNotBlank()) { "YouTube no devolvió la configuración necesaria para SABR" }
            val ustreamerConfig = SabrBase64.decode(encodedUstreamerConfig)
                ?: error("YouTube devolvió una configuración SABR con Base64 no válido")
            check(ustreamerConfig.isNotEmpty()) { "La configuración SABR de YouTube no es válida" }
            val audioTrackId = audioFormat.optJSONObject("audioTrack")?.optString("id").orEmpty()
            ResolvedYouTubeAudio(
                videoId = videoId,
                title = details.optString("title", "YouTube audio"),
                artist = artist,
                durationMs = details.optString("lengthSeconds").toLongOrNull()?.times(1000L) ?: 0L,
                audioUrl = null,
                mimeType = audioFormat.optString("mimeType").substringBefore(';'),
                sabr = SabrAudioRequest(
                    streamingUrl = sabrUrl,
                    itag = audioFormat.optInt("itag"),
                    lastModified = audioFormat.optString("lastModified").toLongOrNull() ?: 0L,
                    xtags = audioFormat.optString("xtags"),
                    audioTrackId = audioTrackId,
                    ustreamerConfig = ustreamerConfig,
                    poToken = attestation.token,
                    visitorId = attestation.visitorData,
                    cpn = cpn,
                ),
                album = metadata.first,
                year = metadata.second,
            )
        }
        }
    }

    private companion object {
        const val TAG = "YouTubeAudioResolver"
        const val WEB_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    }
}

private const val LOGIN_REQUIRED = "LOGIN_REQUIRED"

/** Whether YouTube refuses the device, not the video. The request asks for the answers in English. */
internal fun isBotCheck(status: String?, reason: String): Boolean =
    status == LOGIN_REQUIRED && reason.contains("not a bot", ignoreCase = true)

/** Whether YouTube refuses the attestation of the request, not the video. */
internal fun isAttestationRejected(status: String?, reason: String): Boolean =
    status == "UNPLAYABLE" && reason.contains("reloaded", ignoreCase = true)

/** Tells a video this app can never play from a refusal that another attempt may not get. */
internal fun isVideoUnavailable(status: String?, reason: String): Boolean = when (status) {
    "ERROR" -> true
    "UNPLAYABLE" -> !isAttestationRejected(status, reason)
    // The bot check is about the session, not the video.
    LOGIN_REQUIRED -> !isBotCheck(status, reason)
    else -> false
}

internal fun extractMusicMetadata(root: JSONObject, details: JSONObject): Pair<String?, Int?> {
    val microformat = root.optJSONObject("microformat")?.optJSONObject("playerMicroformatRenderer")
    val description = details.optString("shortDescription")
    val album = Regex("(?im)^\\s*(?:album|álbum)\\s*[:：-]\\s*(.+?)\\s*$")
        .find(description)?.groupValues?.getOrNull(1)?.trim()?.takeIf(String::isNotBlank)
        // Pistas autogeneradas (canales "Topic"): el álbum es el párrafo que sigue a "Título · Artista".
        ?: Regex("^Provided to YouTube by [^\\n]+\\n\\n[^\\n]+·[^\\n]+\\n\\n([^\\n]+)")
            .find(description)?.groupValues?.getOrNull(1)?.trim()?.takeIf(String::isNotBlank)
    val yearText = sequenceOf(
        microformat?.optString("uploadDate").orEmpty(),
        microformat?.optString("publishDate").orEmpty(),
        description,
    ).firstNotNullOfOrNull { text -> Regex("\\b(19|20)\\d{2}\\b").find(text)?.value }
    return album to yearText?.toIntOrNull()
}
