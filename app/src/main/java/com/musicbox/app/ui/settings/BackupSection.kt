package com.musicbox.app.ui.settings

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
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
import com.musicbox.app.backup.AutomaticBackupState
import com.musicbox.app.backup.BackupFrequency
import com.musicbox.app.backup.ImportedAudio
import com.musicbox.app.backup.KEPT_BACKUPS
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppOnAccent
import java.text.DateFormat
import java.util.Date

/** What is being done with a backup. */
enum class BackupWork(val label: String) { EXPORTING("Exportando…"), RESTORING("Restaurando…") }

internal class BackupUiState(
    val work: BackupWork?,
    val importedAudio: ImportedAudio,
    /** Songs of a restored backup that are not on the phone. */
    val songsWithoutAudio: Int,
    val automatic: AutomaticBackupState,
)

internal class BackupActions(
    val export: (includeAudio: Boolean) -> Unit,
    val setFrequency: (BackupFrequency) -> Unit,
    /** Asks for the folder of the automatic backups, which are made this often from then on. */
    val chooseFolder: (BackupFrequency) -> Unit,
    /** Saves one in the folder already chosen. */
    val saveNow: () -> Unit,
    val restore: () -> Unit,
    val downloadSongs: () -> Unit,
)

private enum class BackupPanel { FREQUENCY, EXPORT }

/** When the last backup was made and a button to make one, then the automatic ones, and then the files. */
@Composable
internal fun BackupView(backup: BackupUiState, actions: BackupActions) {
    var panel by rememberSaveable { mutableStateOf<BackupPanel?>(null) }
    val automatic = backup.automatic

    // One thing at a time.
    fun whenFree(action: () -> Unit) {
        if (backup.work == null && !automatic.saving) action()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        SettingsCard {
            LastBackup(automatic) {
                whenFree {
                    // The folder may have been deleted.
                    if (automatic.folderName == null || automatic.failed) actions.chooseFolder(automatic.frequency) else actions.saveNow()
                }
            }
        }
        SettingsGroup("Automática") {
            SettingsRow("Frecuencia", automatic.frequency.label) { whenFree { panel = BackupPanel.FREQUENCY } }
            SettingsRow("Carpeta", automatic.folderName ?: "Sin elegir") { whenFree { actions.chooseFolder(automatic.frequency) } }
        }
        SettingsGroup("Archivo") {
            SettingsRow("Exportar a otro sitio", backup.work?.takeIf { it == BackupWork.EXPORTING }?.label.orEmpty()) { whenFree { panel = BackupPanel.EXPORT } }
            SettingsRow("Restaurar una copia", backup.work?.takeIf { it == BackupWork.RESTORING }?.label.orEmpty()) { whenFree(actions.restore) }
            if (backup.songsWithoutAudio > 0) {
                SettingsRow("Descargar canciones que faltan", backup.songsWithoutAudio.toString()) { whenFree(actions.downloadSongs) }
            }
        }
    }
    when (panel) {
        BackupPanel.FREQUENCY -> SettingsSheet(onDismiss = { panel = null }) { close -> AutomaticBackupSection(automatic, actions, close) }
        BackupPanel.EXPORT -> SettingsSheet(onDismiss = { panel = null }) { close ->
            BackupExportSection(backup.importedAudio) {
                close()
                actions.export(it)
            }
        }
        null -> Unit
    }
}

/** Why to have a backup is only explained while there is none. */
@Composable
private fun LastBackup(state: AutomaticBackupState, onSave: () -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Text(
            state.lastBackupAt?.let { "Última copia: ${backupDate(it)}" } ?: "Aún no tienes ninguna copia",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            if (state.lastBackupAt == null) {
                "Es recomendable tener una: si desinstalas la app o pierdes el móvil, es la única forma de recuperar tus playlists. Guárdala también fuera del móvil."
            } else {
                "Es recomendable guardar alguna también fuera del móvil."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Color.LightGray,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (state.failed) {
            Text(
                "No se ha podido guardar la última copia. Elige otra vez la carpeta.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Button(
            onClick = onSave,
            colors = ButtonDefaults.buttonColors(containerColor = AppAccent, contentColor = AppOnAccent),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) { Text(if (state.saving) "Guardando…" else "Hacer copia ahora") }
    }
}

internal fun backupDate(at: Long): String {
    val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
    return if (DateUtils.isToday(at)) "hoy, $time" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(at))
}

/** How often. Without a folder, choosing it asks for one. */
@Composable
private fun AutomaticBackupSection(state: AutomaticBackupState, actions: BackupActions, close: () -> Unit) {
    Column {
        SettingsOptions(
            title = "Copia automática",
            description = "Se guarda en la carpeta que elijas, al abrir MusicBox, y solo si algo ha cambiado. " +
                "Se conservan las $KEPT_BACKUPS últimas. No incluye los audios importados.",
            options = BackupFrequency.entries,
            current = state.frequency,
            label = BackupFrequency::label,
            onSelect = {
                close()
                if (it == BackupFrequency.NEVER || state.folderName != null) actions.setFrequency(it) else actions.chooseFolder(it)
            },
        )
    }
}

/** What a backup has, before choosing where to save it. */
@Composable
private fun BackupExportSection(imported: ImportedAudio, onExport: (includeAudio: Boolean) -> Unit) {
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
