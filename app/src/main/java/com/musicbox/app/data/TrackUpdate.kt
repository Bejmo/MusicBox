package com.musicbox.app.data

/** Metadata read from YouTube for a stored track. Null keeps the current value. */
data class TrackUpdate(
    val trackId: String,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long? = null,
    val year: Int? = null,
    val artworkUri: String? = null,
) {
    fun applyTo(track: MusicTrack): MusicTrack = track.copy(
        title = title ?: track.title,
        artist = artist ?: track.artist,
        album = album ?: track.album,
        durationMs = durationMs ?: track.durationMs,
        year = year ?: track.year,
        artworkUri = artworkUri ?: track.artworkUri,
    )
}
