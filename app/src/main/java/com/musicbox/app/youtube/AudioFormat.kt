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

/** The formats of the [preferred] kind, or the M4A ones when the video offers none. */
internal fun <T> audioCandidates(formats: List<T>, preferred: AudioFormat, mimeType: (T) -> String): List<T> =
    formats.filter { preferred.matches(mimeType(it)) }
        .ifEmpty { formats.filter { AudioFormat.M4A.matches(mimeType(it)) } }
