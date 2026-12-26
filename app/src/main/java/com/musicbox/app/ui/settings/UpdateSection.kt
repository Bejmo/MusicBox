package com.musicbox.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.musicbox.app.BuildConfig
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppOnAccent
import com.musicbox.app.update.UpdateState

internal class UpdateActions(val check: () -> Unit, val download: () -> Unit, val install: () -> Unit)

/** The installed version and the way to a newer one. */
@Composable
internal fun UpdateSection(state: UpdateState, actions: UpdateActions, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text("Actualizaciones", style = MaterialTheme.typography.titleMedium)
        Text(
            "Versión instalada: ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.LightGray,
            modifier = Modifier.padding(top = 4.dp),
        )
        val message = when {
            BuildConfig.DEBUG -> "MusicBox Dev se instala desde el PC."
            state is UpdateState.Checking -> "Buscando…"
            state is UpdateState.UpToDate -> "Ya tienes la última versión."
            state is UpdateState.Available -> "La versión ${state.update.versionName} está disponible."
            state is UpdateState.Downloading -> "Descargando la versión ${state.update.versionName}…"
            state is UpdateState.Ready -> "La versión ${state.update.versionName} está lista. Se conservan tus canciones."
            state is UpdateState.Failed -> state.message
            else -> null
        }
        if (message != null) {
            Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }
        if (BuildConfig.DEBUG) return@Column
        if (state is UpdateState.Downloading) {
            val bar = Modifier.fillMaxWidth().padding(top = 12.dp)
            if (state.progress == null) {
                LinearProgressIndicator(bar, color = AppAccent)
            } else {
                LinearProgressIndicator(progress = { state.progress }, modifier = bar, color = AppAccent)
            }
            return@Column
        }
        val (label, action) = when (state) {
            is UpdateState.Available -> "Actualizar" to actions.download
            is UpdateState.Ready -> "Instalar" to actions.install
            else -> "Buscar actualizaciones" to actions.check
        }
        Button(
            onClick = action,
            enabled = state !is UpdateState.Checking,
            colors = ButtonDefaults.buttonColors(containerColor = AppAccent, contentColor = AppOnAccent),
            modifier = Modifier.padding(top = 12.dp),
        ) { Text(label) }
    }
}
