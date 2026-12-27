package com.musicbox.app.data

/** What the user has in the library, to back it up and to put it back. */
data class LibraryContent(
    val tracks: List<MusicTrack>,
    /** In order. */
    val playlists: List<MusicPlaylist>,
    /** Of every playlist. */
    val entries: List<PlaylistEntry>,
    /** Only of the tracks with an offset of their own, by ID. */
    val lyricsOffsets: Map<String, Long>,
    val plays: List<TrackPlay>,
    val matches: List<SongMatch> = emptyList(),
)

/** The offset of the lyrics of one track. */
data class LyricsOffset(val trackId: String, val offsetMs: Long)
