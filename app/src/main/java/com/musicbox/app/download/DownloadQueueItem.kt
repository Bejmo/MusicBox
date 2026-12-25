package com.musicbox.app.download

/** A track of a [DownloadRequest], shown in the Downloads screen until it finishes. */
data class DownloadQueueItem(
    val id: String,
    val title: String,
    val artist: String,
    val status: String = WAITING_STATUS,
    val progress: Float? = null,
    val error: String? = null,
    /** YouTube does not offer the video: trying again would not help. */
    val unavailable: Boolean = false,
) {
    val canRetry: Boolean get() = error != null && !unavailable

    companion object {
        const val WAITING_STATUS = "En espera"
    }
}
