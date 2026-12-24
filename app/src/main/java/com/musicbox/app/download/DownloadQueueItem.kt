package com.musicbox.app.download

/** A track shown in the Downloads screen until it finishes. */
data class DownloadQueueItem(
    val id: String,
    val title: String,
    val artist: String,
    val status: String = "En espera",
    val progress: Float? = null,
    val error: String? = null,
    /** YouTube does not offer the video: trying again would not help. */
    val unavailable: Boolean = false,
    /** Link of the video or playlist it was queued from. */
    val sourceUrl: String = "",
) {
    val canRetry: Boolean get() = error != null && !unavailable
}
