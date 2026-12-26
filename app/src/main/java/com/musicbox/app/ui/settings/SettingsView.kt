package com.musicbox.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.update.UpdateState
import com.musicbox.app.youtube.AudioFormat

@Composable
internal fun SettingsView(
    downloadFormat: AudioFormat,
    onDownloadFormat: (AudioFormat) -> Unit,
    lyricsOffsetMs: Long,
    onLyricsOffset: (Long) -> Unit,
    updateState: UpdateState,
    updateActions: UpdateActions,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp)) {
        Text("Formato de descarga", style = MaterialTheme.typography.titleMedium)
        Text(
            "Solo afecta a las descargas nuevas. Si un vídeo no ofrece Opus, se guarda en M4A.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.LightGray,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
        Column(Modifier.selectableGroup()) {
            AudioFormat.entries.forEach { format ->
                val selected = format == downloadFormat
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onDownloadFormat(format) })
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = AppAccent))
                    Text(
                        when (format) {
                            AudioFormat.M4A -> "M4A (AAC)"
                            AudioFormat.OPUS -> "Opus"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
        LyricsOffsetSection(lyricsOffsetMs, onLyricsOffset, Modifier.padding(top = 24.dp))
        UpdateSection(updateState, updateActions, Modifier.padding(top = 24.dp))
    }
}
