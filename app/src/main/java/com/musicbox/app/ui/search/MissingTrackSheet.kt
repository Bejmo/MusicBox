package com.musicbox.app.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MissingTrack
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.download.DownloadQueue
import com.musicbox.app.playlistfile.LibraryMatcher
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.PillTabs
import com.musicbox.app.ui.components.SearchField
import com.musicbox.app.ui.components.formatDuration
import com.musicbox.app.ui.library.CoverRow
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface
import com.musicbox.app.youtube.YouTubeKind
import com.musicbox.app.youtube.YouTubeResult

internal data class MissingTrackActions(
    val search: (String, YouTubeKind) -> Unit,
    val loadMore: () -> Unit,
    /** Puts a song of the library in the place of the missing one. */
    val use: (MusicTrack) -> Unit,
    /** The same, once it is downloaded. */
    val download: (YouTubeResult) -> Unit,
    val cancel: (YouTubeResult) -> Unit,
)

/** Looks for a song that is missing from a playlist, in the library and on YouTube. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MissingTrackSheet(
    missing: MissingTrack,
    tracks: List<MusicTrack>,
    youTube: YouTubeSearchState,
    downloads: DownloadQueue,
    actions: MissingTrackActions,
    onDismiss: () -> Unit,
) {
    var query by remember(missing.id) { mutableStateOf("${missing.title} ${missing.artist}".trim()) }
    var filter by remember(missing.id) { mutableStateOf(SearchFilter.SONGS) }
    val suggestions = remember(tracks, query) { LibraryMatcher.suggestions(query, tracks) }
    val songs = remember(tracks) { tracks.associateBy { it.id } }
    LaunchedEffect(query, filter) { filter.youTube?.let { actions.search(query, it) } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = AppSurface,
    ) {
        Column(Modifier.imePadding()) {
            Text(
                "Buscar «${missing.title}»",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            SearchField(
                query,
                onQuery = { query = it },
                hint = "Título y artista",
                onClear = if (query.isEmpty()) null else ({ query = "" }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                if (suggestions.isNotEmpty()) {
                    item(key = "library") { SectionTitle("En tu biblioteca", null) {} }
                    items(suggestions, key = { it.id }) { track ->
                        CoverRow(
                            title = track.title,
                            subtitle = listOf(track.artist, formatDuration(track.durationMs)).filter { it.isNotBlank() }.joinToString(" · "),
                            onClick = { actions.use(track) },
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                            cover = { Artwork(track, 60) },
                        ) { TextButton(onClick = { actions.use(track) }) { Text("Usar") } }
                    }
                }
                item(key = "youtube") { SectionTitle("En YouTube", null) {} }
                item(key = "youtube-kinds") { PillTabs(listOf(SearchFilter.SONGS, SearchFilter.VIDEOS), filter, SearchFilter::label) { filter = it } }
                // A song of the library may be here too, so the keys are told apart.
                items(youTube.results, key = { "youtube:${it.id}" }) { result ->
                    val saved = songs[result.id]
                    val choose = { if (saved != null) actions.use(saved) else actions.download(result) }
                    YouTubeResultRow(
                        result = result,
                        request = downloads[result.id],
                        saved = saved != null,
                        isCurrent = false,
                        opening = false,
                        onClick = choose,
                        onLongClick = null,
                        onDownload = choose,
                        onCancel = { actions.cancel(result) },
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
                            TextButton(onClick = actions.loadMore, Modifier.padding(start = 4.dp)) { Text("Reintentar") }
                        }
                        youTube.query.isEmpty() -> Note("Escribe el título de la canción")
                        youTube.results.isEmpty() -> Note("No hay coincidencias")
                        youTube.continuation != null ->
                            TextButton(onClick = actions.loadMore, Modifier.fillMaxWidth()) { Text("Cargar más resultados") }
                    }
                }
            }
        }
    }
}
