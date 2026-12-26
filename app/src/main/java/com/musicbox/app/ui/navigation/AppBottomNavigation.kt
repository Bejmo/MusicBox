package com.musicbox.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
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
import com.musicbox.app.ui.components.isLowAndWide
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface

private data class BottomNavItem(val icon: MusicBoxIcon, val label: String, val selected: Boolean, val onClick: () -> Unit)

@Composable
internal fun AppBottomNavigation(
    destination: Destination,
    /** The queue is in the player, so it only has a button while there is no song to open the player with. */
    queueCount: Int?,
    downloadsActive: Boolean,
    onNavigate: (Destination) -> Unit,
) {
    val items = listOfNotNull(
        // The settings are opened from here.
        BottomNavItem(MusicBoxIcon.Home, "Inicio", destination == Destination.HOME || destination == Destination.SETTINGS) {
            onNavigate(Destination.HOME)
        },
        BottomNavItem(MusicBoxIcon.Search, "Buscar", destination == Destination.SEARCH) { onNavigate(Destination.SEARCH) },
        BottomNavItem(MusicBoxIcon.Library, "Biblioteca", destination.isInLibrary) {
            onNavigate(Destination.LIBRARY)
        },
        queueCount?.let { count ->
            BottomNavItem(MusicBoxIcon.Queue, "Cola · $count", destination == Destination.QUEUE) { onNavigate(Destination.QUEUE) }
        },
        BottomNavItem(MusicBoxIcon.Downloads, if (downloadsActive) "Descargando" else "Descargas", destination == Destination.DOWNLOADS) {
            onNavigate(Destination.DOWNLOADS)
        },
    )
    val low = isLowAndWide()
    Surface(color = AppSurface) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (low) 2.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (icon, label, selected, onClick) ->
                val color = if (selected) AppAccent else Color.LightGray
                FlowRow(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .background(if (selected) AppAccent.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable(onClick = onClick)
                        .heightIn(min = if (low) 48.dp else 58.dp)
                        .padding(vertical = 5.dp)
                        .semantics { contentDescription = label; role = Role.Tab },
                    // One over the other, or side by side where height is short.
                    maxItemsInEachRow = if (low) 2 else 1,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.Center,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    MusicBoxIcon(icon, tint = color, size = 22.dp)
                    Text(label, color = color, style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
