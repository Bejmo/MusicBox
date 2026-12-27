package com.musicbox.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.lyrics.formatSeconds
import com.musicbox.app.ui.navigation.LibraryTab
import com.musicbox.app.update.UpdateState

/** The settings that are changed in a panel. */
private enum class SettingsPanel { LIBRARY_TAB, LYRICS_OFFSET, BACKUP }

/** The updates first, and then the settings in groups. Each row shows its value and opens a panel to change it. */
@Composable
internal fun SettingsView(
    defaultLibraryTab: LibraryTab,
    onDefaultLibraryTab: (LibraryTab) -> Unit,
    lyricsOffsetMs: Long,
    onLyricsOffset: (Long) -> Unit,
    updateState: UpdateState,
    updateActions: UpdateActions,
    backup: BackupUiState,
    backupActions: BackupActions,
) {
    var panel by rememberSaveable { mutableStateOf<SettingsPanel?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        SettingsCard { UpdateSection(updateState, updateActions, Modifier.padding(16.dp)) }
        SettingsGroup("Biblioteca") {
            SettingsRow("Pestaña inicial", defaultLibraryTab.label) { panel = SettingsPanel.LIBRARY_TAB }
        }
        SettingsGroup("Letras") {
            SettingsRow("Desfase", "${formatSeconds(lyricsOffsetMs)} s") { panel = SettingsPanel.LYRICS_OFFSET }
        }
        SettingsGroup("Copia de seguridad") {
            // One thing at a time.
            fun whenFree(action: () -> Unit) {
                if (backup.work == null) action()
            }
            SettingsRow("Exportar", backup.work?.takeIf { it == BackupWork.EXPORTING }?.label.orEmpty()) { whenFree { panel = SettingsPanel.BACKUP } }
            SettingsRow("Restaurar", backup.work?.takeIf { it == BackupWork.RESTORING }?.label.orEmpty()) { whenFree(backupActions.restore) }
            if (backup.songsWithoutAudio > 0) {
                SettingsRow("Descargar canciones que faltan", backup.songsWithoutAudio.toString()) { whenFree(backupActions.downloadSongs) }
            }
        }
    }
    when (panel) {
        SettingsPanel.LIBRARY_TAB -> SettingsSheet(onDismiss = { panel = null }) { close ->
            SettingsOptions(
                title = "Pestaña inicial",
                description = "Con la que se abre la Biblioteca al iniciar la app.",
                options = LibraryTab.entries,
                current = defaultLibraryTab,
                label = LibraryTab::label,
                onSelect = {
                    onDefaultLibraryTab(it)
                    close()
                },
            )
        }
        SettingsPanel.LYRICS_OFFSET -> SettingsSheet(onDismiss = { panel = null }) { LyricsOffsetSection(lyricsOffsetMs, onLyricsOffset) }
        SettingsPanel.BACKUP -> SettingsSheet(onDismiss = { panel = null }) { close ->
            BackupExportSection(backup.importedAudio) {
                close()
                backupActions.export(it)
            }
        }
        null -> Unit
    }
}
