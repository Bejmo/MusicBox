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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MissingTrack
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
import com.musicbox.app.ui.search.MissingTrackActions
import com.musicbox.app.ui.search.MissingTrackSheet
import com.musicbox.app.ui.search.SearchView
import com.musicbox.app.ui.search.YouTubeSearchActions
import com.musicbox.app.backup.BackupFrequency
import com.musicbox.app.ui.settings.BackupActions
import com.musicbox.app.ui.settings.BackupUiState
import com.musicbox.app.ui.settings.BackupView
import com.musicbox.app.ui.settings.SettingsView
import com.musicbox.app.ui.settings.UpdateActions
import com.musicbox.app.ui.tracklist.TrackList
import com.musicbox.app.ui.tracklist.TrackListActions
import com.musicbox.app.ui.tracklist.TrackListMode
import com.musicbox.app.ui.tracklist.TrackMenuActions
import kotlinx.coroutines.launch
import java.time.LocalDate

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
    /** Whether it is the open one, and not one that leaves or is seen under it while swiping back. */
    current: Boolean,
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
    val active = current && state.navigation.destination == screen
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
                current = current,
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
            screenActive = active,
            playlistsActions = PlaylistsActions(
                openFavorites = viewModel::openFavorites,
                open = viewModel::openPlaylist,
                create = { viewModel.showDialog(AppDialog.CreatePlaylist()) },
                changeCover = { viewModel.showDialog(AppDialog.PlaylistCover(it)) },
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
                screenActive = active,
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
            screenActive = active,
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
            val gaps by remember(playlist.id) { viewModel.playlistGaps(playlist.id) }.collectAsState(initial = emptyList())
            var searched by remember(playlist.id) { mutableStateOf<MissingTrack?>(null) }
            val request = playlist.sourcePlaylistId?.let { downloads.queue[it] }?.takeIf { it.isActive }
            val refreshing = request?.status == RequestStatus.RUNNING
            // With a type of its own, some phones would change the extension.
            val exportPlaylist = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
                if (uri != null) viewModel.exportPlaylist(playlist, uri)
            }
            // Keyed by playlist only: a refresh keeps scroll, search and selection.
            key(playlist.id) {
                TrackList(
                    title = playlist.name,
                    emptyText = if (playlist.sourcePlaylistId == null) "Añade canciones con el botón +" else "Actualiza la playlist para descargar sus canciones",
                    mode = if (playlist.sourcePlaylistId == null) TrackListMode.LOCAL_PLAYLIST else TrackListMode.SYNCED_PLAYLIST,
                    sourceName = playlist.sourceName,
                    customCover = playlist.customCover,
                    screenActive = active,
                    tracks = playlistTracks,
                    gaps = gaps,
                    downloads = downloads.queue,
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
                        unlinkPlaylist = { viewModel.showDialog(AppDialog.UnlinkPlaylist(playlist)) },
                        exportPlaylist = { exportPlaylist.launch("${playlist.name}.m3u8") },
                        changeCover = { viewModel.showDialog(AppDialog.PlaylistCover(playlist)) },
                        renamePlaylist = { viewModel.showDialog(AppDialog.RenamePlaylist(playlist)) },
                        deletePlaylist = { viewModel.showDialog(AppDialog.DeletePlaylist(playlist)) },
                        moveEntry = { entryId, steps -> viewModel.movePlaylistEntry(playlist.id, entryId, steps) },
                        removeFromPlaylist = { viewModel.removeFromPlaylist(it, playlist.id) },
                        findMissing = { searched = it },
                        removeMissing = viewModel::removeMissing,
                        cancelDownload = viewModel::removeDownload,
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
            // The download runs with or without the permission; it only decides if the progress is shown.
            val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            searched?.let { missing ->
                val youTube by viewModel.missingSearcher.state.collectAsState()
                MissingTrackSheet(
                    missing = missing,
                    tracks = state.tracks,
                    youTube = youTube,
                    downloads = downloads.queue,
                    actions = MissingTrackActions(
                        search = viewModel.missingSearcher::search,
                        loadMore = viewModel.missingSearcher::loadMore,
                        use = {
                            viewModel.fillGap(missing, it)
                            searched = null
                        },
                        download = {
                            if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            viewModel.downloadForGap(missing, it)
                            searched = null
                        },
                        cancel = { viewModel.removeDownload(it.id) },
                    ),
                    onDismiss = { searched = null },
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
                    screenActive = active,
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
            val transitionMode by viewModel.transitionMode.collectAsState()
            val transitionSeconds by viewModel.transitionSeconds.collectAsState()
            val downloadQuality by viewModel.downloadQuality.collectAsState()
            val updateState by viewModel.updateState.collectAsState()
            val automaticBackup by viewModel.automaticBackup.collectAsState()
            SettingsView(
                defaultLibraryTab,
                onDefaultLibraryTab = viewModel::setDefaultLibraryTab,
                transitionMode = transitionMode,
                onTransitionMode = viewModel::setTransitionMode,
                transitionSeconds = transitionSeconds,
                onTransitionSeconds = viewModel::setTransitionSeconds,
                lyricsOffsetMs = lyricsOffset,
                onLyricsOffset = viewModel::setLyricsOffset,
                downloadQuality = downloadQuality,
                onDownloadQuality = viewModel::setDownloadQuality,
                updateState = updateState,
                updateActions = UpdateActions(
                    check = viewModel::checkUpdates,
                    download = viewModel::downloadUpdate,
                    install = viewModel::installUpdate,
                ),
                automaticBackup = automaticBackup,
                onBackups = viewModel::openBackups,
            )
        }
        Destination.BACKUP -> {
            val backupWork by viewModel.backupWork.collectAsState()
            val importedAudio by viewModel.importedAudio.collectAsState()
            val songsWithoutAudio by viewModel.songsWithoutAudio.collectAsState()
            // Saved: the app may be closed while the place is chosen.
            var includeAudio by rememberSaveable { mutableStateOf(false) }
            val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
                if (uri != null) viewModel.exportBackup(uri, includeAudio)
            }
            val automaticBackup by viewModel.automaticBackup.collectAsState()
            var chosenFrequency by rememberSaveable { mutableStateOf(BackupFrequency.WEEKLY) }
            val chooseBackupFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                if (uri != null) viewModel.setBackupFolder(uri, chosenFrequency)
            }
            // The type of the file changes from one phone to another, so any can be picked.
            val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) viewModel.openBackup(uri)
            }
            BackupView(
                BackupUiState(backupWork, importedAudio, songsWithoutAudio, automaticBackup),
                BackupActions(
                    export = {
                        includeAudio = it
                        exportBackup.launch("MusicBox ${LocalDate.now()}.zip")
                    },
                    setFrequency = viewModel::setBackupFrequency,
                    saveNow = viewModel::backUpNow,
                    chooseFolder = {
                        chosenFrequency = it
                        chooseBackupFolder.launch(null)
                    },
                    restore = { openBackup.launch(arrayOf("*/*")) },
                    downloadSongs = viewModel::downloadPendingSongs,
                ),
            )
        }
        Destination.PLAYER -> Unit
    }
}
