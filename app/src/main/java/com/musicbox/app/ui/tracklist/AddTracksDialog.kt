package com.musicbox.app.ui.tracklist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.songIndex

/** Picks library songs that are not yet in the playlist. */
@Composable
internal fun AddTracksDialog(
    playlist: MusicPlaylist,
    libraryTracks: List<MusicTrack>,
    existingTrackIds: Set<String>,
    onDismiss: () -> Unit,
    onAdd: (List<MusicTrack>) -> Unit,
) {
    var query by remember(playlist.id) { mutableStateOf("") }
    val selectedIds = remember(playlist.id) { mutableStateListOf<String>() }
    val index = remember(libraryTracks, existingTrackIds) { songIndex(libraryTracks.filter { it.id !in existingTrackIds }) }
    val candidates = remember(index, query) { index.find(query) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir canciones a ${playlist.name}") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Buscar en Biblioteca") },
                    singleLine = true,
                )
                Text(if (selectedIds.size == 1) "1 seleccionada" else "${selectedIds.size} seleccionadas", color = Color.LightGray, modifier = Modifier.padding(vertical = 8.dp))
                if (candidates.isEmpty()) {
                    Text("No hay canciones disponibles para añadir", color = Color.Gray, modifier = Modifier.padding(vertical = 16.dp))
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(candidates, key = { it.id }) { track ->
                            val selected = track.id in selectedIds
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    if (selected) selectedIds.remove(track.id) else selectedIds.add(track.id)
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = selected, onCheckedChange = { checked ->
                                    if (checked && track.id !in selectedIds) selectedIds.add(track.id)
                                    else if (!checked) selectedIds.remove(track.id)
                                })
                                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = selectedIds.isNotEmpty(), onClick = {
                onAdd(libraryTracks.filter { it.id in selectedIds })
            }) { Text("Añadir") }
        },
        dismissButton = { Button(onClick = onDismiss) { Text("Cancelar") } },
    )
}
