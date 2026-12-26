package com.musicbox.app.ui.search

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.youtube.YouTubeIds
import com.musicbox.app.youtube.YouTubePlaylistItem
import com.musicbox.app.youtube.YouTubeResult

/** The song, to play it without saving it. For a list, only something to draw its cover from. */
internal fun YouTubeResult.toStreamedTrack() = MusicTrack(
    id = id,
    title = title,
    artist = author,
    album = album,
    durationMs = durationMs(detail),
    filePath = "",
    artworkUri = coverUrl ?: YouTubeIds.thumbnailUrl(id),
)

internal fun YouTubePlaylistItem.toStreamedTrack() = MusicTrack(
    id = videoId,
    title = title,
    artist = artist,
    album = album.orEmpty(),
    durationMs = durationMs,
    filePath = "",
    artworkUri = YouTubeIds.thumbnailUrl(videoId),
    year = year,
)

/** Milliseconds of a text like "5:04" or "1:02:03"; 0 if it is something else. */
internal fun durationMs(text: String): Long {
    val parts = text.split(':').map { it.toLongOrNull() ?: return 0L }
    return if (parts.size < 2) 0L else parts.fold(0L) { total, part -> total * 60 + part } * 1_000L
}
