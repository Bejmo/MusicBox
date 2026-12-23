package com.musicbox.app.youtube

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Parsing of YouTube identifiers and links. Pure functions, no network. */
object YouTubeIds {
    private val videoId = Regex("[A-Za-z0-9_-]{11}")
    private val videoLink = Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?.*v=|shorts/|embed/))([A-Za-z0-9_-]{11})")
    private val playlistIdPattern = Regex("[A-Za-z0-9_-]{10,80}")
    private val playlistPrefixes = listOf("PL", "UU", "LL", "FL", "RD", "OLAK", "MPREb_")

    fun isVideoId(value: String): Boolean = videoId.matches(value)

    /** Accepts a bare video ID or a watch, shorts, embed or youtu.be link. */
    fun extractVideoId(input: String): String? {
        val value = input.trim()
        if (isVideoId(value)) return value
        return videoLink.find(value)?.groupValues?.get(1)
    }

    /** Accepts a bare playlist ID or any link with a `list=` parameter. */
    fun extractPlaylistId(input: String): String? {
        val raw = input.trim()
        if (isVideoId(raw)) return null
        if (playlistIdPattern.matches(raw) && playlistPrefixes.any { raw.startsWith(it) }) return raw
        val query = raw.substringAfter('?', "").substringBefore('#')
        return query.split('&').firstNotNullOfOrNull { part ->
            if (!part.startsWith("list=")) return@firstNotNullOfOrNull null
            runCatching { URLDecoder.decode(part.substringAfter('='), StandardCharsets.UTF_8.name()) }.getOrNull()
        }?.takeIf { playlistIdPattern.matches(it) }
    }

    fun thumbnailUrl(videoId: String): String = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
}
