package com.musicbox.app.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
        val request = Request.Builder().url(audio.audioUrl).build()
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
