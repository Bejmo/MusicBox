package com.musicbox.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.musicbox.app.artwork.ArtworkLoader
import com.musicbox.app.player.SleepTimerMode
import com.musicbox.app.player.TrackNeighbors
import com.musicbox.app.ui.components.LARGE_ARTWORK_DECODE_DP
import com.musicbox.app.ui.components.SMALL_ARTWORK_DECODE_DP
import com.musicbox.app.ui.lyrics.LyricsActions
import com.musicbox.app.ui.lyrics.LyricsScreen
import com.musicbox.app.ui.navigation.AppBottomNavigation
import com.musicbox.app.ui.navigation.AppTopBar
import com.musicbox.app.ui.navigation.Destination
import com.musicbox.app.ui.navigation.PlaylistDrawer
import com.musicbox.app.ui.navigation.PlaylistDrawerActions
import com.musicbox.app.ui.navigation.hasTrackList
import com.musicbox.app.ui.navigation.screenTitle
import com.musicbox.app.ui.player.FullPlayer
import com.musicbox.app.ui.player.MiniPlayer
import com.musicbox.app.ui.player.PlayerActions
import com.musicbox.app.ui.player.PlayerSheetState
import com.musicbox.app.ui.player.drawCoverHeader
import com.musicbox.app.ui.player.rememberCoverColor
import com.musicbox.app.ui.queue.QueueActions
import com.musicbox.app.ui.theme.AppBackground
import kotlinx.coroutines.launch

