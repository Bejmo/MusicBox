package com.musicbox.app.ui.search

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.youtube.YouTubeIds
import com.musicbox.app.youtube.YouTubePlaylistItem
import com.musicbox.app.youtube.YouTubeResult
import com.musicbox.app.youtube.durationMs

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
