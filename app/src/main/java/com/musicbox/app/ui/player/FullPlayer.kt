package com.musicbox.app.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.lyrics.LyricsContent
import com.musicbox.app.lyrics.LyricsState
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.player.TrackNeighbors
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.EmptyState
import com.musicbox.app.ui.components.isLowAndWide
import com.musicbox.app.ui.lyrics.CurrentVerse
import com.musicbox.app.ui.lyrics.LyricsActions
import com.musicbox.app.ui.queue.QueueActions
import com.musicbox.app.ui.queue.UpcomingSongs
import kotlinx.coroutines.flow.StateFlow

private val COMPACT_HEADER_HEIGHT = 72.dp
private val SIDE_PADDING = 24.dp
private val MAX_ARTWORK_SIZE = 400.dp

/**
 * Cover, track details and controls over a gradient of the cover color, with the queue as a panel
 * that is pulled up from the bottom and leaves a compact header on top.
 * Dragging down closes the sheet; dragging up opens the queue.
 */
@Composable
internal fun FullPlayer(
    playback: PlaybackState,
    neighbors: TrackNeighbors?,
    position: StateFlow<Long>,
    sheet: PlayerSheetState,
    actions: PlayerActions,
    isFavorite: Boolean,
    onFavorite: (MusicTrack) -> Unit,
    download: StreamDownload,
    lyrics: LyricsState,
    verseVisible: Boolean,
    lyricsActions: LyricsActions,
    queueVisible: Boolean,
    onQueueVisibleChange: (Boolean) -> Unit,
    queueActions: QueueActions,
    upcoming: UpcomingSongs?,
    /** Name of the list the song comes from. */
    sourceName: String,
    /** Opens it; null when it has no screen. */
    onSource: (() -> Unit)?,
    onArtist: (String) -> Unit,
    onAlbum: (String) -> Unit,
    onYear: (Int) -> Unit,
    onMenu: () -> Unit,
) {
    val track = playback.track
    if (track == null) {
        EmptyState("Reproduce una canción para abrir el reproductor")
        return
    }
    val dragThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    val currentOnSettle by rememberUpdatedState(actions.settle)
    val currentOnQueueVisibleChange by rememberUpdatedState(onQueueVisibleChange)
    val scope = rememberCoroutineScope()
    val queueSheet = remember { QueueSheetState(scope, queueVisible) }
    LaunchedEffect(queueVisible) {
        if (queueSheet.targetOpen != queueVisible) queueSheet.settle(queueVisible)
    }
    fun setQueueOpen(open: Boolean, velocityY: Float = 0f) {
        queueSheet.settle(open, velocityY)
        currentOnQueueVisibleChange(open)
    }
    fun releaseQueue(velocityY: Float) {
        val open = sheetOpensOnRelease(queueSheet.progress, velocityY, queueSheet.travel, queueSheet.targetOpen, dragThreshold)
        setQueueOpen(open, velocityY)
    }
    // Upwards pulls the queue once the player is fully open; otherwise the player sheet moves.
    val dragState = rememberDraggableState { delta ->
        if (queueSheet.progress > 0f || (delta < 0f && sheet.progress >= 1f)) {
            queueSheet.dragBy(delta)
        } else {
            sheet.dragBy(delta)
        }
    }
    val queueShown by remember { derivedStateOf { queueSheet.progress > 0f } }
    val queueCovers by remember { derivedStateOf { queueSheet.progress > 0.5f } }
    val coverColor = rememberCoverColor(track)
    val navigationBar = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawCoverGradient(coverColor.value, bottom = navigationBar.toFloat())
            // The queue panel goes on under the navigation bar.
            drawRect(queuePanelColor(queueSheet.progress), Offset(0f, size.height), Size(size.width, navigationBar.toFloat()))
        },
    ) {
        val controls = actions.withHaptics()
        Column(
            modifier = Modifier.fillMaxSize()
                .graphicsLayer { alpha = (1f - queueSheet.progress * 2f).coerceIn(0f, 1f) }
                .then(if (queueCovers) Modifier.clearAndSetSemantics {} else Modifier)
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity ->
                        if (queueSheet.progress > 0f) {
                            releaseQueue(velocity)
                        } else if (sheet.progress < 1f) {
                            currentOnSettle(sheetOpensOnRelease(sheet.progress, velocity, sheet.travel, wasOpen = true, dragThreshold), velocity)
                        } else if (velocity <= -FLING_VELOCITY) {
                            setQueueOpen(true, velocity)
                        }
                    },
                )
                .padding(bottom = QUEUE_TAB_HEIGHT),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val topBar: @Composable () -> Unit = { PlayerTopBar(sourceName, onSource, onClose = { currentOnSettle(false, 0f) }, onMenu = onMenu) }
            val synced = lyrics.content as? LyricsContent.Synced
            val cover: @Composable (Modifier) -> Unit = { modifier ->
                BoxWithConstraints(modifier.padding(vertical = 8.dp)) {
                    val artworkSize = min(min(maxWidth - SIDE_PADDING * 2, maxHeight), MAX_ARTWORK_SIZE)
                    SwipeableTrack(playback, neighbors, controls, Modifier.fillMaxSize()) { shown ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Artwork(shown, artworkSize.value.toInt(), corner = 16.dp) }
                    }
                }
            }
            val verse: @Composable (Modifier) -> Unit = { modifier ->
                if (verseVisible && synced != null) CurrentVerse(synced.lines, lyrics.offsetMs, position, modifier)
            }
            val details: @Composable () -> Unit = { TrackDetails(track, isFavorite, onFavorite, download, onArtist, onAlbum, onYear) }
            val secondary: @Composable () -> Unit = {
                SecondaryControls(playback, controls, verseAvailable = synced != null, verseVisible, lyricsActions)
            }
            if (isLowAndWide()) {
                // The bar, the cover and the verse on one side, and the rest on the other.
                Row(Modifier.weight(1f).fillMaxWidth().padding(end = SIDE_PADDING), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        topBar()
                        // Clipped, so that the covers do not slide over the other side.
                        cover(Modifier.weight(1f).fillMaxWidth().clipToBounds())
                        if (verseVisible && synced != null) VerseSlot(Modifier.padding(start = SIDE_PADDING), verse)
                    }
                    Column(
                        Modifier.weight(1.4f).verticalScroll(rememberScrollState()).padding(start = SIDE_PADDING),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        details()
                        SeekBar(track, position, actions.seekTo)
                        PlaybackControls(playback, controls, playSize = 56.dp)
                        secondary()
                    }
                }
            } else {
                topBar()
                // The cover takes whatever height the details and controls leave. Not clipped, so that the
                // covers slide up to the edges of the screen.
                cover(Modifier.weight(1f).fillMaxWidth())
                Column(Modifier.padding(horizontal = SIDE_PADDING).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    details()
                    VerseSlot(Modifier.padding(top = 4.dp), verse)
                    SeekBar(track, position, actions.seekTo)
                    PlaybackControls(playback, controls)
                    secondary()
                }
            }
        }
        if (queueShown) {
            TrackBar(
                playback = playback,
                neighbors = neighbors,
                actions = actions,
                modifier = Modifier.height(COMPACT_HEADER_HEIGHT)
                    .graphicsLayer { alpha = (queueSheet.progress * 2f - 1f).coerceIn(0f, 1f) }
                    .draggable(state = dragState, orientation = Orientation.Vertical, onDragStopped = { releaseQueue(it) })
                    .clickable(onClickLabel = "Cerrar la cola") { setQueueOpen(false) }
                    .padding(horizontal = 14.dp),
            )
        }
        PlayerQueuePanel(
            playback = playback,
            next = neighbors?.next,
            upcoming = upcoming,
            sheet = queueSheet,
            actions = queueActions,
            onRelease = ::releaseQueue,
            onOpenChange = { setQueueOpen(it) },
            modifier = Modifier.fillMaxSize().padding(top = COMPACT_HEADER_HEIGHT),
        )
    }
}
