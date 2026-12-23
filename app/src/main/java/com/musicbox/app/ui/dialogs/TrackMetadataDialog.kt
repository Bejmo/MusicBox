package com.musicbox.app.ui.dialogs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.musicbox.app.artwork.saveCustomArtwork
import com.musicbox.app.data.MusicTrack
import kotlinx.coroutines.launch

@Composable
internal fun TrackMetadataDialog(track: MusicTrack, onSave: (MusicTrack) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var year by remember(track.id) { mutableStateOf(track.year?.toString().orEmpty()) }
    var artworkUri by remember(track.id) { mutableStateOf(track.artworkUri.orEmpty()) }
    val artworkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { saveCustomArtwork(context, track.id, uri) }.onSuccess { artworkUri = it }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar canción") },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(title, { title = it }, label = { Text("Título") }, singleLine = true)
                OutlinedTextField(artist, { artist = it }, label = { Text("Artista") }, singleLine = true)
                OutlinedTextField(album, { album = it }, label = { Text("Álbum") }, singleLine = true)
                OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Año") }, singleLine = true)
                OutlinedTextField(artworkUri, { artworkUri = it }, label = { Text("URL de carátula") }, singleLine = true)
                Button(onClick = { artworkPicker.launch(arrayOf("image/*")) }) { Text("Elegir imagen del dispositivo") }
            }
        },
        confirmButton = {
            Button(enabled = title.isNotBlank(), onClick = {
                onSave(track.copy(
                    title = title.trim(),
                    artist = artist.trim(),
                    album = album.trim(),
                    year = year.toIntOrNull(),
                    artworkUri = artworkUri.trim().takeIf { it.isNotBlank() },
                ))
            }) { Text("Guardar") }
        },
        dismissButton = { Button(onClick = onDismiss) { Text("Cancelar") } },
    )
}
