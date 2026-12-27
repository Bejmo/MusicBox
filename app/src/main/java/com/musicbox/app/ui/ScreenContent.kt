package com.musicbox.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.data.TrackCollections
import com.musicbox.app.download.DownloadState
import com.musicbox.app.download.RequestStatus
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.ui.components.EmptyState
import com.musicbox.app.ui.components.showBriefMessage
import com.musicbox.app.ui.downloads.DownloadsActions
import com.musicbox.app.ui.downloads.DownloadsView
import com.musicbox.app.ui.home.HomeActions
import com.musicbox.app.ui.home.HomeView
import com.musicbox.app.ui.library.LibraryView
import com.musicbox.app.ui.library.PlaylistsActions
import com.musicbox.app.ui.navigation.Destination
import com.musicbox.app.ui.queue.QueueActions
import com.musicbox.app.ui.queue.QueueView
import com.musicbox.app.ui.search.SearchView
import com.musicbox.app.ui.search.YouTubeSearchActions
import com.musicbox.app.ui.settings.SettingsView
import com.musicbox.app.ui.settings.UpdateActions
import com.musicbox.app.ui.tracklist.TrackList
import com.musicbox.app.ui.tracklist.TrackListActions
import com.musicbox.app.ui.tracklist.TrackListMode
import com.musicbox.app.ui.tracklist.TrackMenuActions
import kotlinx.coroutines.launch

/** What can be done with a song that is played from YouTube. Whatever needs it in the library downloads it first. */
internal fun streamedMenuActions(
    track: MusicTrack,
    viewModel: MusicBoxViewModel,
    sourceType: String,
    sourcePlaylistId: String?,
    notify: (String) -> Unit,
) = TrackMenuActions(
    playNext = {
        viewModel.playNextStreamed(track, sourceType, sourcePlaylistId)
        notify("Sonará a continuación")
    },
    enqueue = {
        viewModel.enqueueStreamed(track, sourceType, sourcePlaylistId)
        notify("Añadida a la cola")
    },
    toggleFavorite = null,
    addToPlaylist = { playlist ->
        viewModel.addToPlaylist(listOf(track), playlist.id)
        notify("Se añadirá a ${playlist.name} al descargarse")
    },
    addToNewPlaylist = { viewModel.showDialog(AppDialog.CreatePlaylist(listOf(track))) },
    openArtist = null,
    openAlbum = null,
    edit = null,
    delete = null,
    download = {
        viewModel.downloadStreamed(track)
        notify("Descargando en la biblioteca")
    },
)

