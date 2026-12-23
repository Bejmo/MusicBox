package com.musicbox.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

private enum class TrackSort { ORIGINAL, TITLE, ARTIST, ALBUM, YEAR, DURATION, RECENT }
private enum class TrackGroup { NONE, ARTIST, ALBUM, YEAR }

@Composable
private fun SelectionAction(
    icon: MusicBoxIcon,
    label: String,
    enabled: Boolean,
    tint: Color = AppAccent,
    onClick: () -> Unit,
) {
    Column(
        Modifier.size(78.dp, 62.dp).clip(RoundedCornerShape(14.dp))
            .background(AppBackground.copy(alpha = if (enabled) 0.6f else 0.25f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        MusicBoxIcon(icon, tint = if (enabled) tint else Color.Gray, size = 22.dp)
        Text(label, color = if (enabled) Color.White else Color.Gray, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun <T> OptionsDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = option == selected, role = Role.RadioButton) { onSelect(option) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(label(option), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackList(
    title: String,
    mode: TrackListMode,
    screenActive: Boolean = true,
    tracks: List<MusicTrack>,
    currentTrackId: String? = null,
    localPlaylists: List<MusicPlaylist>,
    bottomPlayer: @Composable () -> Unit,
    onImportAudio: () -> Unit = {},
    onAddTracks: () -> Unit = {},
    onRefreshPlaylist: () -> Unit = {},
    isRefreshing: Boolean = false,
    refreshMessage: String = "",
    onRefreshMessageShown: () -> Unit = {},
    onRenamePlaylist: () -> Unit = {},
    onDeletePlaylist: () -> Unit = {},
    onPlay: (MusicTrack) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onEnqueue: (MusicTrack) -> Unit,
    onEdit: (MusicTrack) -> Unit,
    onDelete: (List<MusicTrack>) -> Unit,
    onAddToPlaylist: (List<MusicTrack>, String) -> Unit,
    allowReorder: Boolean = false,
    allowRemoveFromPlaylist: Boolean = false,
    onMoveTrack: suspend (MusicTrack, Int) -> Unit = { _, _ -> },
    onRemoveFromPlaylist: (List<MusicTrack>) -> Unit = {},
    emptyText: String = "Tus canciones descargadas aparecerán aquí",
) {
    var searchVisible by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(if (allowReorder) TrackSort.ORIGINAL else TrackSort.RECENT) }
    var group by remember { mutableStateOf(TrackGroup.NONE) }
    var selectionMode by remember { mutableStateOf(false) }
    var reorderMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var sortDialog by remember { mutableStateOf(false) }
    var groupDialog by remember { mutableStateOf(false) }
    var playlistMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var actionMessage by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val reorderMutex = remember { Mutex() }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(searchVisible) {
        if (searchVisible) {
            withFrameNanos { }
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }
    BackHandler(enabled = screenActive && searchVisible) {
        searchVisible = false
        query = ""
        keyboardController?.hide()
    }
    LaunchedEffect(refreshMessage) {
        if (refreshMessage.isNotBlank()) {
            snackbarHostState.showSnackbar(refreshMessage)
            onRefreshMessageShown()
        }
    }
    LaunchedEffect(sort, group, query, selectionMode) {
        if (sort != TrackSort.ORIGINAL || group != TrackGroup.NONE || query.isNotBlank() || selectionMode) {
            reorderMode = false
        }
    }

    val visibleTracks = remember(tracks, query, sort) {
        tracks.filter { track ->
            val term = query.trim().lowercase()
            term.isEmpty() || listOf(track.title, track.artist, track.album, track.year?.toString().orEmpty())
                .any { it.lowercase().contains(term) }
        }.let { filtered ->
            when (sort) {
                TrackSort.ORIGINAL -> filtered
                TrackSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
                TrackSort.ARTIST -> filtered.sortedWith(compareBy<MusicTrack> { it.artist.lowercase() }.thenBy { it.title.lowercase() })
                TrackSort.ALBUM -> filtered.sortedWith(compareBy<MusicTrack> { it.album.lowercase() }.thenBy { it.title.lowercase() })
                TrackSort.YEAR -> filtered.sortedWith(compareBy<MusicTrack> { it.year ?: Int.MAX_VALUE }.thenBy { it.title.lowercase() })
                TrackSort.DURATION -> filtered.sortedBy { it.durationMs }
                TrackSort.RECENT -> filtered.sortedByDescending { it.addedAt }
            }
        }
    }
    val groupedTracks = remember(visibleTracks, group) {
        when (group) {
            TrackGroup.NONE -> listOf("" to visibleTracks)
            TrackGroup.ARTIST -> visibleTracks.groupBy { it.artist.ifBlank { "Artista desconocido" } }.toList()
            TrackGroup.ALBUM -> visibleTracks.groupBy { it.album.ifBlank { "Álbum desconocido" } }.toList()
            TrackGroup.YEAR -> visibleTracks.groupBy { it.year?.toString() ?: "Año desconocido" }.toList()
        }
    }
    val selectedIdsSnapshot = selectedIds.toSet()
    val selectedVisibleTracks = remember(visibleTracks, selectedIdsSnapshot) { visibleTracks.filter { it.id in selectedIdsSnapshot } }
    val selectedTracks = remember(tracks, selectedIdsSnapshot) { tracks.filter { it.id in selectedIdsSnapshot } }

    Column(Modifier.fillMaxSize()) {
      if (searchVisible && tracks.isNotEmpty()) {
          OutlinedTextField(
              value = query,
              onValueChange = { query = it },
              modifier = Modifier.focusRequester(searchFocusRequester).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
              label = { Text("Buscar título, artista, álbum o año") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
          )
      }
      val listContent: @Composable () -> Unit = {
      if (tracks.isEmpty()) {
        // Con scroll para que el gesto de actualizar funcione también sin canciones.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Box(Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().heightIn(min = maxHeight), contentAlignment = Alignment.Center) {
                Text(emptyText, style = MaterialTheme.typography.bodyLarge, color = Color.LightGray)
            }
        }
      } else {
      LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
        item(key = "list-controls", contentType = "controls") {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 6.dp, bottom = 6.dp)) {
                    Text("$title · ${visibleTracks.size}", modifier = Modifier.weight(1f), color = Color.LightGray)
                }
                if (actionMessage.isNotBlank()) Text(actionMessage, color = Color.LightGray, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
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
            items(groupTracks, key = { it.id }, contentType = { "track" }) { track ->
                var menuExpanded by remember(track.id) { mutableStateOf(false) }
                val isCurrentTrack = track.id == currentTrackId
                val reorderEnabled = allowReorder && sort == TrackSort.ORIGINAL && group == TrackGroup.NONE && query.isBlank()
                val reorderThresholdPx = with(LocalDensity.current) { 82.dp.toPx() }
                var reorderDragDistance by remember(track.id) { mutableFloatStateOf(0f) }
                var reorderDragIndex by remember(track.id) { mutableIntStateOf(groupTracks.indexOf(track)) }
                var isReorderDragging by remember(track.id) { mutableStateOf(false) }
                LaunchedEffect(groupTracks, isReorderDragging, track.id) {
                    if (!isReorderDragging) reorderDragIndex = groupTracks.indexOfFirst { it.id == track.id }
                }
                val enqueueThresholdPx = with(LocalDensity.current) { 132.dp.toPx() }
                val maxSwipePx = with(LocalDensity.current) { 240.dp.toPx() }
                var dragOffsetPx by remember(track.id) { mutableFloatStateOf(0f) }
                var isDragging by remember(track.id) { mutableStateOf(false) }
                val visualOffsetPx by animateFloatAsState(
                    targetValue = if (isDragging) dragOffsetPx else 0f,
                    animationSpec = if (isDragging) snap() else spring(stiffness = 520f, dampingRatio = 0.86f),
                    label = "enqueue-swipe-${track.id}",
                )
                Box(Modifier.fillMaxWidth().animateItem().padding(vertical = 3.dp)) {
                    if (visualOffsetPx < -with(LocalDensity.current) { 8.dp.toPx() }) {
                        Row(
                            Modifier.matchParentSize().clip(RoundedCornerShape(18.dp)).background(AppAccent.copy(alpha = 0.32f)).padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Añadir a la cola", color = AppAccent, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.size(14.dp))
                            MusicBoxIcon(MusicBoxIcon.Queue, tint = AppAccent, size = 32.dp)
                        }
                    }
                Row(
                    modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = visualOffsetPx }.clip(RoundedCornerShape(18.dp))
                        .background(when {
                            track.id in selectedIds -> AppAccent.copy(alpha = 0.32f)
                            isReorderDragging -> AppAccent.copy(alpha = 0.4f)
                            isCurrentTrack -> AppAccent.copy(alpha = 0.24f)
                            else -> AppSurface
                        })
                        .then(if (isCurrentTrack) Modifier.border(1.dp, AppAccent, RoundedCornerShape(18.dp)) else Modifier)
                        .pointerInput(track.id, enqueueThresholdPx, maxSwipePx) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    dragOffsetPx = 0f
                                    isDragging = true
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(-maxSwipePx, 0f)
                                },
                                onDragEnd = {
                                    val shouldEnqueue = dragOffsetPx <= -enqueueThresholdPx
                                    isDragging = false
                                    if (shouldEnqueue) {
                                        onEnqueue(track)
                                        scope.launch { snackbarHostState.showSnackbar("Añadida a la cola") }
                                    }
                                },
                                onDragCancel = { isDragging = false },
                            )
                        }
                        .combinedClickable(
                            onClick = {
                                if (selectionMode) {
                                    if (track.id in selectedIds) {
                                        selectedIds.remove(track.id)
                                        if (selectedIds.isEmpty()) selectionMode = false
                                    } else {
                                        selectedIds.add(track.id)
                                    }
                                } else {
                                    onPlay(track)
                                }
                            },
                            onLongClick = {
                                reorderMode = false
                                selectionMode = true
                                if (track.id !in selectedIds) selectedIds.add(track.id)
                            },
                        ).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selectionMode) {
                        MusicBoxIcon(MusicBoxIcon.Selection, tint = if (track.id in selectedIds) AppAccent else Color.LightGray, active = track.id in selectedIds, modifier = Modifier.padding(end = 8.dp))
                    }
                    if (reorderMode && reorderEnabled && !selectionMode) {
                        Box(
                            Modifier.size(42.dp).pointerInput(track.id, reorderMode, reorderThresholdPx, groupTracks.size) {
                                detectDragGestures(
                                    onDragStart = {
                                        isReorderDragging = true
                                        reorderDragIndex = groupTracks.indexOfFirst { it.id == track.id }
                                        reorderDragDistance = 0f
                                    },
                                    onDragEnd = {
                                        isReorderDragging = false
                                        reorderDragDistance = 0f
                                    },
                                    onDragCancel = {
                                        isReorderDragging = false
                                        reorderDragDistance = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        reorderDragDistance += amount.y
                                        while (reorderDragDistance >= reorderThresholdPx && reorderDragIndex < groupTracks.lastIndex) {
                                            reorderDragIndex++
                                            reorderDragDistance -= reorderThresholdPx
                                            scope.launch {
                                                reorderMutex.lock()
                                                try {
                                                    onMoveTrack(track, 1)
                                                } finally {
                                                    reorderMutex.unlock()
                                                }
                                            }
                                        }
                                        while (reorderDragDistance <= -reorderThresholdPx && reorderDragIndex > 0) {
                                            reorderDragIndex--
                                            reorderDragDistance += reorderThresholdPx
                                            scope.launch {
                                                reorderMutex.lock()
                                                try {
                                                    onMoveTrack(track, -1)
                                                } finally {
                                                    reorderMutex.unlock()
                                                }
                                            }
                                        }
                                        val itemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == track.id }
                                        when {
                                            itemInfo != null && itemInfo.offset < listState.layoutInfo.viewportStartOffset + reorderThresholdPx -> {
                                                scope.launch { listState.scrollBy(-reorderThresholdPx / 2f) }
                                            }
                                            itemInfo != null && itemInfo.offset + itemInfo.size > listState.layoutInfo.viewportEndOffset - reorderThresholdPx -> {
                                                scope.launch { listState.scrollBy(reorderThresholdPx / 2f) }
                                            }
                                        }
                                    },
                                )
                            }.semantics {
                                contentDescription = "Mantén pulsado y arrastra para reordenar"
                                role = Role.Button
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            MusicBoxIcon(MusicBoxIcon.DragHandle, tint = if (isReorderDragging) AppAccent else Color.LightGray, size = 24.dp)
                        }
                    }
                    key(track.id) { Artwork(track, 56) }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.album, style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(formatDuration(track.durationMs), style = MaterialTheme.typography.bodyMedium, color = Color.LightGray)
                    Box {
                        Box(Modifier.clickable { menuExpanded = true }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.More, tint = Color.LightGray) }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(text = { Text("Reproducir ahora") }, onClick = { menuExpanded = false; onPlay(track) })
                            DropdownMenuItem(text = { Text("Reproducir a continuación") }, onClick = { menuExpanded = false; onPlayNext(track) })
                            DropdownMenuItem(text = { Text("Añadir al final de la cola") }, onClick = { menuExpanded = false; onEnqueue(track) })
                            DropdownMenuItem(text = { Text("Editar metadatos") }, onClick = { menuExpanded = false; onEdit(track) })
                            if (allowRemoveFromPlaylist) DropdownMenuItem(text = { Text("Quitar de esta playlist") }, onClick = {
                                menuExpanded = false
                                onRemoveFromPlaylist(listOf(track))
                            })
                            if (!selectionMode) DropdownMenuItem(text = { Text("Seleccionar") }, onClick = {
                                menuExpanded = false
                                reorderMode = false
                                selectionMode = true
                                selectedIds.add(track.id)
                            })
                        }
                    }
                }
                }
            }
        }
    }
      }
      }
      if (mode == TrackListMode.YOUTUBE_PLAYLIST) {
          PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefreshPlaylist, modifier = Modifier.weight(1f).fillMaxWidth()) { listContent() }
      } else {
          Box(Modifier.weight(1f).fillMaxWidth()) { listContent() }
      }
      bottomPlayer()
      if (selectionMode) {
          Surface(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
              shape = RoundedCornerShape(18.dp),
              color = AppSurface,
          ) {
              Column(Modifier.padding(vertical = 6.dp)) {
                  Row(
                      Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                  ) {
                      Text("${selectedIds.size} seleccionadas", color = Color.White, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                      val allVisibleSelected = visibleTracks.isNotEmpty() && selectedVisibleTracks.size == visibleTracks.size
                      Text(
                          if (allVisibleSelected) "Quitar selección" else "Seleccionar todo",
                          color = AppAccent,
                          modifier = Modifier.clickable {
                              if (allVisibleSelected) {
                                  selectedIds.removeAll(visibleTracks.map { it.id }.toSet())
                                  if (selectedIds.isEmpty()) selectionMode = false
                              }
                              else selectedIds.addAll(visibleTracks.map { it.id }.filterNot { it in selectedIds })
                          }.padding(horizontal = 8.dp, vertical = 10.dp),
                      )
                      Box(Modifier.clickable { selectionMode = false; selectedIds.clear() }.padding(8.dp)) {
                          MusicBoxIcon(MusicBoxIcon.Close, tint = Color.LightGray)
                      }
                  }
                  Row(
                      Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                      verticalAlignment = Alignment.CenterVertically,
                  ) {
                      SelectionAction(MusicBoxIcon.Queue, "Cola", enabled = selectedTracks.isNotEmpty()) {
                          selectedTracks.forEach(onEnqueue)
                          actionMessage = "Añadidas a la cola"
                      }
                      Box {
                          SelectionAction(MusicBoxIcon.Add, "Playlist", enabled = selectedTracks.isNotEmpty()) { playlistMenu = true }
                          DropdownMenu(expanded = playlistMenu, onDismissRequest = { playlistMenu = false }) {
                              if (localPlaylists.isEmpty()) {
                                  DropdownMenuItem(text = { Text("Crea una playlist local desde el menú lateral") }, enabled = false, onClick = {})
                              }
                              localPlaylists.forEach { playlist ->
                                  DropdownMenuItem(text = { Text(playlist.name) }, onClick = {
                                      onAddToPlaylist(selectedTracks, playlist.id)
                                      actionMessage = "Añadidas a ${playlist.name}"
                                      playlistMenu = false
                                  })
                              }
                          }
                      }
                      if (allowRemoveFromPlaylist) SelectionAction(MusicBoxIcon.Close, "Quitar", enabled = selectedTracks.isNotEmpty()) {
                          onRemoveFromPlaylist(selectedTracks)
                          actionMessage = "Quitadas de esta playlist"
                          selectedIds.clear()
                          selectionMode = false
                      }
                      SelectionAction(MusicBoxIcon.Delete, "Eliminar", enabled = selectedTracks.isNotEmpty(), tint = Color(0xFFFF7777)) {
                          confirmDelete = true
                      }
                  }
              }
          }
      } else {
          Row(
              Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.CenterVertically,
          ) {
                  Box(Modifier.clickable {
                  reorderMode = false
                  selectionMode = true
                  selectedIds.clear()
                  }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Selection, tint = AppAccent) }
              if (allowReorder) {
                  Box(
                      Modifier.clip(RoundedCornerShape(12.dp))
                          .background(if (reorderMode) AppAccent.copy(alpha = 0.24f) else Color.Transparent)
                          .clickable {
                              if (reorderMode) {
                                  reorderMode = false
                                  actionMessage = ""
                              } else {
                                  selectionMode = false
                                  selectedIds.clear()
                                  sort = TrackSort.ORIGINAL
                                  group = TrackGroup.NONE
                                  query = ""
                                  reorderMode = true
                                  actionMessage = ""
                                  scope.launch { snackbarHostState.showSnackbar("Mantén pulsada el asa y arrastra para reordenar") }
                              }
                          }
                          .padding(8.dp)
                          .semantics {
                              contentDescription = if (reorderMode) "Terminar de reordenar" else "Reordenar canciones"
                              role = Role.Button
                          },
                  ) {
                      MusicBoxIcon(MusicBoxIcon.DragHandle, tint = if (reorderMode) AppAccent else Color.LightGray, size = 26.dp)
                  }
              }
              if (mode == TrackListMode.YOUTUBE_PLAYLIST) {
                  Box(
                      Modifier.clickable(enabled = !isRefreshing, onClick = onRefreshPlaylist).padding(horizontal = 8.dp)
                          .semantics { contentDescription = "Actualizar playlist"; role = Role.Button },
                  ) { MusicBoxIcon(MusicBoxIcon.Refresh, tint = if (isRefreshing) Color.Gray else AppAccent, size = 26.dp) }
              }
              Box(Modifier.clickable {
                  searchVisible = !searchVisible
                  if (!searchVisible) query = ""
              }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Search, tint = AppAccent, size = 26.dp) }
              Box {
                  Box(Modifier.clickable { moreMenu = true }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.More, tint = AppAccent) }
                  DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                      if (mode == TrackListMode.LIBRARY) DropdownMenuItem(text = { Text("Importar audio") }, onClick = { moreMenu = false; onImportAudio() })
                      if (mode == TrackListMode.LOCAL_PLAYLIST) DropdownMenuItem(text = { Text("Añadir canciones") }, onClick = { moreMenu = false; onAddTracks() })
                      DropdownMenuItem(text = { Text("Ordenar por") }, onClick = { moreMenu = false; sortDialog = true })
                      DropdownMenuItem(text = { Text("Agrupar por") }, onClick = { moreMenu = false; groupDialog = true })
                      when (mode) {
                          TrackListMode.LIBRARY, TrackListMode.FAVORITES -> Unit
                          TrackListMode.LOCAL_PLAYLIST -> {
                              DropdownMenuItem(text = { Text("Renombrar playlist") }, onClick = { moreMenu = false; onRenamePlaylist() })
                              DropdownMenuItem(text = { Text("Eliminar playlist") }, onClick = { moreMenu = false; onDeletePlaylist() })
                          }
                          TrackListMode.YOUTUBE_PLAYLIST -> {
                              DropdownMenuItem(text = { Text("Quitar playlist de MusicBox") }, onClick = { moreMenu = false; onDeletePlaylist() })
                          }
                      }
                  }
              }
          }
      }
      SnackbarHost(hostState = snackbarHostState, modifier = Modifier.fillMaxWidth())
    }
    if (sortDialog) {
        OptionsDialog("Ordenar por", TrackSort.values().toList(), sort, ::sortLabel, onSelect = { option ->
            sort = option
            if (option != TrackSort.ORIGINAL) group = TrackGroup.NONE
            sortDialog = false
        }, onDismiss = { sortDialog = false })
    }
    if (groupDialog) {
        OptionsDialog("Agrupar por", TrackGroup.values().toList(), group, ::groupLabel, onSelect = { option ->
            group = option
            if (option != TrackGroup.NONE) sort = TrackSort.ORIGINAL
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
                    onDelete(selectedTracks)
                    selectedIds.clear()
                    selectionMode = false
                    confirmDelete = false
                }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A3030))) { Text("Eliminar") }
            },
            dismissButton = { Button(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
internal fun AddTracksDialog(
    playlist: MusicPlaylist,
    libraryTracks: List<MusicTrack>,
    existingTrackIds: Set<String>,
    onDismiss: () -> Unit,
    onAdd: (List<MusicTrack>) -> Unit,
) {
    var query by remember(playlist.id) { mutableStateOf("") }
    val selectedIds = remember(playlist.id) { mutableStateListOf<String>() }
    val candidates = libraryTracks.filter { track ->
        val term = query.trim().lowercase()
        track.id !in existingTrackIds && (term.isEmpty() || listOf(track.title, track.artist, track.album, track.year?.toString().orEmpty())
            .any { it.lowercase().contains(term) })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir canciones a ${playlist.name}") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Buscar en Biblioteca") },
                    singleLine = true,
                )
                Text("${selectedIds.size} seleccionadas", color = Color.LightGray, modifier = Modifier.padding(vertical = 8.dp))
                if (candidates.isEmpty()) {
                    Text("No hay canciones disponibles para añadir", color = Color.Gray, modifier = Modifier.padding(vertical = 16.dp))
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(candidates, key = { it.id }) { track ->
                            val selected = track.id in selectedIds
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    if (selected) selectedIds.remove(track.id) else selectedIds.add(track.id)
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = selected, onCheckedChange = { checked ->
                                    if (checked && track.id !in selectedIds) selectedIds.add(track.id)
                                    else if (!checked) selectedIds.remove(track.id)
                                })
                                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = selectedIds.isNotEmpty(), onClick = {
                onAdd(libraryTracks.filter { it.id in selectedIds })
            }) { Text("Añadir") }
        },
        dismissButton = { Button(onClick = onDismiss) { Text("Cancelar") } },
    )
}

private fun sortLabel(sort: TrackSort): String = when (sort) {
    TrackSort.ORIGINAL -> "Orden actual"
    TrackSort.TITLE -> "Título"
    TrackSort.ARTIST -> "Artista"
    TrackSort.ALBUM -> "Álbum"
    TrackSort.YEAR -> "Año"
    TrackSort.DURATION -> "Duración"
    TrackSort.RECENT -> "Añadidas recientemente"
}

private fun groupLabel(group: TrackGroup): String = when (group) {
    TrackGroup.NONE -> "Sin agrupar"
    TrackGroup.ARTIST -> "Artista"
    TrackGroup.ALBUM -> "Álbum"
    TrackGroup.YEAR -> "Año"
}
