package com.musicbox.app.download

import com.musicbox.app.youtube.AudioFormat
import com.musicbox.app.youtube.ResolvedYouTubeAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import com.musicbox.app.youtube.sabr.integration.SabrDownloadEngine
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class DirectAudioDownloader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private fun fileName(audio: ResolvedYouTubeAudio) = "${audio.videoId}.${AudioFormat.fromMimeType(audio.mimeType).extension}"

    /** What [download] writes to until the audio is complete. */
    fun partialFile(audio: ResolvedYouTubeAudio, directory: File) = File(directory, "${fileName(audio)}.part")

    /** Copies the audio from [cache] if it was played whole in the same format. Null if it is not there. */
    suspend fun copyFrom(cache: File, audio: ResolvedYouTubeAudio, directory: File): File? = withContext(Dispatchers.IO) {
        val cached = File(cache, fileName(audio)).takeIf { it.exists() } ?: return@withContext null
        directory.mkdirs()
        val partial = partialFile(audio, directory)
        try {
            cached.copyTo(partial, overwrite = true)
            File(directory, fileName(audio)).takeIf { partial.renameTo(it) }
        } catch (_: IOException) {
            null
        } finally {
            partial.delete()
        }
    }

    suspend fun download(
        audio: ResolvedYouTubeAudio,
        directory: File,
        onProgress: (downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        directory.mkdirs()
        val target = File(directory, fileName(audio))
        val partial = partialFile(audio, directory)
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
                cpn = sabr.cpn,
                durationMs = audio.durationMs,
                videoOutputPath = File(directory, "${audio.videoId}.video-unused").absolutePath,
                audioOutputPath = partial.absolutePath,
                audioOnly = true,
                onProgress = onProgress,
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
            val totalBytes = response.body.contentLength().takeIf { it > 0L } ?: 0L
            response.body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var downloaded = 0L
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        onProgress(downloaded, totalBytes)
                    }
                }
            }
            check(partial.length() > 0) { "YouTube devolvió un archivo vacío" }
            check(partial.renameTo(target)) { "No se pudo guardar el audio" }
            target
        } finally {
            response.close()
            if (partial.exists()) partial.delete()
        }
    }
}
