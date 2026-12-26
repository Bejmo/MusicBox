package com.musicbox.app.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.download.DownloadState
import com.musicbox.app.download.RequestStatus
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.ui.components.EmptyState
import com.musicbox.app.ui.downloads.DownloadsActions
import com.musicbox.app.ui.downloads.DownloadsView
import com.musicbox.app.ui.navigation.Destination
import com.musicbox.app.ui.queue.QueueActions
import com.musicbox.app.ui.queue.QueueView
import com.musicbox.app.ui.settings.SettingsView
import com.musicbox.app.ui.settings.UpdateActions
import com.musicbox.app.ui.tracklist.TrackList
import com.musicbox.app.ui.tracklist.TrackListActions
import com.musicbox.app.ui.tracklist.TrackListMode

/** The content of one destination, without top bar or navigation. */
@Composable
internal fun ScreenContent(
    screen: Destination,
    viewModel: MusicBoxViewModel,
    state: MusicBoxUiState,
    playback: PlaybackState,
    downloads: DownloadState,
    queueActions: QueueActions,
    onImportAudio: () -> Unit,
    snackbarHostState: SnackbarHostState,
    footer: @Composable () -> Unit,
) {
    val player = viewModel.player
    val destination = state.navigation.destination
    val currentTrackId = playback.track?.id

    /** Actions common to the three list screens. */
    fun listActions(sourceType: String, playlistId: String? = null) = TrackListActions(
        play = { player.playNow(it, sourceType, playlistId) },
        // Played first: turning shuffle on then starts the cycle from this source.
        shufflePlay = {
            player.playNow(it, sourceType, playlistId)
            if (!player.state.value.shuffleEnabled) player.toggleShuffle()
        },
        playNext = { player.playNext(it, sourceType, playlistId) },
        enqueue = { player.enqueue(it, sourceType, playlistId) },
        edit = { viewModel.showDialog(AppDialog.EditTrack(it)) },
        delete = viewModel::deleteTracks,
        addToPlaylist = viewModel::addToPlaylist,
    )

    when (screen) {
        Destination.LIBRARY -> TrackList(
            title = "${state.tracks.size} canciones",
            mode = TrackListMode.LIBRARY,
            screenActive = destination == screen,
            tracks = state.tracks,
            currentTrackId = currentTrackId,
            isPlaying = playback.isPlaying,
            snackbarHostState = snackbarHostState,
            localPlaylists = state.localPlaylists,
            actions = listActions(PlaybackSource.LIBRARY).copy(importAudio = onImportAudio),
            bottomPlayer = footer,
        )
        Destination.FAVORITES -> TrackList(
            title = "${state.favorites.size} favoritas",
            mode = TrackListMode.FAVORITES,
            screenActive = destination == screen,
            tracks = state.favorites,
            currentTrackId = currentTrackId,
            isPlaying = playback.isPlaying,
            snackbarHostState = snackbarHostState,
            localPlaylists = state.localPlaylists,
            actions = listActions(PlaybackSource.FAVORITES),
            bottomPlayer = footer,
            emptyText = "Guarda canciones con el icono de marcador para verlas aquí",
        )
        Destination.PLAYLIST -> {
            val playlist = state.navigation.selectedPlaylist
            if (playlist == null) {
                EmptyState("Elige una playlist")
                return
            }
            val playlistTracks by remember(playlist.id) { viewModel.playlistTracks(playlist.id) }
                .collectAsState(initial = emptyList())
            val request = playlist.sourcePlaylistId?.let { downloads.queue[it] }?.takeIf { it.isActive }
            val refreshing = request?.status == RequestStatus.RUNNING
            // Keyed by playlist only: a refresh keeps scroll, search and selection.
            key(playlist.id) {
                TrackList(
                    title = "${playlistTracks.size} canciones",
                    mode = if (playlist.sourcePlaylistId == null) TrackListMode.LOCAL_PLAYLIST else TrackListMode.YOUTUBE_PLAYLIST,
                    screenActive = destination == screen,
                    tracks = playlistTracks,
                    currentTrackId = currentTrackId,
                    isPlaying = playback.isPlaying,
                    snackbarHostState = snackbarHostState,
                    localPlaylists = state.localPlaylists,
                    actions = listActions(PlaybackSource.PLAYLIST, playlist.id).copy(
                        addTracks = { viewModel.showDialog(AppDialog.AddTracks(playlist)) },
                        refreshPlaylist = { viewModel.download(playlist.sourceUrl.orEmpty(), inPlace = true) },
                        refreshMetadata = { viewModel.showDialog(AppDialog.RefreshMetadata(playlist)) },
                        refreshMessageShown = viewModel::consumeRefreshNotice,
                        renamePlaylist = { viewModel.showDialog(AppDialog.RenamePlaylist(playlist)) },
                        deletePlaylist = { viewModel.showDialog(AppDialog.DeletePlaylist(playlist)) },
                        moveTrack = { track, steps -> viewModel.moveTrack(playlist.id, track.id, steps) },
                        removeFromPlaylist = { viewModel.removeFromPlaylist(it, playlist.id) },
                    ),
                    bottomPlayer = footer,
                    isRefreshing = refreshing && request.work.isEmpty(),
                    refreshEnabled = request == null,
                    refreshProgress = when {
                        request == null -> ""
                        refreshing -> request.work
                        downloads.isDownloading -> "En la cola de descargas"
                        else -> "Descargas en pausa"
                    },
                    refreshMessage = downloads.refreshNotice
                        ?.takeIf { it.sourcePlaylistId == playlist.sourcePlaylistId }?.message.orEmpty(),
                )
            }
        }
        Destination.QUEUE -> QueueView(playback.queue, queueActions)
        Destination.DOWNLOADS -> DownloadsView(
            downloads,
            DownloadsActions(
                add = viewModel::openDownloadDialog,
                cancelAll = viewModel::cancelDownloads,
                pause = viewModel::pauseDownloads,
                resume = viewModel::resumeDownloads,
                retryFailed = viewModel::retryFailedDownloads,
                remove = viewModel::removeDownload,
                postpone = viewModel::postponeDownload,
                goOn = viewModel::goOnWithDownload,
                move = viewModel::moveDownload,
            ),
        )
        Destination.SETTINGS -> {
            val downloadFormat by viewModel.downloadFormat.collectAsState()
            val updateState by viewModel.updateState.collectAsState()
            SettingsView(
                downloadFormat,
                onDownloadFormat = viewModel::setDownloadFormat,
                updateState = updateState,
                updateActions = UpdateActions(
                    check = viewModel::checkUpdates,
                    download = viewModel::downloadUpdate,
                    install = viewModel::installUpdate,
                ),
            )
        }
        Destination.PLAYER -> Unit
    }
}
