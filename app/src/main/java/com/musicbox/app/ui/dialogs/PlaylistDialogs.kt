package com.musicbox.app.ui.dialogs

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.ui.theme.DestructiveRed

@Composable
internal fun CreatePlaylistDialog(onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    PlaylistNameDialog("Crear playlist local", "Crear", "", onCreate, onDismiss)
}

@Composable
internal fun RenamePlaylistDialog(playlist: MusicPlaylist, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    PlaylistNameDialog("Renombrar playlist", "Guardar", playlist.name, onRename, onDismiss)
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true)
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { onConfirm(name) }) { Text(confirmLabel) }
        },
        dismissButton = { Button(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** @param playlist null for the whole library. */
@Composable
internal fun RefreshMetadataDialog(playlist: MusicPlaylist?, onRefresh: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Actualizar metadatos") },
        text = {
            val source = if (playlist == null) "la biblioteca que vienen de YouTube" else "«${playlist.name}»"
            val note = if (playlist == null) "Tardará un rato si tienes muchas: deja la app abierta." else "También se buscará la letra de las que no la tengan."
            Text("Se volverán a leer de YouTube los datos de todas las canciones de $source. Los cambios que hayas hecho a mano en título, artista, álbum, año o carátula se perderán. $note")
        },
        confirmButton = { Button(onClick = onRefresh) { Text("Actualizar") } },
        dismissButton = { Button(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
internal fun DeletePlaylistDialog(playlist: MusicPlaylist, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quitar playlist de MusicBox") },
        text = {
            val youtubeNote = if (playlist.sourcePlaylistId != null) "La playlist original de YouTube no se modificará. " else ""
            Text("${youtubeNote}Se quitará «${playlist.name}» de MusicBox. También se borrarán los archivos de las canciones que no estén en otra playlist ni en Favoritos; las que estén sonando o en la cola, cuando acaben.")
        },
        confirmButton = {
            Button(onClick = onDelete, colors = ButtonDefaults.buttonColors(containerColor = DestructiveRed, contentColor = Color.White)) { Text("Eliminar") }
        },
        dismissButton = { Button(onClick = onDismiss) { Text("Cancelar") } },
    )
}
