package com.musicbox.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.ReorderHandle
import com.musicbox.app.ui.components.rememberReorderState
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface

internal data class PlaylistDrawerActions(
    val openFavorites: () -> Unit,
    val openPlaylist: (MusicPlaylist) -> Unit,
    val createPlaylist: () -> Unit,
    val renamePlaylist: (MusicPlaylist) -> Unit,
    val deletePlaylist: (MusicPlaylist) -> Unit,
    val movePlaylist: (playlistId: String, steps: Int) -> Unit,
    val openSettings: () -> Unit,
)

@Composable
internal fun PlaylistDrawer(
    playlists: List<MusicPlaylist>,
    favoritesCount: Int,
    destination: Destination,
    selectedPlaylistId: String?,
    actions: PlaylistDrawerActions,
) {
    val listState = rememberLazyListState()
    var reordering by remember { mutableStateOf(false) }
    ModalDrawerSheet(drawerContainerColor = AppSurface) {
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
            item(key = "drawer-title") {
                Text("Playlists", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(24.dp))
            }
            if (favoritesCount > 0) {
                item(key = "drawer-favorites") {
                    val selected = destination == Destination.FAVORITES
                    DrawerEntry("Favoritos · $favoritesCount", selected, leadingIcon = {
                        MusicBoxIcon(MusicBoxIcon.Bookmark, tint = if (selected) AppAccent else Color.LightGray, active = true)
                    }, onClick = actions.openFavorites)
                }
            }
            item(key = "drawer-playlist-controls") {
                PlaylistControls(reordering, onToggleReorder = { reordering = !reordering }, onCreate = actions.createPlaylist)
            }
            itemsIndexed(playlists, key = { _, playlist -> playlist.id }, contentType = { _, _ -> "playlist" }) { index, playlist ->
                val reorder = rememberReorderState(playlist.id)
                Row(
                    Modifier.fillMaxWidth().animateItem().clip(RoundedCornerShape(18.dp))
                        .background(if (reorder.isDragging) AppAccent.copy(alpha = 0.3f) else Color.Transparent),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlaylistTypeIcon(isYouTube = playlist.sourcePlaylistId != null)
                    DrawerEntry(
                        playlist.name,
                        destination == Destination.PLAYLIST && selectedPlaylistId == playlist.id,
                        modifier = Modifier.weight(1f),
                        onClick = { actions.openPlaylist(playlist) },
                    )
                    if (reordering) {
                        ReorderHandle(
                            state = reorder,
                            listState = listState,
                            itemKey = playlist.id,
                            index = index,
                            itemCount = playlists.size,
                            stepHeight = 58.dp,
                            label = "Arrastrar para reordenar playlist",
                            onMove = { steps -> actions.movePlaylist(playlist.id, steps) },
                        )
                    } else {
                        PlaylistMenu(playlist, actions)
                    }
                }
            }
        }
        val settingsSelected = destination == Destination.SETTINGS
        DrawerEntry("Ajustes", settingsSelected, leadingIcon = {
            MusicBoxIcon(MusicBoxIcon.Settings, tint = if (settingsSelected) AppAccent else Color.LightGray)
        }, onClick = actions.openSettings)
    }
}

@Composable
private fun PlaylistControls(reordering: Boolean, onToggleReorder: () -> Unit, onCreate: () -> Unit) {
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Tus listas", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f), color = Color.LightGray)
        Row(
            Modifier.clickable(onClick = onToggleReorder)
                .semantics { contentDescription = if (reordering) "Terminar de ordenar playlists" else "Reordenar playlists"; role = Role.Button }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val tint = if (reordering) AppAccent else Color.LightGray
            MusicBoxIcon(if (reordering) MusicBoxIcon.Close else MusicBoxIcon.Sort, tint = tint, size = 21.dp)
            Text(if (reordering) "Listo" else "Ordenar", style = MaterialTheme.typography.labelSmall, color = tint)
        }
        Box(Modifier.clickable(onClick = onCreate).padding(8.dp)) {
            MusicBoxIcon(MusicBoxIcon.Add, tint = AppAccent)
        }
    }
}

@Composable
private fun PlaylistMenu(playlist: MusicPlaylist, actions: PlaylistDrawerActions) {
    var expanded by remember(playlist.id) { mutableStateOf(false) }
    Box {
        Box(Modifier.clickable { expanded = true }.padding(horizontal = 12.dp)) {
            MusicBoxIcon(MusicBoxIcon.More, tint = Color.LightGray)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (playlist.sourcePlaylistId == null) {
                DropdownMenuItem(text = { Text("Renombrar") }, onClick = {
                    expanded = false
                    actions.renamePlaylist(playlist)
                })
            }
            DropdownMenuItem(text = { Text("Quitar de MusicBox") }, onClick = {
                expanded = false
                actions.deletePlaylist(playlist)
            })
        }
    }
}