/** Root layout: drawer, top bar, current screen, mini player, bottom navigation and player sheet. */
@Composable
internal fun MusicBoxApp(viewModel: MusicBoxViewModel) {
    val state by viewModel.uiState.collectAsState()
    val playback by viewModel.playback.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val lyrics by viewModel.lyrics.collectAsState()
    val verseVisible by viewModel.verseVisible.collectAsState()
    val navigation = state.navigation
    val destination = navigation.destination
    val backgroundDestination = navigation.backgroundDestination
    val player = viewModel.player

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val screenStateHolder = rememberSaveableStateHolder()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    fun openDrawer() {
        scope.launch { drawerState.open() }
    }
    fun closeDrawer() {
        scope.launch { drawerState.close() }
    }

    val playerSheet = remember { PlayerSheetState(scope) }
    val playerSheetVisible by remember { derivedStateOf { playerSheet.progress > 0f } }
    fun settlePlayer(open: Boolean, velocityY: Float) {
        playerSheet.settle(open, velocityY)
        val playerIsDestination = viewModel.uiState.value.navigation.destination == Destination.PLAYER
        if (open) {
            if (!playerIsDestination) viewModel.openFullPlayer()
        } else if (playerIsDestination) {
            viewModel.collapseFullPlayer()
        }
    }
    LaunchedEffect(destination == Destination.PLAYER) {
        val open = destination == Destination.PLAYER
        if (playerSheet.targetOpen != open) playerSheet.settle(open)
    }
    BackHandler(enabled = destination == Destination.PLAYER) {
        when {
            navigation.playerLyricsVisible -> viewModel.showPlayerLyrics(false)
            navigation.playerQueueVisible -> viewModel.showPlayerQueue(false)
            else -> viewModel.collapseFullPlayer()
        }
    }

    // Load the neighbouring covers ahead of a skip, and show them as soon as the current one is dragged.
    var neighbors by remember { mutableStateOf<TrackNeighbors?>(null) }
    LaunchedEffect(
        state.tracks,
        playback.track?.id,
        playback.queue,
        playback.thread,
        playback.threadCursor,
        playback.shuffleEnabled,
        playback.repeatMode,
    ) {
        // The next track goes first: it is the most likely to be shown.
        // Each size is cached apart: the mini player shows the small one and the full player the large one.
        val found = player.trackNeighbors()
        neighbors = found
        listOfNotNull(found?.next, found?.previous).forEach {
            ArtworkLoader.load(context, it, SMALL_ARTWORK_DECODE_DP)
            ArtworkLoader.load(context, it, LARGE_ARTWORK_DECODE_DP)
        }
    }

    val importAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importAudio(uri)
    }

    val playerActions = PlayerActions(
        open = viewModel::openFullPlayer,
        toggle = player::togglePlayback,
        previous = player::skipToPrevious,
        next = player::skipToNext,
        seekTo = player::seekTo,
        seekBy = player::seekBy,
        toggleShuffle = player::toggleShuffle,
        cycleRepeat = player::cycleRepeatMode,
        settle = ::settlePlayer,
    )
    val queueActions = QueueActions(
        play = player::playQueueItem,
        remove = viewModel::removeFromQueue,
        move = player::moveInQueue,
        clear = viewModel::clearQueue,
    )

    val lyricsActions = LyricsActions(
        toggleVerse = viewModel::toggleVerse,
        open = { viewModel.showPlayerLyrics(true) },
        close = { viewModel.showPlayerLyrics(false) },
        retry = viewModel::retryLyrics,
        shift = viewModel::shiftLyrics,
        resetOffset = viewModel::resetLyricsOffset,
    )

    // Shared by every screen, so an undo offer survives changing screen.
    val snackbarHostState = remember { SnackbarHostState() }
    val pendingUndo by viewModel.pendingUndo.collectAsState()
    LaunchedEffect(pendingUndo) {
        val pending = pendingUndo ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(pending.message, actionLabel = "Deshacer", duration = SnackbarDuration.Long)
        viewModel.resolveUndo(pending, result == SnackbarResult.ActionPerformed)
    }
    val updateNotice by viewModel.updateNotice.collectAsState()
    LaunchedEffect(updateNotice) {
        val update = updateNotice ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            "MusicBox ${update.versionName} disponible",
            actionLabel = "Ver",
            duration = SnackbarDuration.Long,
        )
        viewModel.consumeUpdateNotice()
        if (result == SnackbarResult.ActionPerformed) viewModel.navigate(Destination.SETTINGS)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !navigation.playerLyricsVisible,
        drawerContent = {
            PlaylistDrawer(
                playlists = state.playlists,
                favoritesCount = state.favorites.size,
                destination = destination,
                selectedPlaylistId = navigation.selectedPlaylist?.id,
                actions = PlaylistDrawerActions(
                    openFavorites = { viewModel.navigate(Destination.FAVORITES); closeDrawer() },
                    openPlaylist = { viewModel.openPlaylist(it); closeDrawer() },
                    createPlaylist = { viewModel.showDialog(AppDialog.CreatePlaylist); closeDrawer() },
                    renamePlaylist = { viewModel.showDialog(AppDialog.RenamePlaylist(it)); closeDrawer() },
                    deletePlaylist = { viewModel.showDialog(AppDialog.DeletePlaylist(it)); closeDrawer() },
                    movePlaylist = viewModel::movePlaylist,
                    openSettings = { viewModel.navigate(Destination.SETTINGS); closeDrawer() },
                ),
            )
        },
    ) {
        val headerColor = playback.track?.let { rememberCoverColor(it) }
        val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
        val navigationBar = WindowInsets.navigationBars.getBottom(LocalDensity.current)
        Column(Modifier.fillMaxSize().background(AppBackground)) {
            val selectedPlaylist = navigation.selectedPlaylist
            AppTopBar(
                title = screenTitle(destination, selectedPlaylist),
                onMenu = ::openDrawer,
                timerActive = playback.sleepTimerMode != SleepTimerMode.OFF,
                onTimer = if (playback.track != null && destination != Destination.DOWNLOADS) {
                    { viewModel.showDialog(AppDialog.SleepTimer) }
                } else {
                    null
                },
                refreshing = selectedPlaylist?.sourcePlaylistId?.let { downloads.queue[it] }?.isActive == true,
                onRefresh = if (destination == Destination.PLAYLIST && selectedPlaylist?.sourceUrl != null) {
                    { viewModel.download(selectedPlaylist.sourceUrl, inPlace = true) }
                } else {
                    null
                },
                // Appears as the full player opens.
                modifier = Modifier.drawBehind {
                    if (headerColor != null) drawCoverHeader(headerColor.value, statusBar.toFloat(), playerSheet.progress)
                },
            )

            Box(
                Modifier.weight(1f).fillMaxWidth().drawWithContent {
                    // The background of the full player reaches the bottom edge of the screen.
                    clipRect(bottom = size.height + navigationBar) { this@drawWithContent.drawContent() }
                }.onGloballyPositioned {
                    playerSheet.containerTop = it.positionInRoot().y
                    playerSheet.containerHeight = it.size.height.toFloat()
                },
            ) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        AnimatedContent(
                            targetState = backgroundDestination,
                            modifier = Modifier.fillMaxSize(),
                            transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(120)) },
                            label = "screen-transition",
                        ) { screen ->
                            val saveableScreenKey = if (screen == Destination.PLAYLIST) {
                                "${screen.name}:${selectedPlaylist?.id.orEmpty()}"
                            } else {
                                screen.name
                            }
                            screenStateHolder.SaveableStateProvider(saveableScreenKey) {
                                ScreenContent(
                                    screen = screen,
                                    viewModel = viewModel,
                                    state = state,
                                    playback = playback,
                                    downloads = downloads,
                                    queueActions = queueActions,
                                    onImportAudio = { importAudio.launch(arrayOf("audio/*")) },
                                    snackbarHostState = snackbarHostState,
                                    footer = { MiniPlayer(playback, neighbors, player.position, playerSheet, playerActions) },
                                )
                            }
                        }
                    }

                    // List screens place the mini player above their own toolbar.
                    if (!backgroundDestination.hasTrackList) MiniPlayer(playback, neighbors, player.position, playerSheet, playerActions)

                    AppBottomNavigation(
                        destination = backgroundDestination,
                        playlistsOpen = drawerState.isOpen,
                        queueCount = playback.queue.size,
                        downloadsActive = downloads.isDownloading,
                        onPlaylists = ::openDrawer,
                        onNavigate = viewModel::navigate,
                    )
                }
                if (playerSheetVisible || destination == Destination.PLAYER) {
                    PlayerSheet(playerSheet) {
                        FullPlayer(
                            playback = playback,
                            neighbors = neighbors,
                            position = player.position,
                            sheet = playerSheet,
                            actions = playerActions,
                            isFavorite = state.favorites.any { it.id == playback.track?.id },
                            onFavorite = viewModel::toggleFavorite,
                            lyrics = lyrics,
                            verseVisible = verseVisible,
                            lyricsActions = lyricsActions,
                            queueVisible = navigation.playerQueueVisible,
                            onQueueVisibleChange = viewModel::showPlayerQueue,
                            queueActions = queueActions.copy(
                                play = { player.playQueueItem(it); viewModel.showPlayerQueue(false) },
                            ),
                        )
                    }
                }
                // Last, so that messages show over the full player too.
                SnackbarHost(snackbarHostState, Modifier.align(Alignment.TopCenter))
            }
        }
        AnimatedVisibility(
            visible = navigation.playerLyricsVisible,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 8 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 8 },
        ) {
            playback.track?.let { track ->
                LyricsScreen(
                    track = track,
                    lyrics = lyrics,
                    position = player.position,
                    isPlaying = playback.isPlaying,
                    onToggle = player::togglePlayback,
                    onSeek = player::seekTo,
                    actions = lyricsActions,
                )
            }
        }
    }

    AppDialogs(viewModel, state, playback.sleepTimerMode, downloads)
}

/** Slides [content] up from the mini player as the sheet opens. */
@Composable
private fun PlayerSheet(sheet: PlayerSheetState, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val progress = sheet.progress
                translationY = (1f - progress) * sheet.travel
                // Cross-fades with the mini player at the start of the travel.
                alpha = (progress / 0.12f).coerceIn(0f, 1f)
                val corner = 24.dp.toPx() * ((1f - progress) * 8f).coerceIn(0f, 1f)
                shape = RoundedCornerShape(topStart = corner, topEnd = corner)
                clip = corner > 0f
            }
            .background(AppBackground)
            // Keeps touches from reaching the list underneath.
            .pointerInput(Unit) {},
    ) {
        content()
    }
}
