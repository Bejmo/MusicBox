package com.musicbox.app.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.ui.components.EmptyState
import com.musicbox.app.ui.components.SearchField
import com.musicbox.app.ui.components.isLowAndWide
import com.musicbox.app.ui.components.showBriefMessage
import com.musicbox.app.ui.navigation.AppTopBar
import com.musicbox.app.ui.tracklist.TrackListActions
import com.musicbox.app.ui.tracklist.TrackListOrganizer
import com.musicbox.app.ui.tracklist.TrackMenuSheet
import com.musicbox.app.ui.tracklist.TrackRow
import com.musicbox.app.ui.tracklist.TrackRowActions
import com.musicbox.app.ui.tracklist.TrackSort
import com.musicbox.app.ui.tracklist.menuActions
import kotlinx.coroutines.launch

/** Searches the songs of the whole library. */
@Composable
internal fun SearchView(
    tracks: List<MusicTrack>,
    currentTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    localPlaylists: List<MusicPlaylist>,
    playlistSummaries: Map<String, PlaylistSummary>,
    snackbarHostState: SnackbarHostState,
    actions: TrackListActions,
) {
    // Saved, to find the results again on return from an artist or an album.
    var query by rememberSaveable { mutableStateOf("") }
    var menuTrack by remember { mutableStateOf<MusicTrack?>(null) }
    val found = remember(tracks, query) {
        if (query.isBlank()) emptyList() else TrackListOrganizer.visibleTracks(tracks, query, TrackSort.RECENT)
    }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    fun notify(message: String) {
        scope.launch { snackbarHostState.showBriefMessage(message) }
    }
    LaunchedEffect(Unit) {
        if (query.isEmpty()) {
            withFrameNanos { }
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    Column(Modifier.fillMaxSize()) {
        // Without height, the field says enough.
        if (!isLowAndWide()) AppTopBar("Buscar")
        SearchField(
            query,
            onQuery = { query = it },
            hint = "Título, artista, álbum o año",
            onClear = if (query.isEmpty()) null else ({ query = "" }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focusRequester),
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                query.isBlank() -> EmptyState("Busca entre las canciones de tu biblioteca")
                found.isEmpty() -> EmptyState("No hay coincidencias")
                else -> LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(bottom = 8.dp)) {
                    item(key = "library") {
                        Text(
                            "En tu biblioteca",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(found, key = { it.id }) { track ->
                        val openMenu = {
                            keyboard?.hide()
                            menuTrack = track
                        }
                        TrackRow(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            selectionMode = false,
                            selected = false,
                            dragging = false,
                            actions = TrackRowActions(
                                click = {
                                    keyboard?.hide()
                                    actions.play(track)
                                },
                                longClick = openMenu,
                                swipeEnqueue = {
                                    actions.enqueue(track)
                                    notify("Añadida a la cola")
                                },
                                openMenu = openMenu,
                            ),
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                        )
                    }
                }
            }
        }
    }
    menuTrack?.let { opened ->
        // The one in the library has the latest data.
        val track = tracks.firstOrNull { it.id == opened.id } ?: opened
        TrackMenuSheet(
            track = track,
            isFavorite = track.id in favoriteIds,
            localPlaylists = localPlaylists,
            summaries = playlistSummaries,
            actions = actions.menuActions(track, ::notify),
            onDismiss = { menuTrack = null },
        )
    }
}
