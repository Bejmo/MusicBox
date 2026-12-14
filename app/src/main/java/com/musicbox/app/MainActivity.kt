package com.musicbox.app

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.LocalAudioImporter
import com.musicbox.app.data.MusicBoxDatabase
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.download.DirectAudioDownloader
import com.musicbox.app.download.YouTubeAudioResolver
import com.musicbox.app.download.YouTubePlaylistService
import com.musicbox.app.download.YouTubePlaylistSynchronizer
import com.musicbox.app.player.LocalAudioPlayer
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL

private val AppBackground = Color(0xFF111112)
private val AppSurface = Color(0xFF242426)
private val AppAccent = Color(0xFF9690D8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = MusicLibraryRepository(MusicBoxDatabase.getInstance(this).musicBoxDao())
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AppAccent,
                    onPrimary = Color.White,
                    background = AppBackground,
                    onBackground = Color.White,
                    surface = AppSurface,
                    onSurface = Color.White,
                    secondary = AppAccent,
                ),
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = AppBackground) {
                    val player = remember { LocalAudioPlayer(applicationContext, repository) }
                    DisposableEffect(player) { onDispose { player.release() } }
                    MusicBoxScreen(repository, player)
                }
            }
        }
    }
}

private enum class Destination { LIBRARY, FAVORITES, QUEUE, DOWNLOADS, PLAYER, PLAYLIST }

