package com.musicbox.app.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.DestructiveRed

/** @param onImport picks a file of another player to make the playlist from; null to not offer it. */
@Composable
internal fun CreatePlaylistDialog(onCreate: (String) -> Unit, onImport: (() -> Unit)?, onDismiss: () -> Unit) {
    PlaylistNameDialog("Nueva playlist", "Crear", "", onCreate, onDismiss, extra = if (onImport == null) null else ({ ImportButton(onImport) }))
}

/** As wide as its text. */
@Composable
private fun ImportButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        // The margin at the sides is what the name is longer by.
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, AppAccent),
        // The icon has 2 dp of margin of its own.
        contentPadding = PaddingValues(start = 8.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
    ) {
        MusicBoxIcon(MusicBoxIcon.Playlist, tint = AppAccent)
        Column(Modifier.padding(start = 10.dp)) {
            Text("Importar desde un archivo", style = MaterialTheme.typography.titleSmall, color = AppAccent)
            Text("M3U8 o XSPF, como los de AIMP", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
        }
    }
}

@Composable
internal fun RenamePlaylistDialog(playlist: MusicPlaylist, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    PlaylistNameDialog("Renombrar playlist", "Guardar", playlist.name, onRename, onDismiss)
}

/** @param extra goes under the name, which is then as wide as it. */
@Composable
private fun PlaylistNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(if (extra == null) Modifier else Modifier.width(IntrinsicSize.Max)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    // A text field asks for 280 dp: the limit keeps it from setting the width when there is something else.
                    modifier = Modifier.fillMaxWidth().then(if (extra == null) Modifier else Modifier.widthIn(max = 100.dp)),
                    label = { Text("Nombre") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onConfirm(name) }),
                )
                extra?.invoke()
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { onConfirm(name) }) { Text(confirmLabel) }
        },
        // Without a background, so that it does not stand out more than the button that confirms.
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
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
internal fun UnlinkPlaylistDialog(playlist: MusicPlaylist, onUnlink: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Convertir en playlist local") },
        text = {
            val missing = if (playlist.sourceName == "Spotify") "quedarán en su sitio para que las busques" else "no estarán"
            Text("«${playlist.name}» dejará de actualizarse desde ${playlist.sourceName} y podrás modificarla. Se queda con las canciones que tiene ahora: las que no se hayan descargado $missing. No se puede volver a enlazar, pero sí descargarla otra vez como una playlist aparte.")
        },
        confirmButton = { Button(onClick = onUnlink) { Text("Convertir") } },
        dismissButton = { Button(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
internal fun DeletePlaylistDialog(playlist: MusicPlaylist, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quitar playlist de MusicBox") },
        text = {
            val sourceNote = playlist.sourceName?.let { "La playlist original de $it no se modificará. " }.orEmpty()
            Text("${sourceNote}Se quitará «${playlist.name}» de MusicBox. También se borrarán los archivos de las canciones que no estén en otra playlist ni en Favoritos; las que estén sonando o en la cola, cuando acaben.")
        },
        confirmButton = {
            Button(onClick = onDelete, colors = ButtonDefaults.buttonColors(containerColor = DestructiveRed, contentColor = Color.White)) { Text("Eliminar") }
        },
        dismissButton = { Button(onClick = onDismiss) { Text("Cancelar") } },
    )
}