/** The content of one destination, without navigation. */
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
    searchFocus: FocusRequester,
    footer: @Composable () -> Unit,
) {
    val player = viewModel.player
    val destination = state.navigation.destination
    val currentTrackId = playback.track?.id
    val summaries by viewModel.playlistSummaries.collectAsState()
    val favoriteIds = remember(state.favorites) { state.favorites.mapTo(HashSet()) { it.id } }

    /** Actions common to the lists of songs. */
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
        toggleFavorite = viewModel::toggleFavorite,
        openArtist = { viewModel.openCollection(CollectionKind.ARTIST, it) },
        openAlbum = { viewModel.openCollection(CollectionKind.ALBUM, it.album.trim()) },
        confirmDelete = { viewModel.showDialog(AppDialog.DeleteTrack(it)) },
        addToNewPlaylist = { viewModel.showDialog(AppDialog.CreatePlaylist(it)) },
        delete = viewModel::deleteTracks,
        addToPlaylist = viewModel::addToPlaylist,
    )

    when (screen) {
        Destination.HOME -> {
            val played by viewModel.played.collectAsState()
            HomeView(
                tracks = state.tracks,
                played = played,
                playlists = state.playlists,
                summaries = summaries,
                actions = HomeActions(
                    openFavorites = viewModel::openFavorites,
                    openPlaylist = viewModel::openPlaylist,
                    play = { player.playNow(it, PlaybackSource.LIBRARY) },
                    settings = viewModel::openSettings,
                ),
            )
        }
        Destination.SEARCH -> {
            val youTube by viewModel.youTubeSearcher.state.collectAsState()
            val openingId by viewModel.openingId.collectAsState()
            val scope = rememberCoroutineScope()
            // The download runs with or without the permission; it only decides if the progress is shown.
            val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            SearchView(
                tracks = state.tracks,
                playlists = state.playlists,
                youTube = youTube,
                openingId = openingId,
                downloads = downloads.queue,
                currentTrackId = currentTrackId,
                isPlaying = playback.isPlaying,
                favoriteIds = favoriteIds,
                localPlaylists = state.localPlaylists,
                playlistSummaries = summaries,
                snackbarHostState = snackbarHostState,
                actions = listActions(PlaybackSource.LIBRARY),
                youTubeActions = YouTubeSearchActions(
                    search = viewModel.youTubeSearcher::search,
                    loadMore = viewModel.youTubeSearcher::loadMore,
                    play = viewModel::playFound,
                    menu = { track ->
                        streamedMenuActions(track, viewModel, PlaybackSource.YOUTUBE, null) { scope.launch { snackbarHostState.showBriefMessage(it) } }
                    },
                    download = {
                        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        viewModel.downloadFound(it)
                    },
                    cancel = { viewModel.removeDownload(it.id) },
                    openPlaylist = viewModel::openPlaylist,
                ),
                focusRequester = searchFocus,
                onSettings = viewModel::openSettings,
            )
        }
        Destination.LIBRARY -> LibraryView(
            tab = state.navigation.libraryTab,
            onTab = viewModel::selectLibraryTab,
            tracks = state.tracks,
            playlists = state.playlists,
            summaries = summaries,
            favoritesCount = state.favorites.size,
            screenActive = destination == screen,
            playlistsActions = PlaylistsActions(
                openFavorites = viewModel::openFavorites,
                open = viewModel::openPlaylist,
                create = { viewModel.showDialog(AppDialog.CreatePlaylist()) },
                rename = { viewModel.showDialog(AppDialog.RenamePlaylist(it)) },
                delete = { viewModel.showDialog(AppDialog.DeletePlaylist(it)) },
                move = viewModel::movePlaylist,
            ),
            onOpenCollection = { viewModel.openCollection(it.kind, it.name) },
            onSettings = viewModel::openSettings,
            footer = footer,
        ) { tabs ->
            val metadataProgress by viewModel.metadataProgress.collectAsState()
            val metadataOutcome by viewModel.metadataOutcome.collectAsState()
            TrackList(
                title = "Biblioteca",
                mode = TrackListMode.LIBRARY,
                screenActive = destination == screen,
                tracks = state.tracks,
                currentTrackId = currentTrackId,
                isPlaying = playback.isPlaying,
                favoriteIds = favoriteIds,
                snackbarHostState = snackbarHostState,
                localPlaylists = state.localPlaylists,
                playlistSummaries = summaries,
                actions = listActions(PlaybackSource.LIBRARY).copy(
                    importAudio = onImportAudio,
                    refreshMetadata = { viewModel.showDialog(AppDialog.RefreshLibraryMetadata) },
                    refreshMessageShown = viewModel::consumeMetadataOutcome,
                ),
                refreshEnabled = metadataProgress.isEmpty(),
                refreshProgress = metadataProgress,
                refreshMessage = metadataOutcome,
                bottomPlayer = footer,
                tabs = tabs,
                onSettings = viewModel::openSettings,
            )
        }
        Destination.FAVORITES -> TrackList(
            title = "Favoritos",
            mode = TrackListMode.FAVORITES,
            screenActive = destination == screen,
            tracks = state.favorites,
            currentTrackId = currentTrackId,
            isPlaying = playback.isPlaying,
            favoriteIds = favoriteIds,
            snackbarHostState = snackbarHostState,
            localPlaylists = state.localPlaylists,
            playlistSummaries = summaries,
            actions = listActions(PlaybackSource.FAVORITES),
            onBack = viewModel::goBack,
            bottomPlayer = footer,
            emptyText = "Guarda canciones con el icono del corazón para verlas aquí",
        )
        Destination.PLAYLIST -> {
            val playlist = state.selectedPlaylist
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
                    title = playlist.name,
                    emptyText = if (playlist.sourcePlaylistId == null) "Añade canciones con el botón +" else "Actualiza la playlist para descargar sus canciones",
                    mode = if (playlist.sourcePlaylistId == null) TrackListMode.LOCAL_PLAYLIST else TrackListMode.YOUTUBE_PLAYLIST,
                    screenActive = destination == screen,
                    tracks = playlistTracks,
                    currentTrackId = currentTrackId,
                    isPlaying = playback.isPlaying,
                    favoriteIds = favoriteIds,
                    snackbarHostState = snackbarHostState,
                    localPlaylists = state.localPlaylists,
                    playlistSummaries = summaries,
                    onBack = viewModel::goBack,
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
        Destination.COLLECTION -> {
            val collection = state.navigation.selectedCollection
            if (collection == null) {
                EmptyState("Elige un artista o un álbum")
                return
            }
            val collectionTracks = remember(collection, state.tracks) { TrackCollections.tracks(collection.kind, collection.name, state.tracks) }
            key(collection) {
                TrackList(
                    title = collection.name,
                    mode = TrackListMode.COLLECTION,
                    screenActive = destination == screen,
                    tracks = collectionTracks,
                    currentTrackId = currentTrackId,
                    isPlaying = playback.isPlaying,
                    favoriteIds = favoriteIds,
                    snackbarHostState = snackbarHostState,
                    localPlaylists = state.localPlaylists,
                    playlistSummaries = summaries,
                    actions = listActions(PlaybackSource.of(collection.kind), collection.name),
                    bottomPlayer = footer,
                    onBack = viewModel::goBack,
                    emptyText = "Ya no quedan canciones aquí",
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
            val defaultLibraryTab by viewModel.defaultLibraryTab.collectAsState()
            val lyricsOffset by viewModel.lyricsOffset.collectAsState()
            val updateState by viewModel.updateState.collectAsState()
            SettingsView(
                defaultLibraryTab,
                onDefaultLibraryTab = viewModel::setDefaultLibraryTab,
                lyricsOffsetMs = lyricsOffset,
                onLyricsOffset = viewModel::setLyricsOffset,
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
