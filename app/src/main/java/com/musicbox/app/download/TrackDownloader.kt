package com.musicbox.app.download

import com.musicbox.app.youtube.AudioFormat
import com.musicbox.app.youtube.ResolvedYouTubeAudio
import com.musicbox.app.youtube.YouTubeAudioResolver
import java.io.File

/** Turns a video into an audio file: resolve, download, and one retry if attestation is rejected. One track at a time. */
class TrackDownloader(
    private val resolver: YouTubeAudioResolver,
    private val downloader: DirectAudioDownloader,
    private val musicDirectory: File,
    private val preferredFormat: () -> AudioFormat,
) {
    private val attestationRetry = AttestationRetry()

    data class Result(val audio: ResolvedYouTubeAudio, val file: File)

    /**
     * @param input video ID or link.
     * @param format overrides the preferred format.
     * @param onResolved called once, before the first download attempt.
     * @param onRetry called before retrying with a fresh attestation.
     */
    suspend fun download(
        input: String,
        format: AudioFormat? = null,
        onResolved: (ResolvedYouTubeAudio) -> Unit = {},
        onRetry: () -> Unit = {},
        onProgress: (videoId: String, downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit = { _, _, _ -> },
    ): Result {
        val wanted = format ?: preferredFormat()
        var audio = attestationRetry.run { fresh ->
            if (fresh) onRetry()
            resolver.resolve(input, wanted, freshAttestation = fresh)
        }
        onResolved(audio)
        suspend fun fetch() = downloader.download(audio, musicDirectory) { downloaded, total ->
            onProgress(audio.videoId, downloaded, total)
        }
        val file = try {
            fetch()
        } catch (error: Exception) {
            if (error.message?.contains(ATTESTATION_REJECTED) != true) throw error
            onRetry()
            audio = resolver.resolve(input, wanted, freshAttestation = true)
            fetch()
        }
        return Result(audio, file)
    }

    private companion object {
        /** Start of the message thrown by the SABR stream controller. */
        const val ATTESTATION_REJECTED = "YouTube no confirmó la atestación del stream"
    }
}
