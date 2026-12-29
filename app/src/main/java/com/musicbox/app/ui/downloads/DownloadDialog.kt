package com.musicbox.app.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.musicbox.app.download.DownloadState
import com.musicbox.app.spotify.SpotifyLinks
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.youtube.YouTubeIds

@Composable
internal fun DownloadDialog(
    initialUrl: String,
    state: DownloadState,
    onDownload: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val queued = state.queue.active.size
    var url by rememberSaveable { mutableStateOf(initialUrl) }
    val spotify = SpotifyLinks.findList(url)
    val isUnsupported = SpotifyLinks.isSpotify(url) && spotify == null
    AlertDialog(
        modifier = Modifier.fillMaxWidth(),
        onDismissRequest = onDismiss,
        title = { Text("Añadir de YouTube o Spotify") },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Enlace de vídeo, playlist o álbum") },
                    singleLine = true,
                    isError = isUnsupported,
                )
                Text(
                    when {
                        isUnsupported -> "De Spotify solo se pueden añadir playlists y álbumes, con su enlace de open.spotify.com."
                        spotify?.isAlbum == true -> "Las canciones se buscan y se descargan de YouTube, y el álbum se añade también como playlist. Las que no se encuentren quedarán en su sitio para que las elijas."
                        spotify != null -> "Las canciones se buscan y se descargan de YouTube. Las que no se encuentren quedarán en su sitio para que las elijas. Spotify solo deja ver las 100 primeras."
                        else -> "Las playlists públicas y no listadas se sincronizan sin iniciar sesión. Actualizar refleja sus canciones y su orden."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.LightGray,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (queued > 0) {
                    Text(
                        "Hay $queued ${if (queued == 1) "descarga" else "descargas"} en la cola. Esta irá después, en la posición ${queued + 1}.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 14.dp).fillMaxWidth()
                            .background(AppAccent.copy(alpha = 0.17f), RoundedCornerShape(12.dp)).padding(12.dp),
                    )
                }
                if (state.message.isNotBlank()) Text(state.message, modifier = Modifier.padding(top = 12.dp))
            }
        },
        confirmButton = {
            Button(enabled = url.isNotBlank() && !isUnsupported, onClick = { onDownload(url) }) {
                Text(
                    when {
                        queued > 0 -> "Añadir a la cola"
                        spotify?.isAlbum == true -> "Descargar álbum"
                        spotify != null || YouTubeIds.extractPlaylistId(url) != null -> "Sincronizar playlist"
                        else -> "Descargar canción"
                    },
                )
            }
        },
        dismissButton = { Button(onClick = onDismiss) { Text("Cerrar") } },
    )
}
