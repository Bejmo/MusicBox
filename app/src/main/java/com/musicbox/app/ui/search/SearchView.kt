package com.musicbox.app.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.data.songIndex
import com.musicbox.app.download.DownloadQueue
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.EmptyState
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.PillTabs
import com.musicbox.app.ui.components.SearchField
import com.musicbox.app.ui.components.isLowAndWide
import com.musicbox.app.ui.components.showBriefMessage
import com.musicbox.app.ui.navigation.AppTopBar
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.tracklist.TrackListActions
import com.musicbox.app.ui.tracklist.TrackMenuActions
import com.musicbox.app.ui.tracklist.TrackMenuSheet
import com.musicbox.app.ui.tracklist.TrackRow
import com.musicbox.app.ui.tracklist.TrackRowActions
import com.musicbox.app.ui.tracklist.menuActions
import com.musicbox.app.youtube.YouTubeKind
import com.musicbox.app.youtube.YouTubeResult
import kotlinx.coroutines.launch

/** In "Todo", what is shown of each place before asking for the rest. */
private const val LIBRARY_PREVIEW = 3
private const val YOUTUBE_PREVIEW = 8

/** @param youTube what it asks YouTube for; null if it only looks in the library. */
internal enum class SearchFilter(val label: String, val youTube: YouTubeKind? = null) {
    ALL("Todo", YouTubeKind.SONGS),
    LIBRARY("Mi biblioteca"),
    SONGS("Canciones", YouTubeKind.SONGS),
    VIDEOS("Vídeos", YouTubeKind.VIDEOS),
    ALBUMS("Álbumes", YouTubeKind.ALBUMS),
    PLAYLISTS("Playlists", YouTubeKind.PLAYLISTS),
}

internal data class YouTubeSearchActions(
    val search: (String, YouTubeKind) -> Unit,
    /** Reads more results, or tries again what failed. */
    val loadMore: () -> Unit,
    /** Plays it without saving it. */
    val play: (YouTubeResult) -> Unit,
    val menu: (MusicTrack) -> TrackMenuActions,
    val download: (YouTubeResult) -> Unit,
    val cancel: (YouTubeResult) -> Unit,
    val openPlaylist: (MusicPlaylist) -> Unit,
)

