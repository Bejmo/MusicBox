package com.musicbox.app.ui.tracklist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppBackground
import com.musicbox.app.ui.theme.AppSurface

/** Bulk actions shown while selecting. A null [onRemoveFromPlaylist] hides that button. */
@Composable
internal fun SelectionBar(
    selectedCount: Int,
    allVisibleSelected: Boolean,
    hasSelection: Boolean,
    localPlaylists: List<MusicPlaylist>,
    onToggleAll: () -> Unit,
    onClose: () -> Unit,
    onEnqueue: () -> Unit,
    onAddToPlaylist: (MusicPlaylist) -> Unit,
    onAddToNewPlaylist: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    var playlistMenu by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        color = AppSurface,
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (selectedCount == 1) "1 seleccionada" else "$selectedCount seleccionadas", color = Color.White, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (allVisibleSelected) "Quitar selección" else "Seleccionar todo",
                    color = AppAccent,
                    modifier = Modifier.clickable(onClick = onToggleAll).padding(horizontal = 8.dp, vertical = 10.dp),
                )
                Box(Modifier.clickable(onClick = onClose).padding(8.dp)) {
                    MusicBoxIcon(MusicBoxIcon.Close, tint = Color.LightGray)
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SelectionAction(MusicBoxIcon.Queue, "Cola", enabled = hasSelection, onClick = onEnqueue)
                Box {
                    SelectionAction(MusicBoxIcon.Add, "Playlist", enabled = hasSelection, onClick = { playlistMenu = true })
                    DropdownMenu(expanded = playlistMenu, onDismissRequest = { playlistMenu = false }) {
                        DropdownMenuItem(text = { Text("Nueva playlist") }, onClick = {
                            onAddToNewPlaylist()
                            playlistMenu = false
                        })
                        localPlaylists.forEach { playlist ->
                            DropdownMenuItem(text = { Text(playlist.name) }, onClick = {
                                onAddToPlaylist(playlist)
                                playlistMenu = false
                            })
                        }
                    }
                }
                if (onRemoveFromPlaylist != null) {
                    SelectionAction(MusicBoxIcon.Close, "Quitar", enabled = hasSelection, onClick = onRemoveFromPlaylist)
                }
                SelectionAction(MusicBoxIcon.Delete, "Eliminar", enabled = hasSelection, tint = Color(0xFFFF7777), onClick = onDelete)
            }
        }
    }
}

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
