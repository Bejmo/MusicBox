package com.musicbox.app.ui.tracklist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.ui.components.BRIEF_MESSAGE_MS
import com.musicbox.app.ui.components.FastScroller
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.OptionsDialog
import com.musicbox.app.ui.components.ReorderHandle
import com.musicbox.app.ui.components.center
import com.musicbox.app.ui.components.rememberReorderState
import com.musicbox.app.ui.components.showBriefMessage
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.DestructiveRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Room below the last song, so that the search button does not cover its menu. */
private val SEARCH_BUTTON_SPACE = 88.dp

/** The list screen shared by library, favorites and playlists, with search, sort and selection. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackList(
    title: String,
    mode: TrackListMode,
    screenActive: Boolean,
    tracks: List<MusicTrack>,
    currentTrackId: String?,
    isPlaying: Boolean,
    snackbarHostState: SnackbarHostState,
    localPlaylists: List<MusicPlaylist>,
    actions: TrackListActions,
    bottomPlayer: @Composable () -> Unit,
    isRefreshing: Boolean = false,
    refreshEnabled: Boolean = true,
    refreshProgress: String = "",
    refreshMessage: String = "",
    emptyText: String = "Tus canciones descargadas aparecerán aquí",
) {
    val isPlaylist = mode == TrackListMode.LOCAL_PLAYLIST || mode == TrackListMode.YOUTUBE_PLAYLIST
    val state = rememberTrackListState(if (isPlaylist) TrackSort.ORIGINAL else TrackSort.RECENT)
    var sortDialog by remember { mutableStateOf(false) }
    var groupDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(state.searchVisible) {
        if (state.searchVisible) {
            withFrameNanos { }
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }
    BackHandler(enabled = screenActive && state.searchVisible) {
        state.closeSearch()
        keyboardController?.hide()
    }
    // Registered after the search one, so back leaves the selection first.
    BackHandler(enabled = screenActive && state.selectionMode) { state.clearSelection() }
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

    val visibleTracks = remember(tracks, state.query, state.sort) {
        TrackListOrganizer.visibleTracks(tracks, state.query, state.sort)
    }
    val groupedTracks = remember(visibleTracks, state.group) { TrackListOrganizer.groups(visibleTracks, state.group) }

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
        val index = TrackListOrganizer.rowIndex(groupedTracks, currentTrackId) ?: return@LaunchedEffect
        // The controls are the first item.
        listState.center(index + 1, animate)
    }

    val selectedIds = state.selectedIds.toSet()
    val selectedTracks = remember(tracks, selectedIds) { tracks.filter { it.id in selectedIds } }
    val allVisibleSelected = visibleTracks.isNotEmpty() && visibleTracks.all { it.id in selectedIds }
    val canRemove = mode == TrackListMode.LOCAL_PLAYLIST

    /** The song is already in sight, so the list stays where it is. */
    fun playRow(track: MusicTrack) {
        followedTrackId = track.id
        actions.play(track)
    }

    fun rowActions(track: MusicTrack) = TrackRowActions(
        click = { if (state.selectionMode) state.toggle(track.id) else playRow(track) },
        longClick = { state.select(track.id) },
        play = { playRow(track) },
        playNext = { actions.playNext(track) },
        enqueue = { actions.enqueue(track) },
        swipeEnqueue = {
            actions.enqueue(track)
            scope.launch { snackbarHostState.showBriefMessage("Añadida a la cola") }
        },
        edit = { actions.edit(track) },
        removeFromPlaylist = if (canRemove) ({ actions.removeFromPlaylist(listOf(track)) }) else null,
        select = { state.select(track.id) },
    )

    val listContent: @Composable BoxScope.() -> Unit = {
        if (tracks.isEmpty()) {
            EmptyList(emptyText)
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 4.dp, bottom = SEARCH_BUTTON_SPACE)) {
                item(key = "list-controls", contentType = "controls") {
                    Column {
                        val matches = if (state.query.isBlank()) null else "${visibleTracks.size} coincidencias"
                        if (mode == TrackListMode.LIBRARY) {
                            Text(listOfNotNull(title, matches).joinToString(" · "), color = Color.LightGray, modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 6.dp, bottom = 6.dp))
                        } else {
                            TrackListHeader(
                                tracks = tracks,
                                canPlay = visibleTracks.isNotEmpty(),
                                onPlay = { actions.play(groupedTracks.first().second.first()) },
                                onShuffle = {
                                    actions.shufflePlay(tracks.filter { it.id != currentTrackId }.randomOrNull() ?: tracks.random())
                                },
                            )
                            matches?.let { Text(it, color = Color.LightGray, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)) }
                        }
                        if (state.actionMessage.isNotBlank()) Text(state.actionMessage, color = Color.LightGray, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
                    }
                }
                if (visibleTracks.isEmpty()) {
                    item(key = "no-search-results", contentType = "empty") { Text("No hay coincidencias", color = Color.Gray, modifier = Modifier.padding(16.dp)) }
                }
                groupedTracks.forEach { (groupTitle, groupTracks) ->
                    if (groupTitle.isNotBlank()) {
                        item(key = "group-$groupTitle", contentType = "group") {
                            Text(groupTitle, style = MaterialTheme.typography.titleSmall, color = AppAccent, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp))
                        }
                    }
                    itemsIndexed(groupTracks, key = { _, track -> track.id }, contentType = { _, _ -> "track" }) { index, track ->
                        val reorder = rememberReorderState(track.id)
                        val showHandle = state.reorderMode && canRemove && state.canDragRows && !state.selectionMode
                        TrackRow(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            selectionMode = state.selectionMode,
                            selected = track.id in selectedIds,
                            dragging = reorder.isDragging,
                            actions = rowActions(track),
                            modifier = Modifier.animateItem(),
                            reorderHandle = if (!showHandle) null else ({
                                ReorderHandle(
                                    state = reorder,
                                    listState = listState,
                                    itemKey = track.id,
                                    index = index,
                                    itemCount = groupTracks.size,
                                    stepHeight = TRACK_ROW_HEIGHT,
                                    scrollFraction = 0.5f,
                                    label = "Mantén pulsado y arrastra para reordenar",
                                    onMove = { steps -> actions.moveTrack(track, steps) },
                                )
                            }),
                        )
                    }
                }
            }
        }
        if (tracks.isNotEmpty() && !state.selectionMode) {
            SearchButton(state.searchVisible, state::toggleSearch, Modifier.align(Alignment.BottomEnd).padding(16.dp))
        }
        if (tracks.isNotEmpty()) FastScroller(listState, Modifier.align(Alignment.CenterEnd))
    }

    Column(Modifier.fillMaxSize()) {
        if (state.searchVisible && tracks.isNotEmpty()) {
            OutlinedTextField(
                value = state.query,
                onValueChange = { state.query = it },
                modifier = Modifier.focusRequester(searchFocusRequester).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                label = { Text("Buscar título, artista, álbum o año") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
            )
        }
        if (mode == TrackListMode.YOUTUBE_PLAYLIST) {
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
                onRemoveFromPlaylist = if (!canRemove) null else ({
                    actions.removeFromPlaylist(selectedTracks)
                    state.actionMessage = ""
                    state.clearSelection()
                }),
                onDelete = { confirmDelete = true },
            )
        } else {
            TrackListToolbar(
                mode = mode,
                reorderMode = state.reorderMode,
                actions = actions,
                onSelect = {
                    state.clearSelection()
                    state.select()
                },
                onToggleReorder = {
                    if (state.toggleReorderMode()) {
                        scope.launch { snackbarHostState.showBriefMessage("Mantén pulsada el asa y arrastra para reordenar") }
                    }
                },
                onSort = { sortDialog = true },
                onGroup = { groupDialog = true },
            )
        }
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
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminar canciones") },
            text = { Text("Se eliminarán ${selectedTracks.size} canciones de la biblioteca y de las playlists locales. Las playlists de YouTube las recuperarán al sincronizarse.") },
            confirmButton = {
                Button(onClick = {
                    actions.delete(selectedTracks)
                    state.clearSelection()
                    confirmDelete = false
                }, colors = ButtonDefaults.buttonColors(containerColor = DestructiveRed)) { Text("Eliminar") }
            },
            dismissButton = { Button(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun SearchButton(searchVisible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = if (searchVisible) "Cerrar búsqueda" else "Buscar canciones"
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = label },
        containerColor = AppAccent,
        contentColor = Color.White,
    ) {
        MusicBoxIcon(if (searchVisible) MusicBoxIcon.Close else MusicBoxIcon.Search, size = 26.dp)
    }
}

/** Scrollable so that pull-to-refresh also works without songs. */
@Composable
private fun EmptyList(message: String) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().heightIn(min = maxHeight), contentAlignment = Alignment.Center) {
            Text(message, style = MaterialTheme.typography.bodyLarge, color = Color.LightGray)
        }
    }
}