/** Searches the songs of the whole library, and the music of YouTube to play it or download it. */
@Composable
internal fun SearchView(
    /** The keyboard waits until it is the open screen. */
    current: Boolean,
    tracks: List<MusicTrack>,
    playlists: List<MusicPlaylist>,
    youTube: YouTubeSearchState,
    /** The list of YouTube whose songs are being read, to play them. */
    openingId: String?,
    downloads: DownloadQueue,
    currentTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    localPlaylists: List<MusicPlaylist>,
    playlistSummaries: Map<String, PlaylistSummary>,
    snackbarHostState: SnackbarHostState,
    actions: TrackListActions,
    youTubeActions: YouTubeSearchActions,
    /** Of the field, which the button of the bottom bar also focuses. */
    focusRequester: FocusRequester,
    onSettings: () -> Unit,
) {
    // Saved, to find the results again on return from an artist or an album.
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    var menuTrack by remember { mutableStateOf<MusicTrack?>(null) }
    // Among equal matches, the latest songs go first.
    val index = remember(tracks) { songIndex(tracks.sortedByDescending { it.addedAt }) }
    val found = remember(index, query) { if (query.isBlank()) emptyList() else index.find(query) }
    val songs = remember(tracks) { tracks.associateBy { it.id } }
    // What is typed is only sent to YouTube when its results are asked for.
    LaunchedEffect(query, filter) { filter.youTube?.let { youTubeActions.search(query, it) } }
    val keyboard = LocalSoftwareKeyboardController.current
    // Another search or filter starts at the top; on return to the screen the list stays where it was.
    val listState = rememberSaveable(query, filter, saver = LazyListState.Saver) { LazyListState() }
    val scope = rememberCoroutineScope()
    fun notify(message: String) {
        scope.launch { snackbarHostState.showBriefMessage(message) }
    }
    LaunchedEffect(current) {
        if (current && query.isEmpty()) {
            withFrameNanos { }
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    Column(Modifier.fillMaxSize()) {
        // Without height, the field says enough.
        val low = isLowAndWide()
        if (!low) AppTopBar("Buscar", onSettings = onSettings)
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(
                query,
                onQuery = { query = it },
                hint = "Título, artista, álbum o año",
                onClear = if (query.isEmpty()) null else ({ query = "" }),
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focusRequester),
            )
            if (low) BarButton(MusicBoxIcon.Settings, "Ajustes", onSettings, Modifier.padding(end = 8.dp))
        }
        PillTabs(SearchFilter.entries, filter, SearchFilter::label) { filter = it }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                query.isBlank() -> EmptyState(if (filter == SearchFilter.LIBRARY) "Busca entre las canciones de tu biblioteca" else "Busca en tu biblioteca y en YouTube")
                filter == SearchFilter.LIBRARY && found.isEmpty() -> EmptyState("No hay coincidencias")
                else -> LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(bottom = 8.dp)) {
                    if (filter == SearchFilter.ALL || filter == SearchFilter.LIBRARY) {
                        item(key = "library") {
                            val more = "Ver las ${found.size}".takeIf { filter == SearchFilter.ALL && found.size > LIBRARY_PREVIEW }
                            SectionTitle("En tu biblioteca", more) { filter = SearchFilter.LIBRARY }
                        }
                        if (found.isEmpty()) item(key = "library-empty") { Note("No hay coincidencias") }
                    }
                    val shownSongs = when (filter) {
                        SearchFilter.ALL -> found.take(LIBRARY_PREVIEW)
                        SearchFilter.LIBRARY -> found
                        else -> emptyList()
                    }
                    items(shownSongs, key = { it.id }) { track ->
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
                    if (filter.youTube != null) {
                        val all = filter != SearchFilter.ALL
                        item(key = "youtube") {
                            val more = "Ver más".takeIf { !all && youTube.results.size > YOUTUBE_PREVIEW }
                            SectionTitle("En YouTube", more) { filter = SearchFilter.SONGS }
                        }
                        // A song of the library may be here too, so the keys are told apart.
                        items(if (all) youTube.results else youTube.results.take(YOUTUBE_PREVIEW), key = { "youtube:${it.id}" }) { result ->
                            val song = songs[result.id]
                            val playlist = playlists.firstOrNull { it.sourcePlaylistId == result.id }
                            YouTubeResultRow(
                                result = result,
                                request = downloads[result.id],
                                saved = song != null || playlist != null,
                                isCurrent = result.id == currentTrackId,
                                opening = result.id == openingId,
                                onClick = {
                                    keyboard?.hide()
                                    when {
                                        song != null -> actions.play(song)
                                        playlist != null -> youTubeActions.openPlaylist(playlist)
                                        else -> youTubeActions.play(result)
                                    }
                                },
                                onLongClick = if (result.isPlaylist) null else ({
                                    keyboard?.hide()
                                    menuTrack = song ?: result.toStreamedTrack()
                                }),
                                onDownload = {
                                    keyboard?.hide()
                                    youTubeActions.download(result)
                                },
                                onCancel = { youTubeActions.cancel(result) },
                                modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                            )
                        }
                        item(key = "youtube-end") {
                            when {
                                youTube.loading -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(28.dp), color = AppAccent)
                                }
                                youTube.failed -> Column {
                                    Note("No se ha podido buscar en YouTube. Comprueba la conexión.")
                                    TextButton(onClick = youTubeActions.loadMore, Modifier.padding(start = 4.dp)) { Text("Reintentar") }
                                }
                                youTube.results.isEmpty() -> Note("No hay coincidencias")
                                all && youTube.continuation != null ->
                                    TextButton(onClick = youTubeActions.loadMore, Modifier.fillMaxWidth()) { Text("Cargar más resultados") }
                            }
                        }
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
            actions = if (track.isStreamed) youTubeActions.menu(track) else actions.menuActions(track, ::notify),
            onDismiss = { menuTrack = null },
        )
    }
}

@Composable
internal fun SectionTitle(title: String, more: String?, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (more != null) TextButton(onClick = onMore) { Text(more) }
    }
}

@Composable
internal fun Note(text: String) = Text(text, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