@Composable
private fun MusicBoxScreen(repository: MusicLibraryRepository, player: LocalAudioPlayer) {
    val tracks by repository.tracks.collectAsState(initial = emptyList())
    val playlists by repository.playlists.collectAsState(initial = emptyList())
    val favorites by repository.favorites.collectAsState(initial = emptyList())
    val playback by player.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val youtubeResolver = remember(context) { YouTubeAudioResolver(context) }
    val audioDownloader = remember { DirectAudioDownloader() }
    val youtubePlaylistService = remember { YouTubePlaylistService() }
    val playlistSynchronizer = remember(context, repository) {
        YouTubePlaylistSynchronizer(
            youtubePlaylistService,
            youtubeResolver,
            audioDownloader,
            repository,
            File(context.filesDir, "music"),
        )
    }
    val importer = remember(context) {
        LocalAudioImporter(context.contentResolver, File(context.filesDir, "music"))
    }
    var destination by remember { mutableStateOf(Destination.LIBRARY) }
    var selectedPlaylist by remember { mutableStateOf<MusicPlaylist?>(null) }
    var showDownloadDialog by remember { mutableStateOf(false) }
    var youtubeUrl by remember { mutableStateOf("") }
    var downloadMessage by remember { mutableStateOf("") }
    var downloading by remember { mutableStateOf(false) }
    val importAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { importer.import(uri) }
                .onSuccess { repository.saveTrack(it) }
                .onFailure { downloadMessage = it.message ?: "No se pudo importar el audio" }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = AppSurface) {
                Text("MusicBox", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(24.dp))
                DrawerEntry("Inicio", destination == Destination.PLAYER) {
                    destination = if (playback.track == null) Destination.LIBRARY else Destination.PLAYER
                }
                DrawerEntry("Mi música · ${tracks.size}", destination == Destination.LIBRARY) {
                    destination = Destination.LIBRARY
                }
                if (favorites.isNotEmpty()) {
                    DrawerEntry("♥  Favoritos · ${favorites.size}", destination == Destination.FAVORITES) {
                        destination = Destination.FAVORITES
                    }
                }
                DrawerEntry("☷  Cola", destination == Destination.QUEUE) { destination = Destination.QUEUE }
                DrawerEntry(
                    if (downloading) "↓  Descargas · En curso" else "↓  Descargas",
                    destination == Destination.DOWNLOADS,
                ) { destination = Destination.DOWNLOADS }
                Spacer(Modifier.height(16.dp))
                Text("PLAYLISTS", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = Color.LightGray)
                playlists.forEach { playlist ->
                    DrawerEntry(playlist.name, destination == Destination.PLAYLIST && selectedPlaylist?.id == playlist.id) {
                        selectedPlaylist = playlist
                        destination = Destination.PLAYLIST
                    }
                }
            }
        },
    ) {
        Column(Modifier.fillMaxSize().background(AppBackground)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = RoundedCornerShape(14.dp), color = AppSurface, modifier = Modifier.clickable {
                    scope.launch { drawerState.open() }
                }) {
                    Text("☰", modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    text = screenTitle(destination, selectedPlaylist),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).padding(start = 16.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(shape = RoundedCornerShape(12.dp), color = AppSurface, modifier = Modifier.clickable {
                    youtubeUrl = selectedPlaylist?.sourceUrl.orEmpty()
                    downloadMessage = ""
                    showDownloadDialog = true
                }) {
                    Text("↓", modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.size(8.dp))
                Surface(shape = RoundedCornerShape(12.dp), color = AppSurface, modifier = Modifier.clickable { importAudio.launch(arrayOf("audio/*")) }) {
                    Text("＋", modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (destination) {
                    Destination.LIBRARY -> TrackList(
                        title = "${tracks.size} canciones",
                        tracks = tracks,
                        onPlay = { player.playNow(it, PlaybackSource.LIBRARY) },
                        onPlayNext = { player.playNext(it, PlaybackSource.LIBRARY) },
                        onEnqueue = { player.enqueue(it, PlaybackSource.LIBRARY) },
                        onFavorite = { track -> scope.launch { repository.setFavorite(track.id, !track.isFavorite) } },
                    )
                    Destination.FAVORITES -> TrackList(
                        title = "${favorites.size} favoritas",
                        tracks = favorites,
                        onPlay = { player.playNow(it, PlaybackSource.FAVORITES) },
                        onPlayNext = { player.playNext(it, PlaybackSource.FAVORITES) },
                        onEnqueue = { player.enqueue(it, PlaybackSource.FAVORITES) },
                        onFavorite = { track -> scope.launch { repository.setFavorite(track.id, false) } },
                        emptyText = "Marca canciones con ♥ para verlas aquí",
                    )
                    Destination.PLAYLIST -> {
                        val playlist = selectedPlaylist
                        if (playlist == null) EmptyState("Elige una playlist") else {
                            val playlistTracks by remember(playlist.id) { repository.tracksInPlaylist(playlist.id) }
                                .collectAsState(initial = emptyList())
                            TrackList(
                                title = "${playlistTracks.size} canciones",
                                tracks = playlistTracks,
                                onPlay = { player.playNow(it, PlaybackSource.PLAYLIST, playlist.id) },
                                onPlayNext = { player.playNext(it, PlaybackSource.PLAYLIST, playlist.id) },
                                onEnqueue = { player.enqueue(it, PlaybackSource.PLAYLIST, playlist.id) },
                                onFavorite = { track -> scope.launch { repository.setFavorite(track.id, !track.isFavorite) } },
                            )
                        }
                    }
                    Destination.PLAYER -> FullPlayer(
                        playback.track,
                        playback.isPlaying,
                        player::togglePlayback,
                        player::skipToPrevious,
                        player::skipToNext,
                    )
                    Destination.QUEUE -> QueueView(
                        playback.queue.map { it.track },
                        currentTrackId = playback.track?.id,
                        currentQueueIndex = playback.queueCursor,
                        onPlay = player::playQueueItem,
                        onRemove = player::removeFromQueue,
                        onMove = player::moveInQueue,
                        onClear = player::clearQueue,
                    )
                    Destination.DOWNLOADS -> DownloadsView(downloading, downloadMessage)
                }
            }

            if (playback.track != null && destination != Destination.PLAYER) {
                MiniPlayer(playback.track!!, playback.isPlaying, onOpen = { destination = Destination.PLAYER }, onToggle = player::togglePlayback)
            }
        }
    }

    if (showDownloadDialog) {
        AlertDialog(
            onDismissRequest = { showDownloadDialog = false },
            title = { Text("Descargar de YouTube") },
            text = {
                Column {
                    OutlinedTextField(
                        value = youtubeUrl,
                        onValueChange = { youtubeUrl = it },
                        label = { Text("Enlace de vídeo o playlist") },
                        singleLine = true,
                    )
                    Text(
                        "Las playlists públicas y no listadas se sincronizan sin iniciar sesión. Actualizar refleja sus canciones y su orden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.LightGray,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    if (downloadMessage.isNotBlank()) Text(downloadMessage, modifier = Modifier.padding(top = 12.dp))
                }
            },
            confirmButton = {
                Button(enabled = !downloading && youtubeUrl.isNotBlank(), onClick = {
                    scope.launch {
                        downloading = true
                        try {
                            val playlistId = youtubePlaylistService.extractPlaylistId(youtubeUrl)
                            if (playlistId != null) {
                                val playlist = playlistSynchronizer.sync(youtubeUrl) { downloadMessage = it }
                                selectedPlaylist = playlist
                                destination = Destination.PLAYLIST
                            } else {
                                downloadMessage = "Resolviendo audio con YouTube…"
                                var resolved = youtubeResolver.resolve(youtubeUrl)
                                val musicDirectory = File(context.filesDir, "music")
                                val file = try {
                                    audioDownloader.download(resolved, musicDirectory)
                                } catch (error: Exception) {
                                    if (error.message?.contains("YouTube no confirmó la atestación del stream") != true) throw error
                                    downloadMessage = "Reintentando con una identidad nueva…"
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
                            }
                        } catch (error: Exception) {
                            downloadMessage = error.message ?: "No se pudo descargar el audio"
                        } finally {
                            downloading = false
                        }
                    }
                }) {
                    Text(
                        when {
                            downloading -> "Procesando…"
                            youtubePlaylistService.extractPlaylistId(youtubeUrl) != null -> "Sincronizar playlist"
                            else -> "Descargar canción"
                        },
                    )
                }
            },
            dismissButton = { Button(onClick = { showDownloadDialog = false }) { Text("Cerrar") } },
        )
    }
}

@Composable
private fun DownloadsView(isDownloading: Boolean, message: String) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (isDownloading) {
            CircularProgressIndicator(color = AppAccent)
            Text("Descarga en curso", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 20.dp))
        } else {
            Text(if (message.isBlank()) "No hay descargas activas" else "Estado de la última descarga",
                style = MaterialTheme.typography.titleLarge)
        }
        if (message.isNotBlank()) {
            Text(message, color = Color.LightGray, modifier = Modifier.padding(top = 12.dp))
        }
        if (isDownloading) {
            Text("Puedes cerrar el cuadro de descarga; la tarea seguirá en esta pantalla.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray,
                modifier = Modifier.padding(top = 16.dp))
        }
    }
}

@Composable
private fun DrawerEntry(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) AppAccent.copy(alpha = 0.22f) else Color.Transparent,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).clickable(onClick = onClick),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp), color = if (selected) AppAccent else Color.White)
    }
}

