package com.musicbox.app.share

import com.musicbox.app.youtube.YouTubeIds

/** What a text shared from YouTube links to: a video, a playlist, or a video opened inside a playlist. */
internal data class SharedLink(val videoId: String?, val playlistId: String?) {
    val videoUrl: String? get() = videoId?.let { "https://www.youtube.com/watch?v=$it" }
    val playlistUrl: String? get() = playlistId?.let { "https://www.youtube.com/playlist?list=$it" }

    companion object {
        private val youTubeLink = Regex("https?://(?:[\\w-]+\\.)*(?:youtube\\.com|youtu\\.be)/\\S+", RegexOption.IGNORE_CASE)

        /** The first YouTube link in [text], which may have more around it. Null when there is none. */
        fun parse(text: String): SharedLink? {
            val url = youTubeLink.find(text)?.value ?: return null
            return SharedLink(YouTubeIds.extractVideoId(url), YouTubeIds.extractPlaylistId(url))
                .takeIf { it.videoId != null || it.playlistId != null }
        }
    }
}
