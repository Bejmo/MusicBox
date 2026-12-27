package com.musicbox.app.ui.navigation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.MusicBoxIcon

/** Title of the screens that are not lists of songs, which have their own bar. */
@Composable
internal fun AppTopBar(title: String, onBack: (() -> Unit)? = null, onSettings: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(end = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (onBack != null) BarButton(MusicBoxIcon.Back, "Volver", onBack, Modifier.padding(start = 8.dp))
    Text(
        title,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(1f).padding(horizontal = if (onBack == null) 16.dp else 8.dp, vertical = 12.dp),
    )
    if (onSettings != null) BarButton(MusicBoxIcon.Settings, "Ajustes", onSettings)
}