@Composable
private fun TrackList(
    title: String,
    tracks: List<MusicTrack>,
    onPlay: (MusicTrack) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onEnqueue: (MusicTrack) -> Unit,
    onFavorite: (MusicTrack) -> Unit,
    emptyText: String = "Tus canciones descargadas aparecerán aquí",
) {
    if (tracks.isEmpty()) {
        EmptyState(emptyText)
        return
    }
    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
        item {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 12.dp))
        }
        items(tracks, key = { it.id }) { track ->
            var menuExpanded by remember(track.id) { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                    .background(AppSurface).clickable { onPlay(track) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(track, 56)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.album, style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(formatDuration(track.durationMs), style = MaterialTheme.typography.bodyMedium, color = Color.LightGray)
                Text(
                    if (track.isFavorite) "♥" else "♡",
                    color = if (track.isFavorite) AppAccent else Color.LightGray,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.clickable { onFavorite(track) }.padding(start = 12.dp, end = 4.dp),
                )
                Box {
                    Text("⋮", style = MaterialTheme.typography.titleLarge, color = Color.LightGray,
                        modifier = Modifier.clickable { menuExpanded = true }.padding(horizontal = 8.dp))
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Reproducir ahora") }, onClick = { menuExpanded = false; onPlay(track) })
                        DropdownMenuItem(text = { Text("Reproducir a continuación") }, onClick = { menuExpanded = false; onPlayNext(track) })
                        DropdownMenuItem(text = { Text("Añadir al final de la cola") }, onClick = { menuExpanded = false; onEnqueue(track) })
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(track: MusicTrack, isPlaying: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp))
            .background(AppSurface).clickable(onClick = onOpen).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(track, 48)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = MaterialTheme.typography.bodySmall, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(onClick = onToggle, colors = ButtonDefaults.buttonColors(containerColor = AppAccent)) { Text(if (isPlaying) "Ⅱ" else "▶") }
    }
}

@Composable
private fun FullPlayer(track: MusicTrack?, isPlaying: Boolean, onToggle: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit) {
    if (track == null) {
        EmptyState("Reproduce una canción para abrir el reproductor")
        return
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Artwork(track, 300)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(track.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = MaterialTheme.typography.titleMedium, color = Color.LightGray, modifier = Modifier.padding(top = 8.dp))
            Text(track.album, style = MaterialTheme.typography.bodyLarge, color = Color.LightGray, modifier = Modifier.padding(top = 18.dp))
            track.year?.let { Text(it.toString(), style = MaterialTheme.typography.bodyMedium, color = Color.Gray) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(36.dp)) {
            Text("⤨", style = MaterialTheme.typography.headlineSmall, color = Color.LightGray)
            Text("|◀", style = MaterialTheme.typography.headlineSmall, color = Color.LightGray, modifier = Modifier.clickable(onClick = onPrevious))
            Button(onClick = onToggle, colors = ButtonDefaults.buttonColors(containerColor = AppAccent), shape = RoundedCornerShape(50)) {
                Text(if (isPlaying) "Ⅱ" else "▶", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Text("▶|", style = MaterialTheme.typography.headlineSmall, color = Color.LightGray, modifier = Modifier.clickable(onClick = onNext))
            Text("↻", style = MaterialTheme.typography.headlineSmall, color = Color.LightGray)
        }
    }
}

@Composable
private fun QueueView(
    tracks: List<MusicTrack>,
    currentTrackId: String?,
    currentQueueIndex: Int,
    onPlay: (String) -> Unit,
    onRemove: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onClear: () -> Unit,
) {
    if (tracks.isEmpty()) {
        EmptyState("La cola está vacía. Añade canciones desde el menú de una canción.")
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${tracks.size} canciones", modifier = Modifier.weight(1f), color = Color.LightGray)
            Text("Vaciar", color = AppAccent, modifier = Modifier.clickable(onClick = onClear).padding(8.dp))
        }
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (track.id == currentTrackId && index == currentQueueIndex) AppAccent.copy(alpha = 0.35f) else AppSurface)
                        .clickable { onPlay(track.id) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(track, 52)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("×", style = MaterialTheme.typography.titleLarge, color = Color.LightGray,
                        modifier = Modifier.clickable { onRemove(track.id) }.padding(horizontal = 8.dp))
                    Column {
                        Text("⌃", color = AppAccent, modifier = Modifier.clickable { onMove(track.id, -1) }.padding(horizontal = 6.dp))
                        Text("⌄", color = AppAccent, modifier = Modifier.clickable { onMove(track.id, 1) }.padding(horizontal = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Artwork(track: MusicTrack, sizeDp: Int) {
    val context = LocalContext.current
    val artwork by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, track.artworkUri, track.id) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val uri = track.artworkUri?.let(Uri::parse)
                val stream = when {
                    uri != null && uri.scheme in setOf("http", "https") -> {
                        (URL(uri.toString()).openConnection().apply {
                            connectTimeout = 5_000
                            readTimeout = 5_000
                        }).getInputStream()
                    }
                    uri != null -> context.contentResolver.openInputStream(uri)
                    track.id.matches(Regex("[A-Za-z0-9_-]{11}")) -> {
                        (URL("https://i.ytimg.com/vi/${track.id}/hqdefault.jpg").openConnection().apply {
                            connectTimeout = 5_000
                            readTimeout = 5_000
                        }).getInputStream()
                    }
                    else -> null
                }
                stream?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }
    Surface(
        modifier = Modifier.size(sizeDp.dp),
        color = Color(0xFF34343A),
        shape = RoundedCornerShape(if (sizeDp > 100) 28.dp else 12.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (artwork != null) {
                Image(
                    bitmap = artwork!!,
                    contentDescription = "Carátula de ${track.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text("♫", style = if (sizeDp > 100) MaterialTheme.typography.displayLarge else MaterialTheme.typography.headlineMedium, color = AppAccent)
            }
        }
    }
}

@Composable
private fun EmptyState(message: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(message, style = MaterialTheme.typography.bodyLarge, color = Color.LightGray)
    }
}

private fun screenTitle(destination: Destination, playlist: MusicPlaylist?): String = when (destination) {
    Destination.LIBRARY -> "Mi música"
    Destination.FAVORITES -> "Favoritos"
    Destination.QUEUE -> "Cola"
    Destination.DOWNLOADS -> "Descargas"
    Destination.PLAYER -> "Reproduciendo"
    Destination.PLAYLIST -> playlist?.name ?: "Playlist"
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs.coerceAtLeast(0) / 1000
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
