package com.musicbox.app.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.downloads.coverTrack
import com.musicbox.app.ui.library.IconCover
import com.musicbox.app.ui.library.PlaylistCover
import com.musicbox.app.ui.library.playlistSubtitle
import com.musicbox.app.ui.theme.AppSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareSheet(
    state: ShareState,
    playlists: List<MusicPlaylist>,
    summaries: Map<String, PlaylistSummary>,
    onWholePlaylist: (Boolean) -> Unit,
    onTarget: (ShareTarget) -> Unit,
    onNewPlaylistName: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = AppSurface,
    ) {
        Column(Modifier.imePadding().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text(
                "Añadir a MusicBox",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 12.dp),
            )
            if (state.link == null) {
                Text(
                    "Este enlace no se puede añadir. Comparte una canción o una playlist desde YouTube o YouTube Music, o una playlist o un álbum desde Spotify.",
                    color = Color.LightGray,
                    modifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 16.dp),
                )
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Cerrar") }
                return@Column
            }
            SharedItem(state)
            LazyColumn(Modifier.weight(1f, fill = false)) {
                if (state.link.videoId != null && state.link.playlistId != null) {
                    item { SectionTitle("Descargar") }
                    item { Choice("Solo esta canción", "", !state.wholePlaylist, { onWholePlaylist(false) }) }
                    item { Choice("La playlist entera", "", state.wholePlaylist, { onWholePlaylist(true) }) }
                }
                if (!state.wholePlaylist) {
                    item { SectionTitle("Guardar en") }
                    item {
                        Choice(
                            "Solo en la biblioteca",
                            if (state.saved != null) "Ya está ahí" else "",
                            state.target == ShareTarget.Library,
                            { onTarget(ShareTarget.Library) },
                        ) { IconCover(MusicBoxIcon.Library, 44) }
                    }
                    items(playlists, key = { it.id }) { playlist ->
                        val summary = summaries[playlist.id]
                        Choice(
                            playlist.name,
                            playlistSubtitle(playlist, summary),
                            state.target == ShareTarget.Playlist(playlist.id),
                            { onTarget(ShareTarget.Playlist(playlist.id)) },
                        ) { PlaylistCover(playlist, summary, 44) }
                    }
                    item {
                        Choice("Nueva playlist", "", state.target == ShareTarget.NewPlaylist, { onTarget(ShareTarget.NewPlaylist) }) {
                            IconCover(MusicBoxIcon.Add, 44)
                        }
                    }
                    if (state.target == ShareTarget.NewPlaylist) {
                        item {
                            OutlinedTextField(
                                value = state.newPlaylistName,
                                onValueChange = onNewPlaylistName,
                                label = { Text("Nombre") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                            )
                        }
                    }
                }
            }
            Button(onClick = onConfirm, enabled = state.canConfirm, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) {
                Text(
                    when {
                        state.link.spotify?.isAlbum == true -> "Descargar álbum"
                        state.wholePlaylist -> "Sincronizar playlist"
                        state.saved != null -> "Añadir"
                        else -> "Descargar"
                    },
                )
            }
        }
    }
}

@Composable
private fun SharedItem(state: ShareState) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val coverId = state.coverId
        when {
            state.saved != null && !state.wholePlaylist -> Artwork(state.saved, 64)
            coverId != null -> Artwork(coverTrack(coverId, state.title), 64)
            else -> IconCover(MusicBoxIcon.YouTubePlaylist, 64)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            val service = if (state.link?.spotify != null) "Spotify" else "YouTube"
            val fallback = when {
                state.link?.spotify?.isAlbum == true -> "Álbum de Spotify"
                state.wholePlaylist -> "Playlist de $service"
                else -> "Vídeo de YouTube"
            }
            Text(
                state.title.ifBlank { if (state.loading) "Leyendo de $service…" else fallback },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.author.isNotBlank()) {
                Text(state.author, style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = Color.LightGray, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp))

@Composable
private fun Choice(title: String, subtitle: String, selected: Boolean, onSelect: () -> Unit, cover: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect).heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        cover?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
        }
        RadioButton(selected = selected, onClick = null)
    }
}
