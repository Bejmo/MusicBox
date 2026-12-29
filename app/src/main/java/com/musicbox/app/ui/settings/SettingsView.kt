package com.musicbox.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.musicbox.app.backup.AutomaticBackupState
import com.musicbox.app.player.TransitionMode
import com.musicbox.app.ui.lyrics.formatSeconds
import com.musicbox.app.ui.navigation.LibraryTab
import com.musicbox.app.update.UpdateState
import com.musicbox.app.youtube.AudioQuality

/** The settings that are changed in a panel. */
private enum class SettingsPanel { LIBRARY_TAB, TRANSITION, LYRICS_OFFSET, DOWNLOAD_QUALITY }

private val AudioQuality.label: String
    get() = when (this) {
        AudioQuality.NORMAL -> "Normal (AAC)"
        AudioQuality.SAVER -> "Ahorro (Opus)"
    }

/** The updates first, and then the settings in groups. Each row shows its value and opens a panel, or a screen, to change it. */
@Composable
internal fun SettingsView(
    defaultLibraryTab: LibraryTab,
    onDefaultLibraryTab: (LibraryTab) -> Unit,
    transitionMode: TransitionMode,
    onTransitionMode: (TransitionMode) -> Unit,
    transitionSeconds: Int,
    onTransitionSeconds: (Int) -> Unit,
    lyricsOffsetMs: Long,
    onLyricsOffset: (Long) -> Unit,
    downloadQuality: AudioQuality,
    onDownloadQuality: (AudioQuality) -> Unit,
    updateState: UpdateState,
    updateActions: UpdateActions,
    automaticBackup: AutomaticBackupState,
    onBackups: () -> Unit,
) {
    var panel by rememberSaveable { mutableStateOf<SettingsPanel?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        SettingsCard { UpdateSection(updateState, updateActions, Modifier.padding(16.dp)) }
        SettingsGroup("Biblioteca") {
            SettingsRow("Pestaña inicial", defaultLibraryTab.label) { panel = SettingsPanel.LIBRARY_TAB }
        }
        SettingsGroup("Reproducción") {
            SettingsRow("Transición", transitionLabel(transitionMode, transitionSeconds)) { panel = SettingsPanel.TRANSITION }
        }
        SettingsGroup("Letras") {
            SettingsRow("Desfase", "${formatSeconds(lyricsOffsetMs)} s") { panel = SettingsPanel.LYRICS_OFFSET }
        }
        SettingsGroup("Descargas") {
            SettingsRow("Calidad", downloadQuality.label) { panel = SettingsPanel.DOWNLOAD_QUALITY }
        }
        SettingsGroup("Datos") {
            SettingsRow(
                "Copia de seguridad",
                if (automaticBackup.failed) "No se pudo guardar" else automaticBackup.lastBackupAt?.let(::backupDate) ?: "Sin copia",
                valueColor = if (automaticBackup.failed) MaterialTheme.colorScheme.error else Color.LightGray,
                onClick = onBackups,
            )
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
        SettingsPanel.TRANSITION -> SettingsSheet(onDismiss = { panel = null }) {
            TransitionSection(transitionMode, onTransitionMode, transitionSeconds, onTransitionSeconds)
        }
        SettingsPanel.LYRICS_OFFSET -> SettingsSheet(onDismiss = { panel = null }) { LyricsOffsetSection(lyricsOffsetMs, onLyricsOffset) }
        SettingsPanel.DOWNLOAD_QUALITY -> SettingsSheet(onDismiss = { panel = null }) { close ->
            SettingsOptions(
                title = "Calidad de descarga",
                description = "Ahorro ocupa cerca de un 45 % menos, con algo menos de calidad: se nota sobre todo con buenos auriculares. " +
                    "Se aplica a las próximas descargas; las canciones que ya tienes no cambian.",
                options = AudioQuality.entries,
                current = downloadQuality,
                label = AudioQuality::label,
                onSelect = {
                    onDownloadQuality(it)
                    close()
                },
            )
        }
        null -> Unit
    }
}
