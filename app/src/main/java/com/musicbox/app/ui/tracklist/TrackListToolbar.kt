package com.musicbox.app.ui.tracklist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.theme.AppAccent

/** Bottom row of list buttons and the overflow menu. */
@Composable
internal fun TrackListToolbar(
    mode: TrackListMode,
    reorderMode: Boolean,
    refreshEnabled: Boolean,
    actions: TrackListActions,
    onSelect: () -> Unit,
    onToggleReorder: () -> Unit,
    onToggleSearch: () -> Unit,
    onSort: () -> Unit,
    onGroup: () -> Unit,
) {
    var moreMenu by remember { mutableStateOf(false) }
    fun item(action: () -> Unit): () -> Unit = {
        moreMenu = false
        action()
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.clickable(onClick = onSelect).padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Selection, tint = AppAccent) }
        if (mode == TrackListMode.LOCAL_PLAYLIST) {
            Box(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(if (reorderMode) AppAccent.copy(alpha = 0.24f) else Color.Transparent)
                    .clickable(onClick = onToggleReorder)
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
                Modifier.clickable(enabled = refreshEnabled, onClick = actions.refreshPlaylist).padding(horizontal = 8.dp)
                    .semantics { contentDescription = "Actualizar playlist"; role = Role.Button },
            ) { MusicBoxIcon(MusicBoxIcon.Refresh, tint = if (refreshEnabled) AppAccent else Color.Gray, size = 26.dp) }
        }
        Box(Modifier.clickable(onClick = onToggleSearch).padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Search, tint = AppAccent, size = 26.dp) }
        Box {
            Box(Modifier.clickable { moreMenu = true }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.More, tint = AppAccent) }
            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                if (mode == TrackListMode.LIBRARY) DropdownMenuItem(text = { Text("Importar audio") }, onClick = item(actions.importAudio))
                if (mode == TrackListMode.LOCAL_PLAYLIST) DropdownMenuItem(text = { Text("Añadir canciones") }, onClick = item(actions.addTracks))
                DropdownMenuItem(text = { Text("Ordenar por") }, onClick = item(onSort))
                DropdownMenuItem(text = { Text("Agrupar por") }, onClick = item(onGroup))
                when (mode) {
                    TrackListMode.LIBRARY, TrackListMode.FAVORITES -> Unit
                    TrackListMode.LOCAL_PLAYLIST -> {
                        DropdownMenuItem(text = { Text("Renombrar playlist") }, onClick = item(actions.renamePlaylist))
                        DropdownMenuItem(text = { Text("Eliminar playlist") }, onClick = item(actions.deletePlaylist))
                    }
                    TrackListMode.YOUTUBE_PLAYLIST -> {
                        DropdownMenuItem(text = { Text("Actualizar metadatos") }, onClick = item(actions.refreshMetadata))
                        DropdownMenuItem(text = { Text("Quitar playlist de MusicBox") }, onClick = item(actions.deletePlaylist))
                    }
                }
            }
        }
    }
}
