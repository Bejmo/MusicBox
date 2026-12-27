package com.musicbox.app.youtube

/** Container the audio is saved in, exactly as YouTube serves it (no transcoding). */
enum class AudioFormat(val mimeType: String, val extension: String) {
    M4A("audio/mp4", "m4a"),
    OPUS("audio/webm", "webm");

    /** Whether a player response format, such as `audio/webm; codecs="opus"`, is of this kind. */
    fun matches(formatMimeType: String): Boolean =
        formatMimeType.startsWith(mimeType) && (this != OPUS || "opus" in formatMimeType)

    companion object {
        fun fromMimeType(mimeType: String): AudioFormat = if (mimeType.startsWith(OPUS.mimeType)) OPUS else M4A
    }
}

/** What is downloaded. SAVER takes about 45 % less space than NORMAL. */
enum class AudioQuality(val format: AudioFormat) { NORMAL(AudioFormat.M4A), SAVER(AudioFormat.OPUS) }

/** Between the Opus of about 70 kbps and the one of about 140, which takes as much as the M4A. */
private const val MAX_SAVER_BITRATE = 100_000

/** The best of [candidates], or for SAVER the best of the light Opus ones. Without Opus, the best M4A is taken. */
internal fun <T : Any> chooseAudio(candidates: List<T>, quality: AudioQuality, mimeType: (T) -> String, bitrate: (T) -> Int): T? {
    if (quality == AudioQuality.NORMAL || candidates.none { AudioFormat.OPUS.matches(mimeType(it)) }) return candidates.maxByOrNull(bitrate)
    return candidates.filter { bitrate(it) <= MAX_SAVER_BITRATE }.maxByOrNull(bitrate) ?: candidates.minByOrNull(bitrate)
}

/** The formats of the [preferred] kind, or the M4A ones when the video offers none. */
internal fun <T> audioCandidates(formats: List<T>, preferred: AudioFormat, mimeType: (T) -> String): List<T> =
    formats.filter { preferred.matches(mimeType(it)) }
        .ifEmpty { formats.filter { AudioFormat.M4A.matches(mimeType(it)) } }
