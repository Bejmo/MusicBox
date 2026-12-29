package com.musicbox.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.musicbox.app.artwork.ArtworkLoader
import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.player.PlaybackQueue
import com.musicbox.app.player.SleepTimerMode
import com.musicbox.app.player.TrackNeighbors
import com.musicbox.app.player.UpcomingTracks
import com.musicbox.app.ui.components.LARGE_ARTWORK_DECODE_DP
import com.musicbox.app.ui.components.SMALL_ARTWORK_DECODE_DP
import com.musicbox.app.ui.components.showBriefMessage
import com.musicbox.app.ui.lyrics.LyricsActions
import com.musicbox.app.ui.lyrics.LyricsScreen
import com.musicbox.app.ui.navigation.AppBottomNavigation
import com.musicbox.app.ui.navigation.AppTopBar
import com.musicbox.app.ui.navigation.Destination
import com.musicbox.app.ui.navigation.edgeSwipeBack
import com.musicbox.app.ui.navigation.hasBackButton
import com.musicbox.app.ui.navigation.isInLibrary
import com.musicbox.app.ui.navigation.rememberScreenSlide
import com.musicbox.app.ui.navigation.screenTitle
import com.musicbox.app.ui.player.FullPlayer
import com.musicbox.app.ui.player.MiniPlayer
import com.musicbox.app.ui.player.PlayerActions
import com.musicbox.app.ui.player.PlayerSheetState
import com.musicbox.app.ui.player.StreamDownload
import com.musicbox.app.ui.player.drawCoverStatusBar
import com.musicbox.app.ui.player.playbackSourceName
import com.musicbox.app.ui.player.playbackSourcePlace
import com.musicbox.app.ui.player.rememberCoverColor
import com.musicbox.app.ui.player.upcomingSourceLabel
import com.musicbox.app.ui.queue.QueueActions
import com.musicbox.app.ui.queue.UpcomingSongs
import com.musicbox.app.ui.theme.AppBackground
import com.musicbox.app.ui.tracklist.TrackMenuActions
import com.musicbox.app.ui.tracklist.TrackMenuSheet
import kotlinx.coroutines.launch

