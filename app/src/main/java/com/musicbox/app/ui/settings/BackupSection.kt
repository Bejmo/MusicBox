package com.musicbox.app.ui.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.musicbox.app.backup.ImportedAudio
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppOnAccent

/** What is being done with a backup. */
enum class BackupWork(val label: String) { EXPORTING("Exportando…"), RESTORING("Restaurando…") }

internal class BackupUiState(
    val work: BackupWork?,
    val importedAudio: ImportedAudio,
    /** Songs of a restored backup that are not on the phone. */
    val songsWithoutAudio: Int,
)

internal class BackupActions(val export: (includeAudio: Boolean) -> Unit, val restore: () -> Unit, val downloadSongs: () -> Unit)

/** What a backup has, before choosing where to save it. */
@Composable
internal fun BackupExportSection(imported: ImportedAudio, onExport: (includeAudio: Boolean) -> Unit) {
    var includeAudio by rememberSaveable { mutableStateOf(false) }
    Column {
        Text("Exportar copia de seguridad", style = MaterialTheme.typography.titleMedium)
        Text(
            "Guarda en un archivo tus playlists, el orden, los favoritos, los datos de las canciones, las carátulas que has puesto tú y los ajustes. " +
                "Las canciones de YouTube no van dentro: se descargan otra vez al restaurar.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.LightGray,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
        if (imported.count > 0) {
            Row(
                Modifier.fillMaxWidth().toggleable(includeAudio, role = Role.Checkbox, onValueChange = { includeAudio = it }).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(includeAudio, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = AppAccent, checkmarkColor = AppOnAccent))
                Column(Modifier.padding(start = 12.dp)) {
                    val songs = if (imported.count == 1) "1 canción" else "${imported.count} canciones"
                    Text("Incluir audios importados", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "$songs · ${Formatter.formatShortFileSize(LocalContext.current, imported.bytes)}. No se pueden volver a descargar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.LightGray,
                    )
                }
            }
        }
        Button(
            onClick = { onExport(includeAudio) },
            colors = ButtonDefaults.buttonColors(containerColor = AppAccent, contentColor = AppOnAccent),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) { Text("Elegir dónde guardarla") }
    }
}
