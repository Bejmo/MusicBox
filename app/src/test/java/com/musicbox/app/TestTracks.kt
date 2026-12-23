package com.musicbox.app

import com.musicbox.app.data.MusicTrack

fun track(
    id: String,
    title: String = id,
    artist: String = "",
    album: String = "",
    year: Int? = null,
    durationMs: Long = 0L,
    addedAt: Long = 0L,
) = MusicTrack(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    filePath = "/music/$id",
    artworkUri = null,
    addedAt = addedAt,
    year = year,
)
