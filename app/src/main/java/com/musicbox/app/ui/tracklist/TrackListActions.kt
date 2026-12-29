package com.musicbox.app.ui.tracklist

import com.musicbox.app.data.MissingTrack
import com.musicbox.app.data.MusicTrack

internal enum class TrackListMode { LIBRARY, FAVORITES, LOCAL_PLAYLIST, SYNCED_PLAYLIST, COLLECTION }

/** What a track list can ask for. Actions a mode does not offer keep their empty default. */
internal data class TrackListActions(
    val play: (MusicTrack) -> Unit,
    val playNext: (MusicTrack) -> Unit,
    val enqueue: (MusicTrack) -> Unit,
    val edit: (MusicTrack) -> Unit,
    val toggleFavorite: (MusicTrack) -> Unit,
    /** By name, as a song may have several. */
    val openArtist: (String) -> Unit,
    val openAlbum: (MusicTrack) -> Unit,
    /** Deletes one song, asking first. */
    val confirmDelete: (MusicTrack) -> Unit,
    /** Asks for the name of a playlist that starts with these songs. */
    val addToNewPlaylist: (List<MusicTrack>) -> Unit,
    val delete: (List<MusicTrack>) -> Unit,
    val addToPlaylist: (List<MusicTrack>, playlistId: String) -> Unit,
    /** Turns shuffle on and starts with this track. */
    val shufflePlay: (MusicTrack) -> Unit,
    val importAudio: () -> Unit = {},
    val addTracks: () -> Unit = {},
    val refreshPlaylist: () -> Unit = {},
    val refreshMetadata: () -> Unit = {},
    val refreshMessageShown: () -> Unit = {},
    /** Turns a YouTube playlist into a local one, asking first. */
    val unlinkPlaylist: () -> Unit = {},
    /** Saves the names of its songs in a file. */
    val exportPlaylist: () -> Unit = {},
    val changeCover: () -> Unit = {},
    val renamePlaylist: () -> Unit = {},
    val deletePlaylist: () -> Unit = {},
    /** Moves a song, or one that is missing, by its ID. */
    val moveEntry: (entryId: String, steps: Int) -> Unit = { _, _ -> },
    val removeFromPlaylist: (List<MusicTrack>) -> Unit = {},
    /** Looks for a song of the playlist that is not in the library. */
    val findMissing: (MissingTrack) -> Unit = {},
    val removeMissing: (MissingTrack) -> Unit = {},
    val cancelDownload: (requestId: String) -> Unit = {},
)

/** The options of a song. [notify] tells what was done, as the panel closes. */
internal fun TrackListActions.menuActions(
    track: MusicTrack,
    notify: (String) -> Unit,
    removeFromPlaylist: (() -> Unit)? = null,
    select: (() -> Unit)? = null,
) = TrackMenuActions(
    playNext = {
        playNext(track)
        notify("Sonará a continuación")
    },
    enqueue = {
        enqueue(track)
        notify("Añadida a la cola")
    },
    toggleFavorite = { toggleFavorite(track) },
    addToPlaylist = { playlist ->
        addToPlaylist(listOf(track), playlist.id)
        notify("Añadida a ${playlist.name}")
    },
    addToNewPlaylist = { addToNewPlaylist(listOf(track)) },
    openArtist = openArtist,
    openAlbum = if (track.album.isBlank()) null else ({ openAlbum(track) }),
    edit = { edit(track) },
    delete = { confirmDelete(track) },
    removeFromPlaylist = removeFromPlaylist,
    select = select,
)
