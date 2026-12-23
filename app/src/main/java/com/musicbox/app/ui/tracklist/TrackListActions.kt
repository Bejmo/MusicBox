package com.musicbox.app.ui.tracklist

import com.musicbox.app.data.MusicTrack

internal enum class TrackListMode { LIBRARY, FAVORITES, LOCAL_PLAYLIST, YOUTUBE_PLAYLIST }

/** What a track list can ask for. Actions a mode does not offer keep their empty default. */
internal data class TrackListActions(
    val play: (MusicTrack) -> Unit,
    val playNext: (MusicTrack) -> Unit,
    val enqueue: (MusicTrack) -> Unit,
    val edit: (MusicTrack) -> Unit,
    val delete: (List<MusicTrack>) -> Unit,
    val addToPlaylist: (List<MusicTrack>, playlistId: String) -> Unit,
    /** Turns shuffle on and starts with this track. */
    val shufflePlay: (MusicTrack) -> Unit,
    val importAudio: () -> Unit = {},
    val addTracks: () -> Unit = {},
    val refreshPlaylist: () -> Unit = {},
    val refreshMetadata: () -> Unit = {},
    val refreshMessageShown: () -> Unit = {},
    val renamePlaylist: () -> Unit = {},
    val deletePlaylist: () -> Unit = {},
    val moveTrack: (MusicTrack, steps: Int) -> Unit = { _, _ -> },
    val removeFromPlaylist: (List<MusicTrack>) -> Unit = {},
)
