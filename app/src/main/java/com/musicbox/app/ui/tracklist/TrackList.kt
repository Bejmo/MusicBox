package com.musicbox.app.ui.tracklist

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistGap
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.data.songIndex
import com.musicbox.app.download.DownloadQueue
import com.musicbox.app.ui.components.BRIEF_MESSAGE_MS
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.FastScroller
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.OptionsDialog
import com.musicbox.app.ui.components.ReorderHandle
import com.musicbox.app.ui.components.SearchTopBar
import com.musicbox.app.ui.components.center
import com.musicbox.app.ui.components.rememberReorderState
import com.musicbox.app.ui.components.showBriefMessage
import com.musicbox.app.ui.components.totalSizeBytes
import com.musicbox.app.ui.dialogs.DeleteTracksDialog
import com.musicbox.app.ui.player.rememberCoverColor
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Kept by each row and not by the list, so that the header reaches the edges. */
private val ROW_PADDING = PaddingValues(start = 8.dp, end = 4.dp)

/** Share of the header that has to scroll away for the bar to show the name. */
private const val TITLE_THRESHOLD = 0.6f

/**
 * The list screen shared by library, favorites, playlists, artists and albums, with search, sort and selection.
 *
 * @param sourceName the service that a playlist is synchronized with.
 * @param gaps the songs of the playlist that are not in the library.
 * @param downloads tells how the ones chosen for the [gaps] go.
 * @param tabs shown under the title of the library.
 * @param onSettings set in the library.
 * @param onBack set in the lists opened from another screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackList(
    title: String,
    mode: TrackListMode,
    screenActive: Boolean,
    tracks: List<MusicTrack>,
    currentTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    snackbarHostState: SnackbarHostState,
    localPlaylists: List<MusicPlaylist>,
    playlistSummaries: Map<String, PlaylistSummary>,
    actions: TrackListActions,
    bottomPlayer: @Composable () -> Unit,
    sourceName: String? = null,
    /** Takes the place of the cover of the first song. */
    customCover: MusicTrack? = null,
    gaps: List<PlaylistGap> = emptyList(),
    downloads: DownloadQueue = DownloadQueue(),
    tabs: (@Composable () -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    isRefreshing: Boolean = false,
    refreshEnabled: Boolean = true,
    refreshProgress: String = "",
    refreshMessage: String = "",
    emptyText: String = "Tus canciones descargadas aparecerán aquí",
) {
    val hasHeader = mode != TrackListMode.LIBRARY
    val state = rememberTrackListState(if (hasHeader && mode != TrackListMode.FAVORITES) TrackSort.ORIGINAL else TrackSort.RECENT)
    var sortDialog by remember { mutableStateOf(false) }
    var groupDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var menuTrack by remember { mutableStateOf<MusicTrack?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    LaunchedEffect(refreshMessage) {
        if (refreshMessage.isNotBlank()) {
            snackbarHostState.showBriefMessage(refreshMessage)
            actions.refreshMessageShown()
        }
    }
    LaunchedEffect(state.actionMessage) {
        if (state.actionMessage.isNotBlank()) {
            delay(BRIEF_MESSAGE_MS)
            state.actionMessage = ""
        }
    }
    LaunchedEffect(state.sort, state.group, state.query, state.selectionMode) {
        if (!state.canDragRows || state.selectionMode) state.reorderMode = false
    }

    val index = remember(tracks) { songIndex(tracks) }
    val visibleTracks = remember(tracks, state.query, state.sort) {
        TrackListOrganizer.visibleTracks(tracks, state.query, state.sort, index)
    }
    val groupedTracks = remember(visibleTracks, state.group) { TrackListOrganizer.groups(visibleTracks, state.group) }
    val onlyMissing = state.onlyMissing && gaps.isNotEmpty()
    val visibleGaps = remember(gaps, state.query) { TrackListOrganizer.matchingGaps(gaps, state.query) }
    val rows = remember(groupedTracks, visibleGaps, onlyMissing, state.canDragRows) {
        TrackListOrganizer.rows(if (onlyMissing) emptyList() else groupedTracks, visibleGaps, gapsInPlace = state.canDragRows)
    }

    // Saved, so that a song that changed while another screen was open is also followed on return.
    var followedTrackId by rememberSaveable { mutableStateOf(currentTrackId) }
    // On return the list opens at the song; only a change in sight moves it there.
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(currentTrackId, tracks.isEmpty()) {
        if (tracks.isEmpty()) return@LaunchedEffect
        val animate = opened
        opened = true
        if (currentTrackId == followedTrackId) return@LaunchedEffect
        // Restoring the last session is not a song change.
        val changed = followedTrackId != null
        followedTrackId = currentTrackId
        if (!changed || currentTrackId == null || state.selectionMode || state.reorderMode) return@LaunchedEffect
        val index = TrackListOrganizer.rowIndex(rows, currentTrackId) ?: return@LaunchedEffect
        // The controls are the first item.
        listState.center(index + 1, animate)
    }

    val selectedIds = state.selectedIds.toSet()
    val selectedTracks = remember(tracks, selectedIds) { tracks.filter { it.id in selectedIds } }
    val allVisibleSelected = visibleTracks.isNotEmpty() && visibleTracks.all { it.id in selectedIds }
    val canRemove = mode == TrackListMode.LOCAL_PLAYLIST

    fun notify(message: String) {
        scope.launch { snackbarHostState.showBriefMessage(message) }
    }

    /** The song is already in sight, so the list stays where it is. */
    fun playRow(track: MusicTrack) {
        followedTrackId = track.id
        actions.play(track)
    }

    fun playAll() = actions.play(groupedTracks.first().second.first())

    fun shuffleAll() = actions.shufflePlay(tracks.filter { it.id != currentTrackId }.randomOrNull() ?: tracks.random())

    fun toggleReorder() {
        if (state.toggleReorderMode()) notify("Mantén pulsada el asa y arrastra para reordenar")
    }

    fun rowActions(track: MusicTrack) = TrackRowActions(
        click = { if (state.selectionMode) state.toggle(track.id) else playRow(track) },
        longClick = { state.select(track.id) },
        swipeEnqueue = {
            actions.enqueue(track)
            notify("Añadida a la cola")
        },
        openMenu = { menuTrack = track },
    )

    val cover = customCover ?: remember(tracks) { tracks.firstOrNull { it.artworkUri != null } ?: tracks.firstOrNull() }
    val noColor = remember { mutableStateOf(AppBackground) }
    val headerColor = if (hasHeader && cover != null) rememberCoverColor(cover) else noColor
    // Kept here and not in the header, which leaves the list when scrolling.
    val sizeBytes by produceState(0L, tracks) { if (hasHeader) value = withContext(Dispatchers.IO) { totalSizeBytes(tracks) } }
    val headerVisible = hasHeader && !state.search.visible
    var headerHeight by remember { mutableIntStateOf(1) }
    // Read while drawing, so that scrolling does not recompose.
    val headerGone by remember(headerVisible) {
        derivedStateOf {
            when {
                !headerVisible || listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset.toFloat() / headerHeight).coerceIn(0f, 1f)
            }
        }
    }
    val titleShown by remember(hasHeader) { derivedStateOf { !hasHeader || headerGone > TITLE_THRESHOLD } }
    val titleAlpha by animateFloatAsState(if (titleShown) 1f else 0f, label = "list-title")

    val controls: @Composable () -> Unit = {
        if (headerVisible) {
            Box(Modifier.onSizeChanged { headerHeight = it.height.coerceAtLeast(1) }) {
                TrackListHeader(
                    title = title,
                    mode = mode,
                    tracks = tracks,
                    cover = cover,
                    color = headerColor,
                    onPlay = ::playAll,
                    onShuffle = ::shuffleAll,
                    canPlay = visibleTracks.isNotEmpty(),
                    sourceName = sourceName,
                    missingCount = gaps.size,
                    sizeBytes = sizeBytes,
                ) {
                    if (mode == TrackListMode.SYNCED_PLAYLIST) {
                        BarButton(MusicBoxIcon.Refresh, "Actualizar playlist", actions.refreshPlaylist, tint = Color.LightGray, enabled = refreshEnabled)
                    }
                    if (mode == TrackListMode.LOCAL_PLAYLIST) {
                        BarButton(MusicBoxIcon.Add, "Añadir canciones", actions.addTracks, tint = Color.LightGray)
                        BarButton(
                            MusicBoxIcon.DragHandle,
                            if (state.reorderMode) "Terminar de reordenar" else "Reordenar canciones",
                            onClick = ::toggleReorder,
                            tint = if (state.reorderMode) AppAccent else Color.LightGray,
                            enabled = tracks.size + gaps.size > 1,
                        )
                    }
                    BarButton(MusicBoxIcon.Sort, "Ordenar", onClick = { sortDialog = true }, tint = Color.LightGray, enabled = tracks.isNotEmpty())
                }
            }
        } else if (!hasHeader && !state.search.visible) {
            LibraryControls(state.orderLabel, visibleTracks.isNotEmpty(), onSort = { sortDialog = true }, onPlay = ::playAll, onShuffle = ::shuffleAll)
        }
        if (gaps.isNotEmpty() && !state.selectionMode && !state.reorderMode) {
            TextButton(onClick = { state.onlyMissing = !onlyMissing }, Modifier.padding(start = 4.dp)) {
                Text(if (onlyMissing) "Ver todas las canciones" else "Ver solo las que faltan")
            }
        }
        val matchCount = visibleGaps.size + if (onlyMissing) 0 else visibleTracks.size
        if (state.query.isNotBlank() && matchCount > 0) {
            val matches = if (matchCount == 1) "1 coincidencia" else "$matchCount coincidencias"
            Text(matches, color = Color.LightGray, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
        if (state.actionMessage.isNotBlank()) {
            Text(state.actionMessage, color = Color.LightGray, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
    }

    val listContent: @Composable BoxScope.() -> Unit = {
        if (tracks.isEmpty() && !hasHeader) {
            EmptyList(emptyText)
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
                item(key = "list-controls", contentType = "controls") { Column { controls() } }
                if (rows.isEmpty()) {
                    item(key = "no-songs", contentType = "empty") {
                        Text(if (tracks.isEmpty() && gaps.isEmpty()) emptyText else "No hay coincidencias", color = Color.LightGray, modifier = Modifier.padding(16.dp))
                    }
                }
                itemsIndexed(rows, key = { _, row -> row.key }, contentType = { _, row -> row::class }) { index, row ->
                    val reorder = rememberReorderState(row.key)
                    val showHandle = state.reorderMode && canRemove && state.canDragRows && !state.selectionMode
                    val handle: (@Composable () -> Unit)? = if (!showHandle) null else ({
                        ReorderHandle(
                            state = reorder,
                            listState = listState,
                            itemKey = row.key,
                            index = index,
                            itemCount = rows.size,
                            stepHeight = TRACK_ROW_HEIGHT,
                            scrollFraction = 0.5f,
                            label = "Mantén pulsado y arrastra para reordenar",
                            onMove = { steps -> actions.moveEntry(row.key, steps) },
                        )
                    })
                    when (row) {
                        is TrackListRow.GroupTitle ->
                            Text(row.title, style = MaterialTheme.typography.titleSmall, color = AppAccent, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
                        is TrackListRow.Song -> TrackRow(
                            track = row.track,
                            isCurrent = row.track.id == currentTrackId,
                            isPlaying = isPlaying,
                            selectionMode = state.selectionMode,
                            selected = row.track.id in selectedIds,
                            dragging = reorder.isDragging,
                            actions = rowActions(row.track),
                            modifier = Modifier.animateItem().padding(ROW_PADDING),
                            reorderHandle = handle,
                        )
                        is TrackListRow.Gap -> {
                            val missing = row.gap.track
                            MissingTrackRow(
                                missing = missing,
                                request = missing.chosenId?.let { downloads[it] },
                                enabled = !state.selectionMode && !state.reorderMode,
                                dragging = reorder.isDragging,
                                onFind = { actions.findMissing(missing) },
                                onCancelDownload = { actions.cancelDownload(it.id) },
                                // Synchronizing would bring it back.
                                onRemove = if (canRemove) ({ actions.removeMissing(missing) }) else null,
                                modifier = Modifier.animateItem().padding(ROW_PADDING),
                                reorderHandle = handle,
                            )
                        }
                    }
                }
            }
        }
        if (tracks.isNotEmpty() || gaps.isNotEmpty()) FastScroller(listState, Modifier.align(Alignment.CenterEnd))
    }

    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    Column(Modifier.fillMaxSize()) {
        SearchTopBar(
            title = title,
            search = state.search,
            searchHint = "Título, artista, álbum o año",
            active = screenActive,
            // The same color the header has where it goes under the bar, up to the edge of the screen.
            modifier = Modifier.drawBehind {
                if (hasHeader) {
                    val color = lerp(headerColor.value, AppBackground, headerGone)
                    drawRect(color, Offset(0f, -statusBar), Size(size.width, size.height + statusBar))
                }
            },
            titleAlpha = { titleAlpha },
            tabs = tabs,
            canSearch = tracks.isNotEmpty() || gaps.isNotEmpty(),
            onBack = onBack,
            onSettings = onSettings,
        ) { close ->
            TrackListMenu(
                mode = mode,
                hasTracks = tracks.isNotEmpty(),
                canRefresh = refreshEnabled,
                actions = actions,
                onSelect = {
                    state.clearSelection()
                    state.select()
                },
                onSort = { sortDialog = true },
                onGroup = { groupDialog = true },
                onClose = close,
            )
        }
        // Registered after the one of the search, so back leaves the selection or the reordering first.
        BackHandler(enabled = screenActive && (state.selectionMode || state.reorderMode)) {
            if (state.selectionMode) state.clearSelection() else state.reorderMode = false
        }
        if (mode == TrackListMode.SYNCED_PLAYLIST) {
            // Not PullToRefreshBox: a pull that cannot start a refresh would leave its indicator stuck.
            val pullState = rememberPullToRefreshState()
            Box(
                Modifier.weight(1f).fillMaxWidth().pullToRefresh(
                    isRefreshing = isRefreshing,
                    state = pullState,
                    enabled = refreshEnabled || isRefreshing,
                    onRefresh = actions.refreshPlaylist,
                ),
            ) {
                listContent()
                PullToRefreshDefaults.Indicator(state = pullState, isRefreshing = isRefreshing, modifier = Modifier.align(Alignment.TopCenter))
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth()) { listContent() }
        }
        if (refreshProgress.isNotBlank()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = AppAccent)
            Text(
                refreshProgress,
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }
        bottomPlayer()
        if (state.selectionMode) {
            SelectionBar(
                selectedCount = state.selectedIds.size,
                allVisibleSelected = allVisibleSelected,
                hasSelection = selectedTracks.isNotEmpty(),
                localPlaylists = localPlaylists,
                onToggleAll = {
                    val visibleIds = visibleTracks.map { it.id }
                    if (allVisibleSelected) state.unselect(visibleIds.toSet()) else state.selectAll(visibleIds)
                },
                onClose = state::clearSelection,
                onEnqueue = {
                    selectedTracks.forEach(actions.enqueue)
                    state.actionMessage = "Añadidas a la cola"
                },
                onAddToPlaylist = { playlist ->
                    actions.addToPlaylist(selectedTracks, playlist.id)
                    state.actionMessage = "Añadidas a ${playlist.name}"
                },
                onAddToNewPlaylist = { actions.addToNewPlaylist(selectedTracks) },
                onRemoveFromPlaylist = if (!canRemove) null else ({
                    actions.removeFromPlaylist(selectedTracks)
                    state.actionMessage = ""
                    state.clearSelection()
                }),
                onDelete = { confirmDelete = true },
            )
        }
    }

    menuTrack?.let { opened ->
        // The one in the list has the latest data.
        val track = tracks.firstOrNull { it.id == opened.id } ?: opened
        TrackMenuSheet(
            track = track,
            isFavorite = track.id in favoriteIds,
            localPlaylists = localPlaylists,
            summaries = playlistSummaries,
            actions = actions.menuActions(
                track,
                ::notify,
                removeFromPlaylist = if (canRemove) ({ actions.removeFromPlaylist(listOf(track)) }) else null,
                select = if (state.selectionMode) null else ({ state.select(track.id) }),
            ),
            onDismiss = { menuTrack = null },
        )
    }
    if (sortDialog) {
        OptionsDialog("Ordenar por", TrackSort.entries, state.sort, TrackSort::label, onSelect = {
            state.sortBy(it)
            sortDialog = false
        }, onDismiss = { sortDialog = false })
    }
    if (groupDialog) {
        OptionsDialog("Agrupar por", TrackGroup.entries, state.group, TrackGroup::label, onSelect = {
            state.groupBy(it)
            groupDialog = false
        }, onDismiss = { groupDialog = false })
    }
    if (confirmDelete) {
        DeleteTracksDialog(selectedTracks, onDelete = {
            actions.delete(selectedTracks)
            state.clearSelection()
            confirmDelete = false
        }, onDismiss = { confirmDelete = false })
    }
}

/** Options of the whole list. */
@Composable
private fun TrackListMenu(
    mode: TrackListMode,
    hasTracks: Boolean,
    canRefresh: Boolean,
    actions: TrackListActions,
    onSelect: () -> Unit,
    onSort: () -> Unit,
    onGroup: () -> Unit,
    onClose: () -> Unit,
) {
    @Composable
    fun option(label: String, enabled: Boolean = true, action: () -> Unit) = DropdownMenuItem(text = { Text(label) }, enabled = enabled, onClick = {
        onClose()
        action()
    })
    if (mode == TrackListMode.LIBRARY) option("Importar audio", action = actions.importAudio)
    if (mode == TrackListMode.LOCAL_PLAYLIST) option("Añadir canciones", action = actions.addTracks)
    if (hasTracks) {
        option("Seleccionar canciones", action = onSelect)
        option("Ordenar por", action = onSort)
        option("Agrupar por", action = onGroup)
        if (mode == TrackListMode.LIBRARY && canRefresh) option("Actualizar metadatos", action = actions.refreshMetadata)
    }
    when (mode) {
        TrackListMode.LIBRARY, TrackListMode.FAVORITES, TrackListMode.COLLECTION -> Unit
        TrackListMode.LOCAL_PLAYLIST -> {
            option("Exportar a un archivo", enabled = hasTracks, action = actions.exportPlaylist)
            option("Cambiar portada", action = actions.changeCover)
            option("Renombrar playlist", action = actions.renamePlaylist)
            option("Eliminar playlist", action = actions.deletePlaylist)
        }
        TrackListMode.SYNCED_PLAYLIST -> {
            option("Actualizar metadatos", action = actions.refreshMetadata)
            option("Exportar a un archivo", enabled = hasTracks, action = actions.exportPlaylist)
            option("Cambiar portada", action = actions.changeCover)
            // Not while its download goes on changing it.
            option("Convertir en playlist local", enabled = canRefresh, action = actions.unlinkPlaylist)
            option("Quitar playlist de MusicBox", action = actions.deletePlaylist)
        }
    }
}

/** Scrollable, for screens where the text does not fit. */
@Composable
private fun EmptyList(message: String) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().heightIn(min = maxHeight), contentAlignment = Alignment.Center) {
            Text(message, style = MaterialTheme.typography.bodyLarge, color = Color.LightGray)
        }
    }
}
