package com.musicbox.app.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.theme.AppAccent

@Composable
internal fun DrawerEntry(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) AppAccent.copy(alpha = 0.22f) else Color.Transparent,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            leadingIcon?.invoke()
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = if (leadingIcon == null) 0.dp else 12.dp), color = if (selected) AppAccent else Color.White)
        }
    }
}

@Composable
internal fun PlaylistTypeIcon(isYouTube: Boolean) {
    Surface(
        modifier = Modifier.padding(start = 16.dp, end = 8.dp).size(38.dp),
        shape = RoundedCornerShape(12.dp),
        color = AppAccent.copy(alpha = if (isYouTube) 0.18f else 0.12f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            MusicBoxIcon(if (isYouTube) MusicBoxIcon.YouTubePlaylist else MusicBoxIcon.Playlist, tint = AppAccent, size = 22.dp)
        }
    }
}
