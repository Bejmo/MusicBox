package com.musicbox.app.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface

/** Menu button, title and the optional sleep timer and refresh buttons (hidden when null). */
@Composable
internal fun AppTopBar(
    title: String,
    onMenu: () -> Unit,
    timerActive: Boolean,
    onTimer: (() -> Unit)?,
    refreshing: Boolean,
    onRefresh: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = RoundedCornerShape(14.dp), color = AppSurface, modifier = Modifier.clickable(onClick = onMenu)) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) { MusicBoxIcon(MusicBoxIcon.Menu) }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).padding(start = 16.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onTimer != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (timerActive) AppAccent.copy(alpha = 0.3f) else AppSurface,
                modifier = Modifier.clickable(onClick = onTimer),
            ) {
                Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    MusicBoxIcon(MusicBoxIcon.Timer, tint = if (timerActive) AppAccent else Color.White)
                }
            }
            Spacer(Modifier.size(8.dp))
        }
        if (onRefresh != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (refreshing) AppSurface.copy(alpha = 0.5f) else AppSurface,
                modifier = Modifier.clickable(enabled = !refreshing, onClick = onRefresh)
                    .semantics { contentDescription = "Actualizar playlist"; role = Role.Button },
            ) {
                Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    MusicBoxIcon(MusicBoxIcon.Refresh, tint = if (refreshing) Color.Gray else Color.White)
                }
            }
            Spacer(Modifier.size(8.dp))
        }
    }
}
