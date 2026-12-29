package com.musicbox.app.share

import com.musicbox.app.spotify.SpotifyLinks
import com.musicbox.app.spotify.SpotifyList
import com.musicbox.app.youtube.YouTubeIds

/**
 * What a shared text links to: a video, a playlist, or a video opened inside a playlist, of YouTube; or a playlist or
 * album of Spotify.
 */
internal data class SharedLink(val videoId: String?, val playlistId: String?, val spotify: SpotifyList? = null) {
    val videoUrl: String? get() = videoId?.let { "https://www.youtube.com/watch?v=$it" }
    val playlistUrl: String? get() = spotify?.url ?: playlistId?.let { "https://www.youtube.com/playlist?list=$it" }

    companion object {
        private val youTubeLink = Regex("https?://(?:[\\w-]+\\.)*(?:youtube\\.com|youtu\\.be)/\\S+", RegexOption.IGNORE_CASE)

        /** The first link in [text] that can be added, which may have more around it. Null when there is none. */
        fun parse(text: String): SharedLink? {
            val url = youTubeLink.find(text)?.value
                ?: return SpotifyLinks.findList(text)?.let { SharedLink(null, null, it) }
            return SharedLink(YouTubeIds.extractVideoId(url), YouTubeIds.extractPlaylistId(url))
                .takeIf { it.videoId != null || it.playlistId != null }
        }
    }
}