/** Root layout: current screen, mini player, bottom navigation and the player sheet over them. */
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
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val keyboardInsets = WindowInsets.ime
    val density = LocalDensity.current
    val searchFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val screenStateHolder = rememberSaveableStateHolder()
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
    // Deleting the song that plays leaves the player with nothing to show.
    LaunchedEffect(playback.track == null) {
        if (playback.track == null && destination == Destination.PLAYER) viewModel.collapseFullPlayer()
    }
    val slide = rememberScreenSlide(navigation, viewModel::goBack)
    val screenTransition = rememberTransition(slide.transition, label = "screen-transition")
    BackHandler(enabled = destination != Destination.PLAYER && destination != Destination.HOME && !destination.hasBackButton) { viewModel.goBack() }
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
        playback.sourceAnchor,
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

    // Only the queue panel of the player lists them.
    val playerOpen = destination == Destination.PLAYER
    var upcoming by remember { mutableStateOf<UpcomingTracks?>(null) }
    LaunchedEffect(
        playerOpen,
        state.tracks,
        playback.track?.id,
        playback.queue,
        playback.thread,
        playback.threadCursor,
        playback.shuffleEnabled,
        playback.repeatMode,
        playback.sourceAnchor,
    ) {
        if (playerOpen) upcoming = player.upcomingTracks()
    }

    val importAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importAudio(uri)
    }

    // The types of these files change from one phone to another, so any can be picked.
    val importPlaylist = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importPlaylist(uri)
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
        if (result == SnackbarResult.ActionPerformed) viewModel.openSettings()
    }

    LaunchedEffect(Unit) {
        viewModel.notices.collect { message -> launch { snackbarHostState.showBriefMessage(message) } }
    }

    var playerMenuTrack by remember { mutableStateOf<MusicTrack?>(null) }

    Box(Modifier.fillMaxSize()) {
        val headerColor = playback.track?.let { rememberCoverColor(it) }
        val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
        val navigationBar = WindowInsets.navigationBars.getBottom(LocalDensity.current)
        Column(Modifier.fillMaxSize().background(AppBackground)) {
            Box(
                Modifier.weight(1f).fillMaxWidth().drawWithContent {
                    // The headers and the full player reach the edges of the screen, under the system bars.
                    clipRect(top = -statusBar.toFloat(), bottom = size.height + navigationBar) { this@drawWithContent.drawContent() }
                    // Appears as the full player opens.
                    if (headerColor != null) drawCoverStatusBar(headerColor.value, statusBar.toFloat(), playerSheet.progress)
                }.onGloballyPositioned {
                    playerSheet.containerTop = it.positionInRoot().y
                    playerSheet.containerHeight = it.size.height.toFloat()
                },
            ) {
                Column(Modifier.fillMaxSize().edgeSwipeBack(enabled = destination.hasBackButton)) {
                    screenTransition.AnimatedContent(
                        modifier = Modifier.weight(1f).fillMaxWidth().onSizeChanged { slide.width = it.width.coerceAtLeast(1) },
                        transitionSpec = { slide.spec(this) },
                        contentKey = { it.key },
                    ) { shown ->
                        val screen = shown.place.destination
                        // Opaque up to the edge of the screen, to cover the one under it while swiping back.
                        Column(
                            Modifier.fillMaxSize().drawBehind {
                                drawRect(AppBackground, Offset(0f, -statusBar.toFloat()), Size(size.width, size.height + statusBar))
                            },
                        ) {
                            screenTitle(screen)?.let { title ->
                                AppTopBar(
                                    title,
                                    onBack = if (screen.hasBackButton) viewModel::goBack else null,
                                    onSettings = if (screen == Destination.DOWNLOADS) viewModel::openSettings else null,
                                )
                            }
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                val saveableScreenKey = if (screen == Destination.LIBRARY) "${shown.key}:${navigation.libraryTab}" else shown.key
                                screenStateHolder.SaveableStateProvider(saveableScreenKey) {
                                    ScreenContent(
                                        screen = screen,
                                        current = shown.key == navigation.shownScreen.key,
                                        viewModel = viewModel,
                                        state = state.copy(navigation = navigation.showing(shown)),
                                        playback = playback,
                                        downloads = downloads,
                                        queueActions = queueActions,
                                        onImportAudio = { importAudio.launch(arrayOf("audio/*")) },
                                        snackbarHostState = snackbarHostState,
                                        searchFocus = searchFocus,
                                        footer = { MiniPlayer(playback, neighbors, player.position, playerSheet, playerActions) },
                                    )
                                }
                            }
                            // The screens of the library place it themselves, above the selection bar.
                            if (!screen.isInLibrary) MiniPlayer(playback, neighbors, player.position, playerSheet, playerActions)
                        }
                    }

                    AppBottomNavigation(
                        destination = navigation.barDestination,
                        queueCount = playback.queue.size.takeIf { playback.track == null && it > 0 || backgroundDestination == Destination.QUEUE },
                        downloadsActive = downloads.isDownloading,
                        onNavigate = {
                            // Pressed again, the search closes the keyboard and leaves its field, or goes back to it.
                            if (it == Destination.SEARCH && backgroundDestination == it) {
                                if (keyboardInsets.getBottom(density) > 0) {
                                    focus.clearFocus()
                                } else {
                                    searchFocus.requestFocus()
                                    keyboard?.show()
                                }
                            }
                            viewModel.navigate(it)
                        },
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
                            download = StreamDownload(
                                running = playback.track?.let { downloads.queue[it.id] }?.isActive == true,
                                start = { playback.track?.let(viewModel::downloadStreamed) },
                                cancel = { playback.track?.let { viewModel.removeDownload(it.id) } },
                            ),
                            lyrics = lyrics,
                            verseVisible = verseVisible,
                            lyricsActions = lyricsActions,
                            queueVisible = navigation.playerQueueVisible,
                            onQueueVisibleChange = viewModel::showPlayerQueue,
                            queueActions = queueActions.copy(
                                play = { player.playQueueItem(it); viewModel.showPlayerQueue(false) },
                            ),
                            upcoming = upcoming?.let { shown ->
                                UpcomingSongs(
                                    tracks = shown.tracks,
                                    source = upcomingSourceLabel(shown.sourceType, shown.sourcePlaylistId, state.playlists),
                                    play = { player.playUpcoming(shown, it); viewModel.showPlayerQueue(false) },
                                )
                            },
                            sourceName = PlaybackQueue.current(playback).let { playbackSourceName(it?.sourceType, it?.sourcePlaylistId, state.playlists) },
                            onSource = PlaybackQueue.current(playback)
                                .let { playbackSourcePlace(it?.sourceType, it?.sourcePlaylistId, state.playlists) }
                                ?.let { place -> { viewModel.open(place) } },
                            onArtist = { viewModel.openCollection(CollectionKind.ARTIST, it) },
                            onAlbum = { viewModel.openCollection(CollectionKind.ALBUM, it) },
                            onYear = { viewModel.openCollection(CollectionKind.YEAR, it.toString()) },
                            onMenu = { playerMenuTrack = playback.track },
                        )
                    }
                }
                // Last, so that messages show over the full player too. Below the bars, whose buttons stay in reach.
                SnackbarHost(snackbarHostState, Modifier.align(Alignment.TopCenter).padding(top = 60.dp))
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

    playerMenuTrack?.let { track ->
        val summaries by viewModel.playlistSummaries.collectAsState()
        val source = PlaybackQueue.current(playback)
        val sourceType = source?.sourceType ?: PlaybackSource.LIBRARY
        fun notify(message: String) {
            scope.launch { snackbarHostState.showBriefMessage(message) }
        }
        TrackMenuSheet(
            track = track,
            isFavorite = state.favorites.any { it.id == track.id },
            localPlaylists = state.localPlaylists,
            summaries = summaries,
            actions = if (track.isStreamed) streamedMenuActions(track, viewModel, sourceType, source?.sourcePlaylistId, ::notify) else TrackMenuActions(
                playNext = {
                    player.playNext(track, sourceType, source?.sourcePlaylistId)
                    notify("Sonará a continuación")
                },
                enqueue = {
                    player.enqueue(track, sourceType, source?.sourcePlaylistId)
                    notify("Añadida a la cola")
                },
                toggleFavorite = { viewModel.toggleFavorite(track) },
                addToPlaylist = { playlist ->
                    viewModel.addToPlaylist(listOf(track), playlist.id)
                    notify("Añadida a ${playlist.name}")
                },
                addToNewPlaylist = { viewModel.showDialog(AppDialog.CreatePlaylist(listOf(track))) },
                openArtist = { viewModel.openCollection(CollectionKind.ARTIST, it) },
                openAlbum = if (track.album.isBlank()) null else ({ viewModel.openCollection(CollectionKind.ALBUM, track.album.trim()) }),
                edit = { viewModel.showDialog(AppDialog.EditTrack(track)) },
                delete = { viewModel.showDialog(AppDialog.DeleteTrack(track)) },
            ),
            onDismiss = { playerMenuTrack = null },
            onTimer = { viewModel.showDialog(AppDialog.SleepTimer) },
            timerActive = playback.sleepTimerMode != SleepTimerMode.OFF,
        )
    }
    AppDialogs(viewModel, state, playback.sleepTimerMode, downloads, onImportPlaylist = { importPlaylist.launch(arrayOf("*/*")) })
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
