package com.musicbox.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicBoxDatabase
import com.musicbox.app.data.LocalAudioImporter
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.player.LocalAudioPlayer
import com.musicbox.app.download.DirectAudioDownloader
import com.musicbox.app.download.YouTubeAudioResolver
import com.musicbox.app.data.MusicTrack
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = MusicLibraryRepository(MusicBoxDatabase.getInstance(this).musicBoxDao())
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val player = remember { LocalAudioPlayer(applicationContext) }
                    DisposableEffect(player) { onDispose { player.release() } }
                    LibraryScreen(repository, player)
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(repository: MusicLibraryRepository, player: LocalAudioPlayer) {
    val tracks by repository.tracks.collectAsState(initial = emptyList())
    val playlists by repository.playlists.collectAsState(initial = emptyList())
    val playback by player.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val youtubeResolver = remember(context) { YouTubeAudioResolver(context) }
    val audioDownloader = remember { DirectAudioDownloader() }
    var youtubeUrl by remember { androidx.compose.runtime.mutableStateOf("") }
    var downloadMessage by remember { androidx.compose.runtime.mutableStateOf("") }
    var downloading by remember { androidx.compose.runtime.mutableStateOf(false) }
    val importer = remember(context) { LocalAudioImporter(context.contentResolver, java.io.File(context.filesDir, "music")) }
    val importAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { repository.saveTrack(importer.import(uri)) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
    ) {
        item {
            Text("MusicBox", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = youtubeUrl,
                onValueChange = { youtubeUrl = it },
                label = { Text("Enlace o ID de YouTube") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Button(
                enabled = !downloading && youtubeUrl.isNotBlank(),
                onClick = {
                    scope.launch {
                        downloading = true
                        downloadMessage = "Resolviendo audio con YouTube…"
                        try {
                            var resolved = youtubeResolver.resolve(youtubeUrl)
                            val musicDirectory = java.io.File(context.filesDir, "music")
                            val file = try {
                                audioDownloader.download(resolved, musicDirectory)
                            } catch (error: Exception) {
                                if (error.message?.contains("YouTube no confirmó la atestación del stream") != true) {
                                    throw error
                                }
                                downloadMessage = "YouTube dejó pendiente la sesión; reintentando con una identidad nueva…"
                                resolved = youtubeResolver.resolve(youtubeUrl, freshAttestation = true)
                                audioDownloader.download(resolved, musicDirectory)
                            }
                            repository.saveTrack(
                                MusicTrack(
                                    id = resolved.videoId,
                                    title = resolved.title,
                                    artist = resolved.artist,
                                    album = "YouTube",
                                    durationMs = resolved.durationMs,
                                    filePath = file.absolutePath,
                                    artworkUri = null,
                                    mimeType = resolved.mimeType,
                                ),
                            )
                            downloadMessage = "Descargada: ${resolved.title}"
                        } catch (error: Exception) {
                            downloadMessage = error.message ?: "No se pudo descargar el audio"
                        } finally {
                            downloading = false
                        }
                    }
                },
            ) { Text(if (downloading) "Descargando…" else "Descargar desde YouTube") }
            if (downloadMessage.isNotBlank()) Text(downloadMessage, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(20.dp))
            Text("Playlists", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
        }
        if (playlists.isEmpty()) {
            item { Text("Tus playlists aparecerán aquí", style = MaterialTheme.typography.bodyMedium) }
        } else {
            items(playlists, key = { it.id }) { playlist ->
                Text(playlist.name, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
        }
        item {
            Spacer(Modifier.height(24.dp))
            Text("Biblioteca", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { importAudio.launch(arrayOf("audio/*")) }) { Text("Importar audio del dispositivo") }
        }
        if (tracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Tu biblioteca está vacía", style = MaterialTheme.typography.titleMedium)
                    Text("Las canciones descargadas se guardarán aquí", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            items(tracks, key = { it.id }) { track ->
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                ) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium)
                    Text(track.artist, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { player.play(track) }) { Text("Reproducir") }
                }
            }
        }
        playback.track?.let { track ->
            item {
                Spacer(Modifier.height(16.dp))
                Text("Reproduciendo: ${track.title}", style = MaterialTheme.typography.titleMedium)
                Button(onClick = player::togglePlayback) {
                    Text(if (playback.isPlaying) "Pausar" else "Continuar")
                }
            }
        }
    }
}
