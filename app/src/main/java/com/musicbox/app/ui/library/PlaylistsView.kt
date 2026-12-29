package com.musicbox.app.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.data.SearchIndex
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.ReorderHandle
import com.musicbox.app.ui.components.SearchState
import com.musicbox.app.ui.components.SearchTopBar
import com.musicbox.app.ui.components.rememberReorderState
import com.musicbox.app.ui.components.songCount
import com.musicbox.app.ui.theme.AppAccent

internal data class PlaylistsActions(
    val openFavorites: () -> Unit,
    val open: (MusicPlaylist) -> Unit,
    val create: () -> Unit,
    val changeCover: (MusicPlaylist) -> Unit,
    val rename: (MusicPlaylist) -> Unit,
    val delete: (MusicPlaylist) -> Unit,
    /** Negative is up. */
    val move: (playlistId: String, steps: Int) -> Unit,
)

/** Favorites and the playlists, as a list that can be reordered or as a grid of covers. */
@Composable
internal fun PlaylistsView(
    playlists: List<MusicPlaylist>,
    summaries: Map<String, PlaylistSummary>,
    favoritesCount: Int,
    screenActive: Boolean,
    actions: PlaylistsActions,
    onSettings: () -> Unit,
    tabs: @Composable () -> Unit,
    footer: @Composable () -> Unit,
) {
    val search = remember { SearchState() }
    var grid by rememberSaveable { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    val query = search.query.trim()
    val visible = remember(playlists, query) { SearchIndex(playlists) { listOf(it.name) }.find(query) }
    val showFavorites = remember(query) { SearchIndex(listOf("Favoritos")) { listOf(it) }.find(query).isNotEmpty() }
    // Moving a playlist among only some of them would not tell where it ends.
    val canReorder = reordering && query.isEmpty() && !grid
    val controls: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!grid && playlists.size > 1) {
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { reordering = !reordering }
                        .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val tint = if (reordering) AppAccent else Color.LightGray
                    MusicBoxIcon(MusicBoxIcon.Sort, tint = tint, size = 20.dp)
                    Text(if (reordering) "Terminar de ordenar" else "Mi orden", style = MaterialTheme.typography.labelLarge, color = tint)
                }
            }
            Spacer(Modifier.weight(1f))
            BarButton(
                if (grid) MusicBoxIcon.Queue else MusicBoxIcon.Grid,
                if (grid) "Ver como lista" else "Ver en cuadrícula",
                onClick = { grid = !grid; reordering = false },
                tint = Color.LightGray,
                size = 22.dp,
            )
        }
    }
    Column(Modifier.fillMaxSize()) {
        SearchTopBar("Biblioteca", search, "Buscar playlist", screenActive, tabs = tabs, onSettings = onSettings)
        // Registered after the one of the search, so back leaves the reordering first.
        BackHandler(enabled = screenActive && canReorder) { reordering = false }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (grid) {
                PlaylistGrid(visible, summaries, favoritesCount, showFavorites, actions, controls)
            } else {
                val listState = rememberLazyListState()
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 4.dp, bottom = 8.dp)) {
                    item(key = "controls") { controls() }
                    if (query.isEmpty()) {
                        item(key = "new") { CoverRow("Nueva playlist", "", actions.create, cover = { IconCover(MusicBoxIcon.Add) }) }
                    }
                    if (showFavorites) {
                        item(key = "favorites") {
                            CoverRow("Favoritos", songCount(favoritesCount), actions.openFavorites, cover = { IconCover(MusicBoxIcon.Heart, highlighted = true) })
                        }
                    }
                    itemsIndexed(visible, key = { _, playlist -> playlist.id }, contentType = { _, _ -> "playlist" }) { index, playlist ->
                        val reorder = rememberReorderState(playlist.id)
                        val summary = summaries[playlist.id]
                        CoverRow(
                            title = playlist.name,
                            subtitle = playlistSubtitle(playlist, summary),
                            onClick = { actions.open(playlist) },
                            modifier = Modifier.animateItem()
                                .background(if (reorder.isDragging) AppAccent.copy(alpha = 0.3f) else Color.Transparent, RoundedCornerShape(10.dp)),
                            subtitleIcon = playlistIcon(playlist),
                            cover = { PlaylistCover(playlist, summary) },
                        ) {
                            if (canReorder) {
                                ReorderHandle(
                                    state = reorder,
                                    listState = listState,
                                    itemKey = playlist.id,
                                    index = index,
                                    itemCount = playlists.size,
                                    stepHeight = 72.dp,
                                    label = "Arrastrar para reordenar playlist",
                                    onMove = { steps -> actions.move(playlist.id, steps) },
                                )
                            } else {
                                PlaylistMenu(playlist, actions)
                            }
                        }
                    }
                    if (visible.isEmpty() && !showFavorites) item(key = "no-matches") { NoMatches() }
                }
            }
        }
        footer()
    }
}

@Composable
private fun PlaylistGrid(
    playlists: List<MusicPlaylist>,
    summaries: Map<String, PlaylistSummary>,
    favoritesCount: Int,
    showFavorites: Boolean,
    actions: PlaylistsActions,
    controls: @Composable () -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "controls", span = { GridItemSpan(maxLineSpan) }) { controls() }
        if (showFavorites) {
            item(key = "favorites") {
                GridCell("Favoritos", songCount(favoritesCount), actions.openFavorites) { IconCover(MusicBoxIcon.Heart, it, highlighted = true) }
            }
        }
        items(playlists, key = { it.id }) { playlist ->
            val summary = summaries[playlist.id]
            GridCell(playlist.name, playlistSubtitle(playlist, summary), { actions.open(playlist) }) { PlaylistCover(playlist, summary, it) }
        }
    }
}

@Composable
private fun GridCell(title: String, subtitle: String, onClick: () -> Unit, cover: @Composable (sizeDp: Int) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        BoxWithConstraints { cover(maxWidth.value.toInt()) }
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun NoMatches() = Text("No hay coincidencias", color = Color.Gray, modifier = Modifier.padding(16.dp))

@Composable
private fun PlaylistMenu(playlist: MusicPlaylist, actions: PlaylistsActions) {
    var expanded by remember(playlist.id) { mutableStateOf(false) }
    Box {
        BarButton(MusicBoxIcon.More, "Opciones de ${playlist.name}", onClick = { expanded = true }, tint = Color.Gray, size = 20.dp)
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Cambiar portada") }, onClick = {
                expanded = false
                actions.changeCover(playlist)
            })
            if (playlist.sourcePlaylistId == null) {
                DropdownMenuItem(text = { Text("Renombrar") }, onClick = {
                    expanded = false
                    actions.rename(playlist)
                })
            }
            DropdownMenuItem(text = { Text("Quitar de MusicBox") }, onClick = {
                expanded = false
                actions.delete(playlist)
            })
        }
    }
}
