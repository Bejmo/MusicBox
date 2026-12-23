package com.musicbox.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface

private data class BottomNavItem(val icon: MusicBoxIcon, val label: String, val selected: Boolean, val onClick: () -> Unit)

@Composable
internal fun AppBottomNavigation(
    destination: Destination,
    playlistsOpen: Boolean,
    queueCount: Int,
    downloadsActive: Boolean,
    onPlaylists: () -> Unit,
    onNavigate: (Destination) -> Unit,
) {
    val items = listOf(
        BottomNavItem(MusicBoxIcon.Playlist, "Playlists", playlistsOpen, onPlaylists),
        BottomNavItem(MusicBoxIcon.Library, "Biblioteca", destination in setOf(Destination.LIBRARY, Destination.FAVORITES)) {
            onNavigate(Destination.LIBRARY)
        },
        BottomNavItem(MusicBoxIcon.Queue, if (queueCount > 0) "Cola · $queueCount" else "Cola", destination == Destination.QUEUE) {
            onNavigate(Destination.QUEUE)
        },
        BottomNavItem(MusicBoxIcon.Downloads, if (downloadsActive) "Descargando" else "Descargas", destination == Destination.DOWNLOADS) {
            onNavigate(Destination.DOWNLOADS)
        },
    )
    Surface(color = AppSurface) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (icon, label, selected, onClick) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .background(if (selected) AppAccent.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable(onClick = onClick)
                        .heightIn(min = 58.dp)
                        .padding(vertical = 5.dp)
                        .semantics { contentDescription = label; role = Role.Tab },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    MusicBoxIcon(icon, tint = if (selected) AppAccent else Color.LightGray, size = 22.dp)
                    Text(label, color = if (selected) AppAccent else Color.LightGray, style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
