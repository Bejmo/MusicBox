package com.musicbox.app.download

/** A track shown in the Downloads screen until it finishes. */
data class DownloadQueueItem(
    val id: String,
    val title: String,
    val artist: String,
    val status: String = "En espera",
    val progress: Float? = null,
    val error: String? = null,
)
