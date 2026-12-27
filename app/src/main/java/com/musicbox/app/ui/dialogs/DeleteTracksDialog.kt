package com.musicbox.app.ui.dialogs

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.ui.theme.DestructiveRed

@Composable
internal fun DeleteTracksDialog(tracks: List<MusicTrack>, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val single = tracks.singleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (single != null) "Eliminar canción" else "Eliminar canciones") },
        text = {
            Text(
                if (single != null) {
                    "Se eliminará «${single.title}» de la biblioteca y de las playlists locales. Las playlists sincronizadas la recuperarán al sincronizarse."
                } else {
                    "Se eliminarán ${tracks.size} canciones de la biblioteca y de las playlists locales. Las playlists sincronizadas las recuperarán al sincronizarse."
                },
            )
        },
        confirmButton = {
            Button(onClick = onDelete, colors = ButtonDefaults.buttonColors(containerColor = DestructiveRed, contentColor = Color.White)) { Text("Eliminar") }
        },
        dismissButton = { Button(onClick = onDismiss) { Text("Cancelar") } },
    )
}
