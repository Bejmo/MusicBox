package com.musicbox.app.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.musicbox.app.player.sabr.integration.SabrDownloadEngine
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class DirectAudioDownloader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    suspend fun download(audio: ResolvedYouTubeAudio, directory: File): File = withContext(Dispatchers.IO) {
        directory.mkdirs()
        val target = File(directory, "${audio.videoId}.m4a")
        val partial = File(directory, "${audio.videoId}.m4a.part")
        audio.sabr?.let { sabr ->
            val success = try {
                SabrDownloadEngine().download(
                streamingUrl = sabr.streamingUrl,
                videoId = audio.videoId,
                audioItag = sabr.itag,
                audioLmt = sabr.lastModified,
                videoItag = 0,
                videoLmt = 0,
                audioXtags = sabr.xtags,
                audioTrackId = sabr.audioTrackId,
                poToken = sabr.poToken,
                visitorId = sabr.visitorId,
                ustreamerConfig = sabr.ustreamerConfig,
                clientVersion = sabr.clientVersion,
                cpn = sabr.cpn,
                durationMs = audio.durationMs,
                videoOutputPath = File(directory, "${audio.videoId}.video-unused").absolutePath,
                audioOutputPath = partial.absolutePath,
                audioOnly = true,
                )
            } catch (error: Exception) {
                partial.delete()
                throw error
            }
            if (!success) partial.delete()
            check(success && partial.length() > 0) { "YouTube no completó la descarga del stream SABR" }
            check(partial.renameTo(target)) { "No se pudo guardar el audio descargado" }
            return@withContext target
        }
        val directUrl = audio.audioUrl ?: error("No hay una URL directa para el audio")
        val request = Request.Builder().url(directUrl).build()
        val response = client.newCall(request).execute()
        try {
            check(response.isSuccessful) { "No se pudo descargar el audio (HTTP ${response.code})" }
            response.body.byteStream().use { input -> partial.outputStream().use(input::copyTo) }
            check(partial.length() > 0) { "YouTube devolvió un archivo vacío" }
            check(partial.renameTo(target)) { "No se pudo guardar el audio" }
            target
        } finally {
            response.close()
            if (partial.exists()) partial.delete()
        }
    }
}
