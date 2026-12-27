package com.musicbox.app.download

import com.musicbox.app.youtube.AudioFormat
import com.musicbox.app.youtube.AudioQuality
import com.musicbox.app.youtube.ResolvedYouTubeAudio
import com.musicbox.app.youtube.YouTubeAudioResolver
import com.musicbox.app.youtube.YouTubeIds
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Turns a video into an audio file: resolve, download, and one retry if attestation is rejected. One track at a time. */
class TrackDownloader(
    private val resolver: YouTubeAudioResolver,
    private val downloader: DirectAudioDownloader,
    private val musicDirectory: File,
    /** The one of the songs played from YouTube, which may already have the audio. */
    private val played: TrackDownloader? = null,
    private val quality: () -> AudioQuality = { AudioQuality.NORMAL },
) {
    private val attestationRetry = AttestationRetry()

    /** What is known of the songs downloaded since the app started, by ID. */
    private val resolved = ConcurrentHashMap<String, ResolvedYouTubeAudio>()

    data class Result(val audio: ResolvedYouTubeAudio, val file: File)

    /** Where the audio is written until it is complete. */
    fun partialFile(audio: ResolvedYouTubeAudio): File = downloader.partialFile(audio, musicDirectory)

    /**
     * @param input video ID or link.
     * @param format to keep the one of a song already saved. Null for the one of the quality chosen in the settings.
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
        val wanted = quality()
        val wantedFormat = format ?: wanted.format
        played?.resolved?.get(YouTubeIds.extractVideoId(input).orEmpty())?.takeIf { AudioFormat.fromMimeType(it.mimeType) == wantedFormat }?.let { audio ->
            copyPlayed(audio)?.let { file ->
                onResolved(audio)
                return Result(audio, file)
            }
        }
        var audio = attestationRetry.run { fresh ->
            if (fresh) onRetry()
            resolver.resolve(input, wantedFormat, wanted, freshAttestation = fresh)
        }
        onResolved(audio)
        // Played before the app was restarted.
        copyPlayed(audio)?.let { return Result(audio, it) }
        suspend fun fetch() = downloader.download(audio, musicDirectory) { downloaded, total ->
            onProgress(audio.videoId, downloaded, total)
        }
        val file = try {
            fetch()
        } catch (error: Exception) {
            if (error.message?.contains(ATTESTATION_REJECTED) != true) throw error
            onRetry()
            audio = resolver.resolve(input, wantedFormat, wanted, freshAttestation = true)
            fetch()
        }
        resolved[audio.videoId] = audio
        return Result(audio, file)
    }

    private suspend fun copyPlayed(audio: ResolvedYouTubeAudio): File? =
        played?.let { downloader.copyFrom(it.musicDirectory, audio, musicDirectory) }

    private companion object {
        /** Start of the message thrown by the SABR stream controller. */
        const val ATTESTATION_REJECTED = "YouTube no confirmó la atestación del stream"
    }
}
