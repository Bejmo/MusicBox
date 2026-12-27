package com.musicbox.app.ui.tracklist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.data.TrackCollections
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.library.CoverRow
import com.musicbox.app.ui.library.IconCover
import com.musicbox.app.ui.library.PlaylistCover
import com.musicbox.app.ui.library.playlistSubtitle
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface
import com.musicbox.app.ui.theme.DestructiveText
import kotlinx.coroutines.launch

private val TileColor = Color(0xFF343438)

/** What can be done with one song. The null ones are not offered. */
internal data class TrackMenuActions(
    val playNext: () -> Unit,
    val enqueue: () -> Unit,
    val toggleFavorite: (() -> Unit)?,
    val addToPlaylist: (MusicPlaylist) -> Unit,
    val addToNewPlaylist: () -> Unit,
    /** By name, as a song may have several. */
    val openArtist: ((String) -> Unit)?,
    val openAlbum: (() -> Unit)?,
    val edit: (() -> Unit)?,
    val delete: (() -> Unit)?,
    /** Only for a song that is not in the library. */
    val download: (() -> Unit)? = null,
    val removeFromPlaylist: (() -> Unit)? = null,
    val select: (() -> Unit)? = null,
)

/** Options of a song, in a panel that comes from the bottom. Choosing a playlist takes its place. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackMenuSheet(
    track: MusicTrack,
    isFavorite: Boolean,
    localPlaylists: List<MusicPlaylist>,
    summaries: Map<String, PlaylistSummary>,
    actions: TrackMenuActions,
    onDismiss: () -> Unit,
    /** Only in the player. */
    onTimer: (() -> Unit)? = null,
    timerActive: Boolean = false,
) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    var choosingPlaylist by remember { mutableStateOf(false) }

    /** Closes the panel first, so that what the action opens is not under it. */
    fun run(action: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            action()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = AppSurface) {
        if (choosingPlaylist) {
            PlaylistChoice(localPlaylists, summaries, onNew = { run(actions.addToNewPlaylist) }, onChoose = { run { actions.addToPlaylist(it) } })
        } else {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(track, 56)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.LightGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    actions.toggleFavorite?.let { toggle ->
                        BarButton(
                            MusicBoxIcon.Heart,
                            if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                            onClick = toggle,
                            tint = if (isFavorite) AppAccent else Color.White,
                            size = 26.dp,
                            active = isFavorite,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MenuTile(MusicBoxIcon.PlayNext, "A continuación", Modifier.weight(1f)) { run(actions.playNext) }
                    MenuTile(MusicBoxIcon.Queue, "A la cola", Modifier.weight(1f)) { run(actions.enqueue) }
                    MenuTile(MusicBoxIcon.Playlist, "A una playlist", Modifier.weight(1f)) { choosingPlaylist = true }
                }
                val artists = TrackCollections.namesOf(CollectionKind.ARTIST, track)
                actions.download?.let { MenuRow(MusicBoxIcon.Downloads, "Descargar en la biblioteca") { run(it) } }
                actions.openArtist?.let { open ->
                    artists.forEach { name ->
                        MenuRow(MusicBoxIcon.Artist, if (artists.size == 1) "Ir al artista" else "Ir a $name") { run { open(name) } }
                    }
                }
                actions.openAlbum?.let { MenuRow(MusicBoxIcon.Album, "Ir al álbum") { run(it) } }
                onTimer?.let {
                    MenuRow(MusicBoxIcon.Timer, if (timerActive) "Temporizador activado" else "Temporizador", if (timerActive) AppAccent else Color.White) { run(it) }
                }
                actions.edit?.let { MenuRow(MusicBoxIcon.Edit, "Editar datos y carátula") { run(it) } }
                actions.select?.let { MenuRow(MusicBoxIcon.Selection, "Seleccionar varias") { run(it) } }
                actions.removeFromPlaylist?.let { MenuRow(MusicBoxIcon.Close, "Quitar de esta playlist") { run(it) } }
                actions.delete?.let { MenuRow(MusicBoxIcon.Delete, "Eliminar de la biblioteca", DestructiveText) { run(it) } }
            }
        }
    }
}

@Composable
private fun PlaylistChoice(
    playlists: List<MusicPlaylist>,
    summaries: Map<String, PlaylistSummary>,
    onNew: () -> Unit,
    onChoose: (MusicPlaylist) -> Unit,
) {
    Text("Añadir a una playlist", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        item(key = "new") { CoverRow("Nueva playlist", "", onNew, cover = { IconCover(MusicBoxIcon.Add) }) }
        items(playlists, key = { it.id }) { playlist ->
            val summary = summaries[playlist.id]
            CoverRow(playlist.name, playlistSubtitle(playlist, summary), { onChoose(playlist) }, cover = { PlaylistCover(playlist, summary) })
        }
    }
}

@Composable
private fun MenuTile(icon: MusicBoxIcon, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(TileColor).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 76.dp).padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        MusicBoxIcon(icon, tint = AppAccent)
        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MenuRow(icon: MusicBoxIcon, label: String, color: Color = Color.White, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        MusicBoxIcon(icon, tint = if (color == Color.White) Color.LightGray else color)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
