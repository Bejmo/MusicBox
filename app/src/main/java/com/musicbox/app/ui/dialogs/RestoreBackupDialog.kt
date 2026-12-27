package com.musicbox.app.ui.dialogs

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.musicbox.app.backup.LibraryBackup
import java.text.DateFormat
import java.util.Date

@Composable
internal fun RestoreBackupDialog(backup: LibraryBackup, onRestore: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restaurar copia de seguridad") },
        text = {
            val date = DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(backup.createdAt))
            val songs = if (backup.tracks.size == 1) "1 canción" else "${backup.tracks.size} canciones"
            val playlists = if (backup.playlists.size == 1) "1 playlist" else "${backup.playlists.size} playlists"
            Text(
                "Copia del $date, con $songs y $playlists.\n\n" +
                    "Tus playlists y ajustes de ahora se cambiarán por los de la copia, y no se puede deshacer. " +
                    "No se borra ninguna canción del móvil, y las que falten se descargarán de YouTube.",
            )
        },
        confirmButton = { Button(onClick = onRestore) { Text("Restaurar") } },
        dismissButton = { Button(onClick = onDismiss) { Text("Cancelar") } },
    )
}
