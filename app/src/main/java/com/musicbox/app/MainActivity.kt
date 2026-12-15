package com.musicbox.app

import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.core.view.WindowCompat
import com.musicbox.app.data.LocalAudioImporter
import com.musicbox.app.data.MusicBoxDatabase
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.download.DirectAudioDownloader
import com.musicbox.app.download.YouTubeAudioResolver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import com.musicbox.app.download.YouTubePlaylistService
import com.musicbox.app.download.YouTubePlaylistSynchronizer
import com.musicbox.app.player.LocalAudioPlayer
import com.musicbox.app.player.QueuedTrack
import com.musicbox.app.player.RepeatMode
import com.musicbox.app.player.SleepTimerMode
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.util.Calendar
import java.util.UUID

private val AppBackground = Color(0xFF111112)
private val AppSurface = Color(0xFF242426)
private val AppAccent = Color(0xFF9690D8)

class MainActivity : ComponentActivity() {
    override fun onStop() {
        LocalAudioPlayer.activeInstance()?.checkpointPlaybackState()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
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
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        val player = remember { LocalAudioPlayer.getInstance(applicationContext, repository) }
                        MusicBoxScreen(repository, player)
                    }
                }
            }
        }
    }
}

private enum class Destination { LIBRARY, FAVORITES, QUEUE, DOWNLOADS, PLAYER, PLAYLIST }
private enum class TrackListMode { LIBRARY, FAVORITES, LOCAL_PLAYLIST, YOUTUBE_PLAYLIST }
private data class BottomNavItem(val icon: MusicBoxIcon, val label: String, val selected: Boolean, val onClick: () -> Unit)
private data class DownloadQueueItem(
    val id: String,
    val title: String,
    val artist: String,
    val status: String = "En espera",
    val progress: Float? = null,
    val error: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicBoxScreen(repository: MusicLibraryRepository, player: LocalAudioPlayer) {
    val tracks by repository.tracks.collectAsState(initial = emptyList())
    val playlists by repository.playlists.collectAsState(initial = emptyList())
    val localPlaylists = playlists.filter { it.sourcePlaylistId == null }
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
    var destinationBeforePlayer by remember { mutableStateOf(Destination.LIBRARY) }
    var miniPlayerCollapsed by remember { mutableStateOf(false) }
    var playerQueueVisible by remember { mutableStateOf(false) }
    var selectedPlaylist by remember { mutableStateOf<MusicPlaylist?>(null) }
    var reorderingPlaylists by remember { mutableStateOf(false) }
    var showDownloadDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showAddTracksDialog by remember { mutableStateOf(false) }
    var playlistMenuTarget by remember { mutableStateOf<MusicPlaylist?>(null) }
    var playlistToRename by remember { mutableStateOf<MusicPlaylist?>(null) }
    var playlistToDelete by remember { mutableStateOf<MusicPlaylist?>(null) }
    var renamedPlaylist by remember { mutableStateOf("") }
    var youtubeUrl by remember { mutableStateOf("") }
    var newPlaylistName by remember { mutableStateOf("") }
    var editingTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var downloadMessage by remember { mutableStateOf("") }
    var downloading by remember { mutableStateOf(false) }
    val downloadQueueState = remember { MutableStateFlow<List<DownloadQueueItem>>(emptyList()) }
    val downloadQueue by downloadQueueState.collectAsState()
    val lastProgressUpdates = remember { ConcurrentHashMap<String, Long>() }
    fun queueDownload(id: String, title: String, artist: String) {
        downloadQueueState.update { current ->
            if (current.any { it.id == id }) current else current + DownloadQueueItem(id, title, artist)
        }
    }
    fun updateDownload(id: String, transform: (DownloadQueueItem) -> DownloadQueueItem) {
        downloadQueueState.update { current -> current.map { if (it.id == id) transform(it) else it } }
    }
    fun reportDownloadProgress(id: String, downloaded: Long, total: Long) {
        val now = System.currentTimeMillis()
        val previous = lastProgressUpdates[id] ?: 0L
        if (now - previous < 120 && downloaded < total) return
        lastProgressUpdates[id] = now
        updateDownload(id) {
            it.copy(status = "Descargando…", progress = total.takeIf { it > 0L }?.let { size -> (downloaded.toFloat() / size).coerceIn(0f, 1f) })
        }
    }
    fun completeDownload(id: String) {
        downloadQueueState.update { current -> current.filterNot { it.id == id } }
        lastProgressUpdates.remove(id)
    }
    fun startDownload(sourceUrl: String) {
        if (downloading || sourceUrl.isBlank()) return
        youtubeUrl = sourceUrl
        downloadMessage = ""
        showDownloadDialog = false
        destination = Destination.DOWNLOADS
        downloading = true
        scope.launch {
            var activeDownloadId: String? = null
            try {
                val playlistId = youtubePlaylistService.extractPlaylistId(sourceUrl)
                if (playlistId != null) {
                    val playlist = playlistSynchronizer.sync(
                        sourceUrl = sourceUrl,
                        onProgress = { downloadMessage = it },
                        onTrackQueued = ::queueDownload,
                        onTrackStatus = { id, status -> updateDownload(id) { it.copy(status = status) } },
                        onTrackProgress = ::reportDownloadProgress,
                        onTrackCompleted = ::completeDownload,
                        onTrackFailed = { id, message -> updateDownload(id) { it.copy(status = "Error", error = message) } },
                        onPlaylistReady = { selectedPlaylist = it },
                    )
                    selectedPlaylist = playlist
                } else {
                    val requestedId = sourceUrl.substringAfterLast("v=").substringBefore('&').ifBlank { sourceUrl }
                    activeDownloadId = requestedId
                    queueDownload(requestedId, "Preparando canción…", "")
                    updateDownload(requestedId) { it.copy(status = "Resolviendo audio…") }
                    downloadMessage = "Resolviendo audio con YouTube…"
                    var resolved = youtubeResolver.resolve(sourceUrl)
                    updateDownload(requestedId) { it.copy(id = resolved.videoId, title = resolved.title, artist = resolved.artist, status = "Preparando audio…") }
                    val downloadId = resolved.videoId
                    activeDownloadId = downloadId
                    val musicDirectory = File(context.filesDir, "music")
                    val file = try {
                        updateDownload(downloadId) { it.copy(status = "Descargando…") }
                        audioDownloader.download(resolved, musicDirectory) { bytes, total ->
                            reportDownloadProgress(downloadId, bytes, total)
                        }
                    } catch (error: Exception) {
                        if (error.message?.contains("YouTube no confirmó la atestación del stream") != true) throw error
                        downloadMessage = "Reintentando con una identidad nueva…"
                        resolved = youtubeResolver.resolve(sourceUrl, freshAttestation = true)
                        audioDownloader.download(resolved, musicDirectory) { bytes, total ->
                            reportDownloadProgress(resolved.videoId, bytes, total)
                        }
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
                    completeDownload(downloadId)
                    downloadMessage = "Descargada: ${resolved.title}"
                }
            } catch (error: Exception) {
                downloadMessage = error.message ?: "No se pudo descargar el audio"
                activeDownloadId?.let { id -> updateDownload(id) { it.copy(status = "Error", error = downloadMessage) } }
            } finally {
                downloading = false
            }
        }
    }
    val deleteSelectedTracks: (List<MusicTrack>) -> Unit = { selected ->
        scope.launch {
            val ids = selected.map { it.id }.toSet()
            player.forgetTracks(ids)
            repository.deleteTracks(ids.toList())
        }
    }
    val addSelectedTracksToPlaylist: (List<MusicTrack>, String) -> Unit = { selected, playlistId ->
        scope.launch { repository.addTracksToPlaylist(playlistId, selected) }
    }
    fun openFullPlayer() {
        if (destination != Destination.PLAYER) destinationBeforePlayer = destination
        playerQueueVisible = false
        destination = Destination.PLAYER
    }
    fun collapseFullPlayer() {
        playerQueueVisible = false
        destination = destinationBeforePlayer.takeIf { it != Destination.PLAYER } ?: Destination.LIBRARY
    }
    BackHandler(enabled = destination == Destination.PLAYER) {
        if (playerQueueVisible) playerQueueVisible = false else collapseFullPlayer()
    }
    LaunchedEffect(
        playback.track?.id,
        playback.queue,
        playback.queueCursor,
        playback.currentSourceType,
        playback.currentSourcePlaylistId,
        playback.autoSourceType,
        playback.autoSourcePlaylistId,
        playback.shuffleEnabled,
        playback.repeatMode,
    ) {
        val neighbors = player.artworkNeighborTracks()
        neighbors.lastOrNull()?.let { preloadArtworkBitmap(context, it, 640) }
        neighbors.dropLast(1).forEach { preloadArtworkBitmap(context, it, 640) }
    }
    fun closeDrawer() {
        scope.launch { drawerState.close() }
    }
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
                Text("Playlists", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(24.dp))
                if (favorites.isNotEmpty()) {
                    DrawerEntry("Favoritos · ${favorites.size}", destination == Destination.FAVORITES, leadingIcon = {
                        MusicBoxIcon(MusicBoxIcon.Bookmark, tint = if (destination == Destination.FAVORITES) AppAccent else Color.LightGray, active = true)
                    }) {
                        destination = Destination.FAVORITES
                        closeDrawer()
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tus listas", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f), color = Color.LightGray)
                    Row(
                        Modifier.clickable { reorderingPlaylists = !reorderingPlaylists }
                            .semantics { contentDescription = if (reorderingPlaylists) "Terminar de ordenar playlists" else "Reordenar playlists"; role = Role.Button }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MusicBoxIcon(
                            if (reorderingPlaylists) MusicBoxIcon.Close else MusicBoxIcon.Sort,
                            tint = if (reorderingPlaylists) AppAccent else Color.LightGray,
                            size = 21.dp,
                        )
                        Text(if (reorderingPlaylists) "Listo" else "Ordenar", style = MaterialTheme.typography.labelSmall, color = if (reorderingPlaylists) AppAccent else Color.LightGray)
                    }
                    Box(Modifier.clickable {
                            newPlaylistName = ""
                            showCreatePlaylistDialog = true
                            closeDrawer()
                        }.padding(8.dp)) {
                        MusicBoxIcon(MusicBoxIcon.Add, tint = AppAccent)
                    }
                }
                playlists.forEach { playlist ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        PlaylistTypeIcon(isYouTube = playlist.sourcePlaylistId != null)
                        DrawerEntry(
                            playlist.name,
                            destination == Destination.PLAYLIST && selectedPlaylist?.id == playlist.id,
                            modifier = Modifier.weight(1f),
                        ) {
                            selectedPlaylist = playlist
                            destination = Destination.PLAYLIST
                            closeDrawer()
                        }
                        if (reorderingPlaylists) {
                            Column {
                                Box(Modifier.clickable { scope.launch { repository.movePlaylist(playlist.id, -1) } }.padding(6.dp)) {
                                    MusicBoxIcon(MusicBoxIcon.MoveUp, tint = AppAccent, size = 19.dp)
                                }
                                Box(Modifier.clickable { scope.launch { repository.movePlaylist(playlist.id, 1) } }.padding(6.dp)) {
                                    MusicBoxIcon(MusicBoxIcon.MoveDown, tint = AppAccent, size = 19.dp)
                                }
                            }
                        } else {
                            Box {
                                Box(Modifier.clickable { playlistMenuTarget = playlist }.padding(horizontal = 12.dp)) {
                                    MusicBoxIcon(MusicBoxIcon.More, tint = Color.LightGray)
                                }
                                DropdownMenu(
                                    expanded = playlistMenuTarget?.id == playlist.id,
                                    onDismissRequest = { playlistMenuTarget = null },
                                ) {
                                    if (playlist.sourcePlaylistId == null) {
                                        DropdownMenuItem(text = { Text("Renombrar") }, onClick = {
                                            renamedPlaylist = playlist.name
                                            playlistMenuTarget = null
                                            closeDrawer()
                                        })
                                    }
                                    DropdownMenuItem(text = { Text("Quitar de MusicBox") }, onClick = {
                                        playlistToDelete = playlist
                                        playlistMenuTarget = null
                                        closeDrawer()
                                    })
                                }
                            }
                        }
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
                    Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) { MusicBoxIcon(MusicBoxIcon.Menu) }
                }
                Text(
                    text = screenTitle(destination, selectedPlaylist),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).padding(start = 16.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (playback.track != null && destination != Destination.DOWNLOADS) {
                    Surface(shape = RoundedCornerShape(12.dp), color = if (playback.sleepTimerMode == SleepTimerMode.OFF) AppSurface else AppAccent.copy(alpha = 0.3f), modifier = Modifier.clickable {
                        showSleepTimerDialog = true
                    }) {
                        Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            MusicBoxIcon(MusicBoxIcon.Timer, tint = if (playback.sleepTimerMode == SleepTimerMode.OFF) Color.White else AppAccent)
                        }
                    }
                    Spacer(Modifier.size(8.dp))
                }
                if (destination == Destination.PLAYLIST && selectedPlaylist?.sourceUrl != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (downloading) AppSurface.copy(alpha = 0.5f) else AppSurface,
                        modifier = Modifier.clickable(enabled = !downloading) {
                            startDownload(selectedPlaylist?.sourceUrl.orEmpty())
                        },
                    ) {
                        Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            MusicBoxIcon(MusicBoxIcon.Refresh, tint = if (downloading) Color.Gray else Color.White)
                        }
                    }
                    Spacer(Modifier.size(8.dp))
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = destination,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        when {
                            targetState == Destination.PLAYER ->
                                (fadeIn(tween(110)) + slideInVertically(spring(stiffness = 420f, dampingRatio = 0.9f)) { it }) togetherWith
                                    (fadeOut(tween(90)) + slideOutVertically(spring(stiffness = 420f, dampingRatio = 0.9f)) { -it / 5 })
                            initialState == Destination.PLAYER ->
                                (fadeIn(tween(110)) + slideInVertically(spring(stiffness = 420f, dampingRatio = 0.9f)) { -it / 5 }) togetherWith
                                    (fadeOut(tween(90)) + slideOutVertically(spring(stiffness = 420f, dampingRatio = 0.9f)) { it })
                            else -> fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        }
                    },
                    label = "screen-transition",
                ) { screen ->
                when (screen) {
                    Destination.LIBRARY -> TrackList(
                        title = "${tracks.size} canciones",
                        mode = TrackListMode.LIBRARY,
                        tracks = tracks,
                        currentTrackId = playback.track?.id,
                        localPlaylists = localPlaylists,
                        bottomPlayer = { ListPlayerFooter(playback, miniPlayerCollapsed, ::openFullPlayer, { miniPlayerCollapsed = true }, { miniPlayerCollapsed = false }, player::togglePlayback, player::skipToPrevious, player::skipToNext, { showQueueSheet = true }) },
                        onImportAudio = { importAudio.launch(arrayOf("audio/*")) },
                        onDownloadFromYoutube = { youtubeUrl = ""; downloadMessage = ""; showDownloadDialog = true },
                        onPlay = { player.playNow(it, PlaybackSource.LIBRARY) },
                        onPlayNext = { player.playNext(it, PlaybackSource.LIBRARY) },
                        onEnqueue = { player.enqueue(it, PlaybackSource.LIBRARY) },
                        onFavorite = { track -> scope.launch { repository.setFavorite(track.id, favorites.none { it.id == track.id }) } },
                        onSetFavorite = { track -> scope.launch { repository.setFavorite(track.id, true) } },
                        onEdit = { editingTrack = it },
                        onDelete = deleteSelectedTracks,
                        onAddToPlaylist = addSelectedTracksToPlaylist,
                    )
                    Destination.FAVORITES -> TrackList(
                        title = "${favorites.size} favoritas",
                        mode = TrackListMode.FAVORITES,
                        tracks = favorites,
                        currentTrackId = playback.track?.id,
                        localPlaylists = localPlaylists,
                        bottomPlayer = { ListPlayerFooter(playback, miniPlayerCollapsed, ::openFullPlayer, { miniPlayerCollapsed = true }, { miniPlayerCollapsed = false }, player::togglePlayback, player::skipToPrevious, player::skipToNext, { showQueueSheet = true }) },
                        onDownloadFromYoutube = { youtubeUrl = ""; downloadMessage = ""; showDownloadDialog = true },
                        onPlay = { player.playNow(it, PlaybackSource.FAVORITES) },
                        onPlayNext = { player.playNext(it, PlaybackSource.FAVORITES) },
                        onEnqueue = { player.enqueue(it, PlaybackSource.FAVORITES) },
                        onFavorite = { track -> scope.launch { repository.setFavorite(track.id, false) } },
                        onSetFavorite = { track -> scope.launch { repository.setFavorite(track.id, true) } },
                        onEdit = { editingTrack = it },
                        onDelete = deleteSelectedTracks,
                        onAddToPlaylist = addSelectedTracksToPlaylist,
                        emptyText = "Guarda canciones con el icono de marcador para verlas aquí",
                    )
                    Destination.PLAYLIST -> {
                        val playlist = selectedPlaylist
                        if (playlist == null) EmptyState("Elige una playlist") else {
                            val playlistTracks by remember(playlist.id) { repository.tracksInPlaylist(playlist.id) }
                                .collectAsState(initial = emptyList())
                            key(playlist.id, playlist.lastSyncedAt) {
                            TrackList(
                                title = "${playlistTracks.size} canciones",
                                mode = if (playlist.sourcePlaylistId == null) TrackListMode.LOCAL_PLAYLIST else TrackListMode.YOUTUBE_PLAYLIST,
                                tracks = playlistTracks,
                                currentTrackId = playback.track?.id,
                                localPlaylists = localPlaylists,
                                bottomPlayer = { ListPlayerFooter(playback, miniPlayerCollapsed, ::openFullPlayer, { miniPlayerCollapsed = true }, { miniPlayerCollapsed = false }, player::togglePlayback, player::skipToPrevious, player::skipToNext, { showQueueSheet = true }) },
                                onAddTracks = { showAddTracksDialog = true },
                                onDownloadFromYoutube = { youtubeUrl = ""; downloadMessage = ""; showDownloadDialog = true },
                                onRefreshPlaylist = { youtubeUrl = playlist.sourceUrl.orEmpty(); downloadMessage = ""; showDownloadDialog = true },
                                onRenamePlaylist = { renamedPlaylist = playlist.name; playlistToRename = playlist },
                                onDeletePlaylist = { playlistToDelete = playlist },
                                onPlay = { player.playNow(it, PlaybackSource.PLAYLIST, playlist.id) },
                                onPlayNext = { player.playNext(it, PlaybackSource.PLAYLIST, playlist.id) },
                                onEnqueue = { player.enqueue(it, PlaybackSource.PLAYLIST, playlist.id) },
                                onFavorite = { track -> scope.launch { repository.setFavorite(track.id, !track.isFavorite) } },
                                onSetFavorite = { track -> scope.launch { repository.setFavorite(track.id, true) } },
                                onEdit = { editingTrack = it },
                                onDelete = deleteSelectedTracks,
                                onAddToPlaylist = addSelectedTracksToPlaylist,
                                allowReorder = playlist.sourcePlaylistId == null,
                                allowRemoveFromPlaylist = playlist.sourcePlaylistId == null,
                                onRemoveFromPlaylist = { selected -> scope.launch {
                                    repository.removeTracksFromPlaylist(playlist.id, selected.map { it.id })
                                } },
                                onMoveTrack = { track, offset -> scope.launch { repository.movePlaylistTrack(playlist.id, track.id, offset) } },
                            )
                            if (showAddTracksDialog && playlist.sourcePlaylistId == null) {
                                AddTracksDialog(
                                    playlist = playlist,
                                    libraryTracks = tracks,
                                    existingTrackIds = playlistTracks.map { it.id }.toSet(),
                                    onDismiss = { showAddTracksDialog = false },
                                    onAdd = { selected -> scope.launch { repository.addTracksToPlaylist(playlist.id, selected) }; showAddTracksDialog = false },
                                )
                            }
                            }
                        }
                    }
                    Destination.PLAYER -> FullPlayer(
                        playback.track,
                        playback.isPlaying,
                        playback.positionMs,
                        playback.repeatMode,
                        playback.shuffleEnabled,
                        player::togglePlayback,
                        player::skipToPrevious,
                        player::skipToNext,
                        player::seekTo,
                        player::toggleShuffle,
                        player::cycleRepeatMode,
                        ::collapseFullPlayer,
                        isFavorite = favorites.any { it.id == playback.track?.id },
                        onFavorite = { track -> scope.launch { repository.setFavorite(track.id, favorites.none { it.id == track.id }) } },
                        queue = playback.queue,
                        currentQueueIndex = playback.queueCursor,
                        onPlayQueueItem = { id -> player.playQueueItem(id); playerQueueVisible = false },
                        onRemoveQueueItem = player::removeFromQueue,
                        onMoveQueueItem = player::moveInQueue,
                        onClearQueue = player::clearQueue,
                        queueVisible = playerQueueVisible,
                        onShowQueue = { playerQueueVisible = true },
                        onHideQueue = { playerQueueVisible = false },
                    )
                    Destination.QUEUE -> QueueView(
                        playback.queue,
                        currentTrackId = playback.track?.id,
                        currentQueueIndex = playback.queueCursor,
                        onPlay = player::playQueueItem,
                        onRemove = player::removeFromQueue,
                        onMove = player::moveInQueue,
                        onClear = player::clearQueue,
                    )
                    Destination.DOWNLOADS -> DownloadsView(
                        downloadQueue,
                        downloading,
                        downloadMessage,
                        onDownload = { youtubeUrl = ""; downloadMessage = ""; showDownloadDialog = true },
                    )
                }
                }
            }

            if (playback.track != null && destination !in setOf(Destination.PLAYER, Destination.LIBRARY, Destination.FAVORITES, Destination.PLAYLIST)) {
                AnimatedContent(
                    targetState = miniPlayerCollapsed,
                    transitionSpec = {
                        if (targetState) {
                            (fadeIn(tween(110)) + slideInVertically(spring(stiffness = 440f, dampingRatio = 0.9f)) { it / 2 }) togetherWith
                                (fadeOut(tween(90)) + slideOutVertically(spring(stiffness = 440f, dampingRatio = 0.9f)) { -it / 3 })
                        } else {
                            (fadeIn(tween(110)) + slideInVertically(spring(stiffness = 440f, dampingRatio = 0.9f)) { -it / 3 }) togetherWith
                                (fadeOut(tween(90)) + slideOutVertically(spring(stiffness = 440f, dampingRatio = 0.9f)) { it / 2 })
                        }
                    },
                    label = "bottom-player-fold",
                ) { collapsed ->
                    if (collapsed) {
                        CollapsedPlayerStrip(
                            track = playback.track!!,
                            positionMs = playback.positionMs,
                            onRestore = { miniPlayerCollapsed = false },
                            onPrevious = player::skipToPrevious,
                            onNext = player::skipToNext,
                        )
                    } else {
                        MiniPlayer(
                            track = playback.track!!,
                            isPlaying = playback.isPlaying,
                            positionMs = playback.positionMs,
                            onOpen = ::openFullPlayer,
                            onCollapse = { miniPlayerCollapsed = true },
                            onToggle = player::togglePlayback,
                            onPrevious = player::skipToPrevious,
                            onNext = player::skipToNext,
                            onShowQueue = { showQueueSheet = true },
                        )
                    }
                }
            }

            if (destination != Destination.PLAYER) {
                AppBottomNavigation(
                    destination = destination,
                    playlistsOpen = drawerState.isOpen,
                    queueCount = playback.queue.count { !it.isCompleted },
                    downloadsActive = downloading,
                    onHome = { scope.launch { drawerState.open() } },
                    onLibrary = { destination = Destination.LIBRARY },
                    onQueue = { destination = Destination.QUEUE },
                    onDownloads = { destination = Destination.DOWNLOADS },
                )
            }
        }
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            activeMode = playback.sleepTimerMode,
            onDismiss = { showSleepTimerDialog = false },
            onSetTimer = { mode, deadline -> player.setSleepTimer(mode, deadline); showSleepTimerDialog = false },
            onCancelTimer = { player.cancelSleepTimer(); showSleepTimerDialog = false },
        )
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
            containerColor = AppSurface,
        ) {
            QueueView(
                queue = playback.queue,
                currentTrackId = playback.track?.id,
                currentQueueIndex = playback.queueCursor,
                onPlay = { trackId -> player.playQueueItem(trackId); showQueueSheet = false },
                onRemove = player::removeFromQueue,
                onMove = player::moveInQueue,
                onClear = player::clearQueue,
                maxHeight = 560.dp,
            )
        }
    }

    if (showDownloadDialog) {
        AlertDialog(
            modifier = Modifier.fillMaxWidth(),
            onDismissRequest = { showDownloadDialog = false },
            title = { Text("Descargar de YouTube") },
            text = {
                Column {
                    OutlinedTextField(
                        value = youtubeUrl,
                        onValueChange = { youtubeUrl = it },
                        modifier = Modifier.fillMaxWidth(),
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
                Button(enabled = !downloading && youtubeUrl.isNotBlank(), onClick = { startDownload(youtubeUrl) }) {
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

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("Crear playlist local") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(enabled = newPlaylistName.isNotBlank(), onClick = {
                    val playlist = MusicPlaylist(id = "local:${UUID.randomUUID()}", name = newPlaylistName.trim())
                    scope.launch {
                        repository.savePlaylist(playlist)
                        selectedPlaylist = playlist
                        destination = Destination.PLAYLIST
                    }
                    showCreatePlaylistDialog = false
                }) { Text("Crear") }
            },
            dismissButton = { Button(onClick = { showCreatePlaylistDialog = false }) { Text("Cancelar") } },
        )
    }

    playlistToRename?.let { playlist ->
        AlertDialog(
            onDismissRequest = { playlistToRename = null },
            title = { Text("Renombrar playlist") },
            text = {
                OutlinedTextField(
                    value = renamedPlaylist,
                    onValueChange = { renamedPlaylist = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(enabled = renamedPlaylist.isNotBlank(), onClick = {
                    scope.launch { repository.savePlaylist(playlist.copy(name = renamedPlaylist.trim())) }
                    playlistToRename = null
                }) { Text("Guardar") }
            },
            dismissButton = { Button(onClick = { playlistToRename = null }) { Text("Cancelar") } },
        )
    }

    playlistToDelete?.let { playlist ->
        AlertDialog(
            onDismissRequest = { playlistToDelete = null },
            title = { Text("Quitar playlist de MusicBox") },
            text = {
                val youtubeNote = if (playlist.sourcePlaylistId != null) "La playlist original de YouTube no se modificará. " else ""
                Text("${youtubeNote}Se quitará «${playlist.name}» de MusicBox. También se borrarán los archivos de las canciones que no estén en otra playlist, Favoritos, la cola o en reproducción.")
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch { repository.deletePlaylistAndPruneOrphans(playlist.id) }
                    if (selectedPlaylist?.id == playlist.id) {
                        selectedPlaylist = null
                        destination = Destination.LIBRARY
                    }
                    playlistToDelete = null
                }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A3030))) { Text("Eliminar") }
            },
            dismissButton = { Button(onClick = { playlistToDelete = null }) { Text("Cancelar") } },
        )
    }

    editingTrack?.let { track ->
        TrackMetadataDialog(
            track = track,
            onDismiss = { editingTrack = null },
            onSave = { updated ->
                scope.launch { repository.saveTrack(updated) }
                editingTrack = null
            },
        )
    }
}

@Composable
private fun DownloadsView(
    items: List<DownloadQueueItem>,
    isDownloading: Boolean,
    message: String,
    onDownload: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Text(
            if (isDownloading) "Descargas · ${items.size} pendientes" else "Descargas",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
        )
        Button(onClick = onDownload, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            MusicBoxIcon(MusicBoxIcon.Downloads, tint = Color.White, size = 20.dp)
            Spacer(Modifier.size(8.dp))
            Text("Descargar de YouTube")
        }
        if (items.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(if (isDownloading) "Preparando la lista…" else "No hay canciones pendientes", style = MaterialTheme.typography.titleLarge)
                if (message.isNotBlank()) Text(message, color = Color.LightGray, modifier = Modifier.padding(top = 12.dp))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    Surface(color = AppSurface, shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (item.artist.isNotBlank()) Text(item.artist, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(item.error ?: item.status, color = if (item.error != null) MaterialTheme.colorScheme.error else Color.LightGray,
                                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                item.progress?.let { Text("${(it * 100).toInt()}%", style = MaterialTheme.typography.bodySmall) }
                            }
                            val progress = item.progress
                            if (progress == null) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), color = AppAccent)
                            } else {
                                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), color = AppAccent)
                            }
                        }
                    }
                }
            }
            if (message.isNotBlank()) Text(message, color = Color.LightGray, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            if (isDownloading) Text("Las canciones completadas desaparecen de esta lista automáticamente.",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun TrackMetadataDialog(
    track: MusicTrack,
    onDismiss: () -> Unit,
    onSave: (MusicTrack) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var year by remember(track.id) { mutableStateOf(track.year?.toString().orEmpty()) }
    var artworkUri by remember(track.id) { mutableStateOf(track.artworkUri.orEmpty()) }
    val artworkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val directory = File(context.filesDir, "artwork").apply { mkdirs() }
                    val target = File(directory, "${track.id}.artwork")
                    context.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use(input::copyTo) }
                        ?: error("No se pudo leer la imagen")
                    Uri.fromFile(target).toString()
                }
            }.onSuccess { artworkUri = it }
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

@Composable
private fun DrawerEntry(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) AppAccent.copy(alpha = 0.22f) else Color.Transparent,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            leadingIcon?.invoke()
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = if (leadingIcon == null) 0.dp else 12.dp), color = if (selected) AppAccent else Color.White)
        }
    }
}

private enum class TrackSort { ORIGINAL, TITLE, ARTIST, ALBUM, YEAR, DURATION, RECENT }
private enum class TrackGroup { NONE, ARTIST, ALBUM, YEAR }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackList(
    title: String,
    mode: TrackListMode,
    tracks: List<MusicTrack>,
    currentTrackId: String? = null,
    localPlaylists: List<MusicPlaylist>,
    bottomPlayer: @Composable () -> Unit,
    onImportAudio: () -> Unit = {},
    onAddTracks: () -> Unit = {},
    onDownloadFromYoutube: () -> Unit = {},
    onRefreshPlaylist: () -> Unit = {},
    onRenamePlaylist: () -> Unit = {},
    onDeletePlaylist: () -> Unit = {},
    onPlay: (MusicTrack) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onEnqueue: (MusicTrack) -> Unit,
    onFavorite: (MusicTrack) -> Unit,
    onSetFavorite: (MusicTrack) -> Unit,
    onEdit: (MusicTrack) -> Unit,
    onDelete: (List<MusicTrack>) -> Unit,
    onAddToPlaylist: (List<MusicTrack>, String) -> Unit,
    allowReorder: Boolean = false,
    allowRemoveFromPlaylist: Boolean = false,
    onMoveTrack: (MusicTrack, Int) -> Unit = { _, _ -> },
    onRemoveFromPlaylist: (List<MusicTrack>) -> Unit = {},
    emptyText: String = "Tus canciones descargadas aparecerán aquí",
) {
    var searchVisible by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(if (allowReorder) TrackSort.ORIGINAL else TrackSort.RECENT) }
    var group by remember { mutableStateOf(TrackGroup.NONE) }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var sortMenu by remember { mutableStateOf(false) }
    var groupMenu by remember { mutableStateOf(false) }
    var playlistMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var actionMessage by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val visibleTracks = remember(tracks, query, sort) {
        tracks.filter { track ->
            val term = query.trim().lowercase()
            term.isEmpty() || listOf(track.title, track.artist, track.album, track.year?.toString().orEmpty())
                .any { it.lowercase().contains(term) }
        }.let { filtered ->
            when (sort) {
                TrackSort.ORIGINAL -> filtered
                TrackSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
                TrackSort.ARTIST -> filtered.sortedWith(compareBy<MusicTrack> { it.artist.lowercase() }.thenBy { it.title.lowercase() })
                TrackSort.ALBUM -> filtered.sortedWith(compareBy<MusicTrack> { it.album.lowercase() }.thenBy { it.title.lowercase() })
                TrackSort.YEAR -> filtered.sortedWith(compareBy<MusicTrack> { it.year ?: Int.MAX_VALUE }.thenBy { it.title.lowercase() })
                TrackSort.DURATION -> filtered.sortedBy { it.durationMs }
                TrackSort.RECENT -> filtered.sortedByDescending { it.addedAt }
            }
        }
    }
    val groupedTracks = remember(visibleTracks, group) {
        when (group) {
            TrackGroup.NONE -> listOf("" to visibleTracks)
            TrackGroup.ARTIST -> visibleTracks.groupBy { it.artist.ifBlank { "Artista desconocido" } }.toList()
            TrackGroup.ALBUM -> visibleTracks.groupBy { it.album.ifBlank { "Álbum desconocido" } }.toList()
            TrackGroup.YEAR -> visibleTracks.groupBy { it.year?.toString() ?: "Año desconocido" }.toList()
        }
    }
    val selectedIdsSnapshot = selectedIds.toSet()
    val selectedVisibleTracks = remember(visibleTracks, selectedIdsSnapshot) { visibleTracks.filter { it.id in selectedIdsSnapshot } }
    val selectedTracks = remember(tracks, selectedIdsSnapshot) { tracks.filter { it.id in selectedIdsSnapshot } }

    Column(Modifier.fillMaxSize()) {
      if (tracks.isEmpty()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(emptyText, style = MaterialTheme.typography.bodyLarge, color = Color.LightGray)
        }
      } else {
      LazyColumn(state = listState, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
        item(key = "list-controls", contentType = "controls") {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 6.dp, bottom = 6.dp)) {
                    Text("$title · ${visibleTracks.size}", modifier = Modifier.weight(1f), color = Color.LightGray)
                }
                if (searchVisible) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        label = { Text("Buscar título, artista, álbum o año") },
                        singleLine = true,
                    )
                }
                if (actionMessage.isNotBlank()) Text(actionMessage, color = Color.LightGray, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
            }
      }
        if (visibleTracks.isEmpty()) {
            item(key = "no-search-results", contentType = "empty") { Text("No hay coincidencias", color = Color.Gray, modifier = Modifier.padding(16.dp)) }
        }
        groupedTracks.forEach { (groupTitle, groupTracks) ->
            if (groupTitle.isNotBlank()) {
                item(key = "group-$groupTitle", contentType = "group") {
                    Text(groupTitle, style = MaterialTheme.typography.titleSmall, color = AppAccent, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp))
                }
            }
            items(groupTracks, key = { it.id }, contentType = { "track" }) { track ->
                var menuExpanded by remember(track.id) { mutableStateOf(false) }
                val isCurrentTrack = track.id == currentTrackId
                val enqueueThresholdPx = with(LocalDensity.current) { 132.dp.toPx() }
                val maxSwipePx = with(LocalDensity.current) { 240.dp.toPx() }
                var dragOffsetPx by remember(track.id) { mutableFloatStateOf(0f) }
                var isDragging by remember(track.id) { mutableStateOf(false) }
                val visualOffsetPx by animateFloatAsState(
                    targetValue = if (isDragging) dragOffsetPx else 0f,
                    animationSpec = if (isDragging) snap() else spring(stiffness = 520f, dampingRatio = 0.86f),
                    label = "enqueue-swipe-${track.id}",
                )
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    if (visualOffsetPx < -with(LocalDensity.current) { 8.dp.toPx() }) {
                        Row(
                            Modifier.matchParentSize().clip(RoundedCornerShape(18.dp)).background(AppAccent.copy(alpha = 0.32f)).padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Añadir a la cola", color = AppAccent, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.size(14.dp))
                            MusicBoxIcon(MusicBoxIcon.Queue, tint = AppAccent, size = 32.dp)
                        }
                    }
                Row(
                    modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = visualOffsetPx }.clip(RoundedCornerShape(18.dp))
                        .background(when {
                            track.id in selectedIds -> AppAccent.copy(alpha = 0.32f)
                            isCurrentTrack -> AppAccent.copy(alpha = 0.24f)
                            else -> AppSurface
                        })
                        .then(if (isCurrentTrack) Modifier.border(1.dp, AppAccent, RoundedCornerShape(18.dp)) else Modifier)
                        .pointerInput(track.id, enqueueThresholdPx, maxSwipePx) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    dragOffsetPx = 0f
                                    isDragging = true
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(-maxSwipePx, 0f)
                                },
                                onDragEnd = {
                                    val shouldEnqueue = dragOffsetPx <= -enqueueThresholdPx
                                    isDragging = false
                                    if (shouldEnqueue) {
                                        onEnqueue(track)
                                        scope.launch { snackbarHostState.showSnackbar("Añadida a la cola") }
                                    }
                                },
                                onDragCancel = { isDragging = false },
                            )
                        }
                        .combinedClickable(
                            onClick = { if (selectionMode) { if (track.id in selectedIds) selectedIds.remove(track.id) else selectedIds.add(track.id) } else onPlay(track) },
                            onLongClick = { selectionMode = true; if (track.id !in selectedIds) selectedIds.add(track.id) },
                        ).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selectionMode) {
                        MusicBoxIcon(MusicBoxIcon.Selection, tint = if (track.id in selectedIds) AppAccent else Color.LightGray, active = track.id in selectedIds, modifier = Modifier.padding(end = 8.dp))
                    }
                    key(track.id) { Artwork(track, 56) }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.album, style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(formatDuration(track.durationMs), style = MaterialTheme.typography.bodyMedium, color = Color.LightGray)
                    if (allowReorder && sort == TrackSort.ORIGINAL && group == TrackGroup.NONE) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.clickable {
                                onMoveTrack(track, -1)
                                sort = TrackSort.ORIGINAL
                                group = TrackGroup.NONE
                            }.padding(4.dp)) { MusicBoxIcon(MusicBoxIcon.MoveUp, tint = AppAccent, size = 20.dp) }
                            Box(Modifier.clickable {
                                onMoveTrack(track, 1)
                                sort = TrackSort.ORIGINAL
                                group = TrackGroup.NONE
                            }.padding(4.dp)) { MusicBoxIcon(MusicBoxIcon.MoveDown, tint = AppAccent, size = 20.dp) }
                        }
                    }
                    Box {
                        Box(Modifier.clickable { menuExpanded = true }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.More, tint = Color.LightGray) }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(text = { Text("Reproducir ahora") }, onClick = { menuExpanded = false; onPlay(track) })
                            DropdownMenuItem(text = { Text("Reproducir a continuación") }, onClick = { menuExpanded = false; onPlayNext(track) })
                            DropdownMenuItem(text = { Text("Añadir al final de la cola") }, onClick = { menuExpanded = false; onEnqueue(track) })
                            DropdownMenuItem(text = { Text(if (track.isFavorite) "Quitar de favoritos" else "Añadir a favoritos") }, onClick = { menuExpanded = false; onFavorite(track) })
                            DropdownMenuItem(text = { Text("Editar metadatos") }, onClick = { menuExpanded = false; onEdit(track) })
                            if (allowRemoveFromPlaylist) DropdownMenuItem(text = { Text("Quitar de esta playlist") }, onClick = {
                                menuExpanded = false
                                onRemoveFromPlaylist(listOf(track))
                            })
                            if (!selectionMode) DropdownMenuItem(text = { Text("Seleccionar") }, onClick = { menuExpanded = false; selectionMode = true; selectedIds.add(track.id) })
                        }
                    }
                }
                }
            }
        }
    }
      }
      bottomPlayer()
      if (selectionMode) {
          Row(
              Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
          ) {
              Text("${selectedIds.size}", color = Color.LightGray, modifier = Modifier.padding(horizontal = 8.dp))
              Box(Modifier.clickable {
                  if (selectedVisibleTracks.size == visibleTracks.size) selectedIds.clear()
                  else { selectedIds.clear(); selectedIds.addAll(visibleTracks.map { it.id }) }
              }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.SelectAll, tint = AppAccent, active = selectedVisibleTracks.size == visibleTracks.size) }
              Text("Cola", color = AppAccent, modifier = Modifier.clickable {
                  selectedTracks.forEach(onEnqueue)
                  actionMessage = "Añadidas a la cola"
              }.padding(horizontal = 8.dp))
              Box(Modifier.clickable {
                  selectedTracks.forEach(onSetFavorite)
                  actionMessage = "Marcadas como favoritas"
              }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Bookmark, tint = AppAccent, active = true) }
              Box {
              Box(Modifier.clickable { playlistMenu = true }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Add, tint = AppAccent) }
                  DropdownMenu(expanded = playlistMenu, onDismissRequest = { playlistMenu = false }) {
                      if (localPlaylists.isEmpty()) {
                          DropdownMenuItem(text = { Text("Crea una playlist local desde el menú lateral") }, enabled = false, onClick = {})
                      }
                      localPlaylists.forEach { playlist ->
                          DropdownMenuItem(text = { Text(playlist.name) }, onClick = {
                              onAddToPlaylist(selectedTracks, playlist.id)
                              actionMessage = "Añadidas a ${playlist.name}"
                              playlistMenu = false
                          })
                      }
                  }
              }
              if (allowRemoveFromPlaylist) Text("Quitar", color = Color(0xFFFFB36B), modifier = Modifier.clickable {
                  onRemoveFromPlaylist(selectedTracks)
                  actionMessage = "Quitadas de esta playlist"
                  selectedIds.clear()
                  selectionMode = false
              }.padding(horizontal = 8.dp))
              Text("Eliminar", color = Color(0xFFFF7777), modifier = Modifier.clickable { confirmDelete = true }.padding(horizontal = 8.dp))
              Box(Modifier.clickable { selectionMode = false; selectedIds.clear() }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Close, tint = Color.LightGray) }
          }
      } else {
          Row(
              Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.CenterVertically,
          ) {
              if (mode == TrackListMode.LIBRARY || mode == TrackListMode.LOCAL_PLAYLIST) {
                  Box(Modifier.clickable {
                      if (mode == TrackListMode.LIBRARY) onImportAudio() else onAddTracks()
                  }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Add, tint = AppAccent, size = 27.dp) }
              }
                  Box(Modifier.clickable {
                  selectionMode = true
                  selectedIds.clear()
                  }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Selection, tint = AppAccent) }
              Box {
                  Box(Modifier.clickable { sortMenu = true }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Sort, tint = AppAccent, size = 26.dp) }
                  DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                      TrackSort.values().forEach { option ->
                          DropdownMenuItem(text = { Text(sortLabel(option)) }, onClick = {
                              sort = option
                              if (option != TrackSort.ORIGINAL) group = TrackGroup.NONE
                              sortMenu = false
                          })
                      }
                  }
              }
              Box {
                  Box(Modifier.clickable { groupMenu = true }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Group, tint = AppAccent, size = 26.dp) }
                  DropdownMenu(expanded = groupMenu, onDismissRequest = { groupMenu = false }) {
                      TrackGroup.values().forEach { option ->
                          DropdownMenuItem(text = { Text(groupLabel(option)) }, onClick = {
                              group = option
                              if (option != TrackGroup.NONE) sort = TrackSort.ORIGINAL
                              groupMenu = false
                          })
                      }
                  }
              }
              Box(Modifier.clickable {
                  searchVisible = !searchVisible
                  if (!searchVisible) query = ""
              }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Search, tint = AppAccent, size = 26.dp) }
              Box {
                  Box(Modifier.clickable { moreMenu = true }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.More, tint = AppAccent) }
                  DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                      DropdownMenuItem(text = { Text("Descargar de YouTube") }, onClick = { moreMenu = false; onDownloadFromYoutube() })
                      when (mode) {
                          TrackListMode.LIBRARY, TrackListMode.FAVORITES -> Unit
                          TrackListMode.LOCAL_PLAYLIST -> {
                              DropdownMenuItem(text = { Text("Renombrar playlist") }, onClick = { moreMenu = false; onRenamePlaylist() })
                              DropdownMenuItem(text = { Text("Eliminar playlist") }, onClick = { moreMenu = false; onDeletePlaylist() })
                          }
                          TrackListMode.YOUTUBE_PLAYLIST -> {
                              DropdownMenuItem(text = { Text("Actualizar contenido") }, onClick = { moreMenu = false; onRefreshPlaylist() })
                              DropdownMenuItem(text = { Text("Quitar playlist de MusicBox") }, onClick = { moreMenu = false; onDeletePlaylist() })
                          }
                      }
                  }
              }
          }
      }
      SnackbarHost(hostState = snackbarHostState, modifier = Modifier.fillMaxWidth())
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminar canciones") },
            text = { Text("Se eliminarán ${selectedTracks.size} canciones de la biblioteca y de las playlists locales. Las playlists de YouTube las recuperarán al sincronizarse.") },
            confirmButton = {
                Button(onClick = {
                    onDelete(selectedTracks)
                    selectedIds.clear()
                    selectionMode = false
                    confirmDelete = false
                }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A3030))) { Text("Eliminar") }
            },
            dismissButton = { Button(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun ListPlayerFooter(
    playback: com.musicbox.app.player.PlaybackState,
    isCollapsed: Boolean,
    onOpen: () -> Unit,
    onCollapse: () -> Unit,
    onRestore: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShowQueue: () -> Unit,
) {
    val track = playback.track ?: return
    AnimatedContent(
        targetState = isCollapsed,
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(110)) + slideInVertically(spring(stiffness = 440f, dampingRatio = 0.9f)) { it / 2 }) togetherWith
                    (fadeOut(tween(90)) + slideOutVertically(spring(stiffness = 440f, dampingRatio = 0.9f)) { -it / 3 })
            } else {
                (fadeIn(tween(110)) + slideInVertically(spring(stiffness = 440f, dampingRatio = 0.9f)) { -it / 3 }) togetherWith
                    (fadeOut(tween(90)) + slideOutVertically(spring(stiffness = 440f, dampingRatio = 0.9f)) { it / 2 })
            }
        },
        label = "mini-player-fold",
    ) { collapsed ->
        if (collapsed) {
            CollapsedPlayerStrip(track, playback.positionMs, onRestore, onPrevious, onNext)
        } else {
            MiniPlayer(track, playback.isPlaying, playback.positionMs, onOpen, onCollapse, onToggle, onPrevious, onNext, onShowQueue)
        }
    }
}

@Composable
private fun PlaylistTypeIcon(isYouTube: Boolean) {
    Surface(
        modifier = Modifier.padding(start = 16.dp, end = 8.dp).size(38.dp),
        shape = RoundedCornerShape(12.dp),
        color = AppAccent.copy(alpha = if (isYouTube) 0.18f else 0.12f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            MusicBoxIcon(if (isYouTube) MusicBoxIcon.YouTubePlaylist else MusicBoxIcon.Playlist, tint = AppAccent, size = 22.dp)
        }
    }
}

@Composable
private fun AppBottomNavigation(
    destination: Destination,
    playlistsOpen: Boolean,
    queueCount: Int,
    downloadsActive: Boolean,
    onHome: () -> Unit,
    onLibrary: () -> Unit,
    onQueue: () -> Unit,
    onDownloads: () -> Unit,
) {
    val items = listOf(
        BottomNavItem(MusicBoxIcon.Playlist, "Playlists", playlistsOpen, onHome),
        BottomNavItem(MusicBoxIcon.Library, "Mi música", destination in setOf(Destination.LIBRARY, Destination.FAVORITES), onLibrary),
        BottomNavItem(MusicBoxIcon.Queue, if (queueCount > 0) "Cola · $queueCount" else "Cola", destination == Destination.QUEUE, onQueue),
        BottomNavItem(MusicBoxIcon.Downloads, if (downloadsActive) "Descargando" else "Descargas", destination == Destination.DOWNLOADS, onDownloads),
    )
    Surface(color = AppSurface) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (icon, label, selected, onClick) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .background(if (selected) AppAccent.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable(onClick = onClick)
                        .heightIn(min = 58.dp)
                        .padding(vertical = 5.dp)
                        .semantics { contentDescription = label; role = Role.Tab },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    MusicBoxIcon(icon, tint = if (selected) AppAccent else Color.LightGray, size = 22.dp)
                    Text(label, color = if (selected) AppAccent else Color.LightGray, style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun AddTracksDialog(
    playlist: MusicPlaylist,
    libraryTracks: List<MusicTrack>,
    existingTrackIds: Set<String>,
    onDismiss: () -> Unit,
    onAdd: (List<MusicTrack>) -> Unit,
) {
    var query by remember(playlist.id) { mutableStateOf("") }
    val selectedIds = remember(playlist.id) { mutableStateListOf<String>() }
    val candidates = libraryTracks.filter { track ->
        val term = query.trim().lowercase()
        track.id !in existingTrackIds && (term.isEmpty() || listOf(track.title, track.artist, track.album, track.year?.toString().orEmpty())
            .any { it.lowercase().contains(term) })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir canciones a ${playlist.name}") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Buscar en Mi música") },
                    singleLine = true,
                )
                Text("${selectedIds.size} seleccionadas", color = Color.LightGray, modifier = Modifier.padding(vertical = 8.dp))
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

private fun sortLabel(sort: TrackSort): String = when (sort) {
    TrackSort.ORIGINAL -> "Orden actual"
    TrackSort.TITLE -> "Título"
    TrackSort.ARTIST -> "Artista"
    TrackSort.ALBUM -> "Álbum"
    TrackSort.YEAR -> "Año"
    TrackSort.DURATION -> "Duración"
    TrackSort.RECENT -> "Añadidas recientemente"
}

private fun groupLabel(group: TrackGroup): String = when (group) {
    TrackGroup.NONE -> "Sin agrupar"
    TrackGroup.ARTIST -> "Agrupar por artista"
    TrackGroup.ALBUM -> "Agrupar por álbum"
    TrackGroup.YEAR -> "Agrupar por año"
}

@Composable
private fun MiniPlayer(
    track: MusicTrack,
    isPlaying: Boolean,
    positionMs: Long,
    onOpen: () -> Unit,
    onCollapse: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShowQueue: () -> Unit = onOpen,
) {
    val dragThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    val currentOnShowQueue by rememberUpdatedState(onShowQueue)
    val currentOnCollapse by rememberUpdatedState(onCollapse)
    val progress = if (track.durationMs > 0L) (positionMs.toFloat() / track.durationMs).coerceIn(0f, 1f) else 0f
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp))
            .background(AppSurface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .pointerInput(dragThreshold) {
                    var dragDistance = 0f
                    detectVerticalDragGestures(
                        onVerticalDrag = { _, amount -> dragDistance += amount },
                        onDragEnd = {
                            when {
                                dragDistance <= -dragThreshold -> currentOnShowQueue()
                                dragDistance >= dragThreshold -> currentOnCollapse()
                            }
                            dragDistance = 0f
                        },
                        onDragCancel = { dragDistance = 0f },
                    )
                }
                .clickable(onClick = onOpen)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            key(track.id) { Artwork(track, 48) }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = MaterialTheme.typography.bodySmall, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TransportButton(MusicBoxIcon.Previous, "Canción anterior", onPrevious)
            Box(Modifier.size(52.dp).clip(CircleShape).background(AppAccent).clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                MusicBoxIcon(if (isPlaying) MusicBoxIcon.Pause else MusicBoxIcon.Play, tint = Color.White, size = 25.dp)
            }
            TransportButton(MusicBoxIcon.Next, "Siguiente canción", onNext)
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFF414145))) {
            Box(Modifier.fillMaxWidth(progress).fillMaxSize().background(AppAccent))
        }
    }
}

@Composable
private fun CollapsedPlayerStrip(
    track: MusicTrack,
    positionMs: Long,
    onRestore: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val progress = if (track.durationMs > 0L) (positionMs.toFloat() / track.durationMs).coerceIn(0f, 1f) else 0f
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .background(AppSurface).clickable(onClick = onRestore),
    ) {
        Row(Modifier.fillMaxWidth().height(42.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            key(track.id) { Artwork(track, 30) }
            Text(track.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
            Box(Modifier.clickable(onClick = onPrevious).padding(horizontal = 7.dp)) { MusicBoxIcon(MusicBoxIcon.Previous, tint = Color.LightGray, size = 18.dp) }
            Box(Modifier.clickable(onClick = onNext).padding(horizontal = 7.dp)) { MusicBoxIcon(MusicBoxIcon.Next, tint = Color.LightGray, size = 18.dp) }
            MusicBoxIcon(MusicBoxIcon.MoveUp, tint = AppAccent, size = 18.dp)
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFF414145))) {
            Box(Modifier.fillMaxWidth(progress).fillMaxSize().background(AppAccent))
        }
    }
}

@Composable
private fun FullPlayer(
    track: MusicTrack?,
    isPlaying: Boolean,
    positionMs: Long,
    repeatMode: RepeatMode,
    shuffleEnabled: Boolean,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onCollapse: () -> Unit,
    isFavorite: Boolean,
    onFavorite: (MusicTrack) -> Unit,
    queue: List<QueuedTrack>,
    currentQueueIndex: Int,
    onPlayQueueItem: (String) -> Unit,
    onRemoveQueueItem: (String) -> Unit,
    onMoveQueueItem: (String, Int) -> Unit,
    onClearQueue: () -> Unit,
    queueVisible: Boolean,
    onShowQueue: () -> Unit,
    onHideQueue: () -> Unit,
) {
    if (track == null) {
        EmptyState("Reproduce una canción para abrir el reproductor")
        return
    }
    val dragThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    val currentOnCollapse by rememberUpdatedState(onCollapse)
    val currentOnShowQueue by rememberUpdatedState(onShowQueue)
    val duration = track.durationMs.coerceAtLeast(0L)
    var seeking by remember(track.id) { mutableStateOf(false) }
    var previewPosition by remember(track.id) { mutableStateOf(positionMs.toFloat()) }
    val sliderPosition = if (seeking) previewPosition else positionMs.toFloat().coerceIn(0f, duration.toFloat())
    AnimatedContent(
        targetState = queueVisible,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(160)) + slideInVertically { it }) togetherWith
                    (fadeOut(tween(120)) + slideOutVertically { -it / 4 })
            } else {
                (fadeIn(tween(160)) + slideInVertically { -it / 4 }) togetherWith
                    (fadeOut(tween(120)) + slideOutVertically { it })
            }
        },
        label = "player-queue-content",
    ) { showingQueue ->
      if (showingQueue) {
          QueueView(
              queue = queue,
              currentTrackId = track.id,
              currentQueueIndex = currentQueueIndex,
              onPlay = onPlayQueueItem,
              onRemove = onRemoveQueueItem,
              onMove = onMoveQueueItem,
              onClear = onClearQueue,
              onClose = onHideQueue,
          )
      } else {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)
            .pointerInput(dragThreshold) {
                var dragDistance = 0f
                detectVerticalDragGestures(
                    onVerticalDrag = { _, amount -> dragDistance += amount },
                    onDragEnd = {
                        when {
                            dragDistance >= dragThreshold -> currentOnCollapse()
                            dragDistance <= -dragThreshold -> currentOnShowQueue()
                        }
                        dragDistance = 0f
                    },
                    onDragCancel = { dragDistance = 0f },
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
      ) {
        key(track.id) { Artwork(track, 340) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(track.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = MaterialTheme.typography.titleMedium, color = Color.LightGray, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center)
            Text(track.album, style = MaterialTheme.typography.bodyLarge, color = Color.LightGray, modifier = Modifier.fillMaxWidth().padding(top = 18.dp), textAlign = TextAlign.Center)
            track.year?.let { Text(it.toString(), style = MaterialTheme.typography.bodyMedium, color = Color.Gray, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
            Row(
                Modifier.padding(top = 12.dp).clip(CircleShape)
                    .background(if (isFavorite) AppAccent.copy(alpha = 0.22f) else AppSurface)
                    .clickable { onFavorite(track) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MusicBoxIcon(MusicBoxIcon.Bookmark, tint = if (isFavorite) AppAccent else Color.LightGray, active = isFavorite, size = 22.dp)
                Text(if (isFavorite) "En favoritos" else "Añadir a favoritos", color = if (isFavorite) AppAccent else Color.LightGray)
            }
        }
        Column(Modifier.fillMaxWidth()) {
            Slider(
                value = sliderPosition,
                onValueChange = {
                    seeking = true
                    previewPosition = it
                },
                onValueChangeFinished = {
                    if (seeking) onSeek(previewPosition.toLong())
                    seeking = false
                },
                valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                enabled = duration > 0L,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatDuration(sliderPosition.toLong()), style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                Text(formatDuration(duration), style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PlaybackModeButton(
                icon = MusicBoxIcon.Shuffle,
                label = if (shuffleEnabled) "Desactivar reproducción aleatoria" else "Activar reproducción aleatoria",
                active = shuffleEnabled,
                onClick = onToggleShuffle,
            )
            TransportButton(MusicBoxIcon.Previous, "Canción anterior", onPrevious)
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(AppAccent).clickable(onClick = onToggle)
                    .semantics { contentDescription = if (isPlaying) "Pausar" else "Reproducir"; role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                MusicBoxIcon(if (isPlaying) MusicBoxIcon.Pause else MusicBoxIcon.Play, tint = Color.White, size = 38.dp)
            }
            TransportButton(MusicBoxIcon.Next, "Siguiente canción", onNext)
            PlaybackModeButton(
                icon = if (repeatMode == RepeatMode.ONE) MusicBoxIcon.RepeatOne else MusicBoxIcon.Repeat,
                label = when (repeatMode) {
                    RepeatMode.OFF -> "Repetición desactivada; cambiar a repetir playlist"
                    RepeatMode.ALL -> "Repetir playlist; cambiar a repetir canción"
                    RepeatMode.ONE -> "Repetir canción; desactivar repetición"
                },
                active = repeatMode != RepeatMode.OFF,
                onClick = onCycleRepeat,
            )
        }
      }
    }
}

@Composable
private fun SleepTimerDialog(
    activeMode: SleepTimerMode,
    onDismiss: () -> Unit,
    onSetTimer: (SleepTimerMode, Long?) -> Unit,
    onCancelTimer: () -> Unit,
) {
    var durationMinutes by remember { mutableStateOf("30") }
    var hour by remember { mutableStateOf("23") }
    var minute by remember { mutableStateOf("00") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Temporizador") },
        text = {
            Column(
                Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (activeMode != SleepTimerMode.OFF) {
                    Text("Activo: ${sleepTimerLabel(activeMode, null)}", color = AppAccent)
                }
                Text("Después de un tiempo", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = durationMinutes,
                        onValueChange = { durationMinutes = it.filter(Char::isDigit).take(4) },
                        label = { Text("Minutos") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = {
                        val minutes = durationMinutes.toLongOrNull()?.coerceIn(1L, 1440L) ?: return@Button
                        onSetTimer(SleepTimerMode.AFTER_DURATION, System.currentTimeMillis() + minutes * 60_000L)
                    }) { Text("Iniciar") }
                }
                Text("A una hora concreta", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hour,
                        onValueChange = { hour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hora") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Text(":")
                    OutlinedTextField(
                        value = minute,
                        onValueChange = { minute = it.filter(Char::isDigit).take(2) },
                        label = { Text("Minuto") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = {
                        val targetHour = hour.toIntOrNull()?.takeIf { it in 0..23 } ?: return@Button
                        val targetMinute = minute.toIntOrNull()?.takeIf { it in 0..59 } ?: return@Button
                        val now = Calendar.getInstance()
                        val target = now.clone() as Calendar
                        target.set(Calendar.HOUR_OF_DAY, targetHour)
                        target.set(Calendar.MINUTE, targetMinute)
                        target.set(Calendar.SECOND, 0)
                        target.set(Calendar.MILLISECOND, 0)
                        if (target.timeInMillis <= now.timeInMillis) target.add(Calendar.DAY_OF_YEAR, 1)
                        onSetTimer(SleepTimerMode.AT_TIME, target.timeInMillis)
                    }) { Text("Fijar") }
                }
                Text("Al terminar", style = MaterialTheme.typography.titleSmall)
                Button(onClick = { onSetTimer(SleepTimerMode.END_OF_TRACK, null) }, modifier = Modifier.fillMaxWidth()) {
                    Text("La canción actual")
                }
                Button(onClick = { onSetTimer(SleepTimerMode.END_OF_SOURCE, null) }, modifier = Modifier.fillMaxWidth()) {
                    Text("La playlist actual")
                }
                Button(onClick = { onSetTimer(SleepTimerMode.END_OF_QUEUE, null) }, modifier = Modifier.fillMaxWidth()) {
                    Text("La cola manual")
                }
            }
        },
        confirmButton = {
            if (activeMode != SleepTimerMode.OFF) {
                TextButton(onClick = onCancelTimer) { Text("Cancelar temporizador") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}

private fun sleepTimerLabel(mode: SleepTimerMode, deadlineMs: Long?): String = when (mode) {
    SleepTimerMode.OFF -> "Temporizador"
    SleepTimerMode.AFTER_DURATION -> deadlineMs?.let {
        val minutes = ((it - System.currentTimeMillis()).coerceAtLeast(0L) / 60_000L)
        "Se detiene en ${minutes} min"
    } ?: "Detención programada"
    SleepTimerMode.AT_TIME -> deadlineMs?.let {
        val time = Calendar.getInstance().apply { timeInMillis = it }
        "Se detiene a las %02d:%02d".format(time.get(Calendar.HOUR_OF_DAY), time.get(Calendar.MINUTE))
    } ?: "Hora programada"
    SleepTimerMode.END_OF_TRACK -> "Al terminar la canción"
    SleepTimerMode.END_OF_SOURCE -> "Al terminar la playlist"
    SleepTimerMode.END_OF_QUEUE -> "Al terminar la cola"
}

@Composable
private fun PlaybackModeButton(icon: MusicBoxIcon, label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (active) AppAccent.copy(alpha = 0.24f) else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        MusicBoxIcon(icon, tint = if (active) AppAccent else Color.LightGray, size = 26.dp, active = active)
    }
}

@Composable
private fun TransportButton(icon: MusicBoxIcon, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(58.dp).clip(CircleShape).clickable(onClick = onClick)
            .semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        MusicBoxIcon(icon, tint = Color.White, size = 28.dp)
    }
}

@Composable
private fun QueueView(
    queue: List<QueuedTrack>,
    currentTrackId: String?,
    currentQueueIndex: Int,
    onPlay: (String) -> Unit,
    onRemove: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onClear: () -> Unit,
    onClose: (() -> Unit)? = null,
    maxHeight: Dp? = null,
) {
    val pendingEntries = queue.mapIndexedNotNull { index, item ->
        if (item.isCompleted) null else index to item
    }
    if (pendingEntries.isEmpty()) {
        if (onClose == null) {
            EmptyState("No hay canciones pendientes. Añade canciones desde el menú de una canción.")
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Cola", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Box(Modifier.clickable(onClick = onClose).padding(8.dp)) { MusicBoxIcon(MusicBoxIcon.MoveDown, tint = AppAccent) }
                }
                EmptyState("No hay canciones pendientes. Añade canciones desde el menú de una canción.")
            }
        }
        return
    }
    val listState = rememberLazyListState()
    val dragThresholdPx = with(LocalDensity.current) { 58.dp.toPx() }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().then(if (maxHeight == null) Modifier.fillMaxHeight() else Modifier.heightIn(max = maxHeight))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Cola", style = MaterialTheme.typography.titleLarge)
                Text("${pendingEntries.size} pendientes", color = Color.LightGray)
            }
            onClose?.let { close ->
                Box(Modifier.clickable(onClick = close).padding(8.dp)) { MusicBoxIcon(MusicBoxIcon.MoveDown, tint = AppAccent) }
            }
            Text("Vaciar", color = AppAccent, modifier = Modifier.clickable(onClick = onClear).padding(8.dp))
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            itemsIndexed(pendingEntries, key = { _, entry -> entry.second.track.id }, contentType = { _, _ -> "queued-track" }) { pendingIndex, entry ->
                val (queueIndex, queuedTrack) = entry
                val track = queuedTrack.track
                var dragDistance by remember(track.id) { mutableFloatStateOf(0f) }
                var dragIndex by remember(track.id) { mutableIntStateOf(pendingIndex) }
                var isDragging by remember(track.id) { mutableStateOf(false) }
                LaunchedEffect(pendingIndex, isDragging) {
                    if (!isDragging) dragIndex = pendingIndex
                }
                Row(
                    Modifier.fillMaxWidth().animateItem().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                        .background(when {
                            isDragging -> AppAccent.copy(alpha = 0.3f)
                            track.id == currentTrackId && queueIndex == currentQueueIndex -> AppAccent.copy(alpha = 0.35f)
                            else -> AppSurface
                        })
                        .clickable { onPlay(track.id) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(track, 52)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.clickable { onRemove(track.id) }.padding(horizontal = 8.dp)) { MusicBoxIcon(MusicBoxIcon.Close, tint = Color.LightGray, size = 20.dp) }
                    Box(
                        Modifier.size(42.dp)
                            .pointerInput(track.id, pendingEntries.size, dragThresholdPx) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        isDragging = true
                                        dragIndex = pendingIndex
                                        dragDistance = 0f
                                    },
                                    onDragEnd = {
                                        isDragging = false
                                        dragDistance = 0f
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                        dragDistance = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragDistance += amount.y
                                        while (dragDistance >= dragThresholdPx && dragIndex < pendingEntries.lastIndex) {
                                            onMove(track.id, 1)
                                            dragIndex++
                                            dragDistance -= dragThresholdPx
                                        }
                                        while (dragDistance <= -dragThresholdPx && dragIndex > 0) {
                                            onMove(track.id, -1)
                                            dragIndex--
                                            dragDistance += dragThresholdPx
                                        }
                                        val itemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == track.id }
                                        when {
                                            itemInfo != null && itemInfo.offset < listState.layoutInfo.viewportStartOffset + dragThresholdPx -> {
                                                scope.launch { listState.scrollBy(-dragThresholdPx) }
                                            }
                                            itemInfo != null && itemInfo.offset + itemInfo.size > listState.layoutInfo.viewportEndOffset - dragThresholdPx -> {
                                                scope.launch { listState.scrollBy(dragThresholdPx) }
                                            }
                                        }
                                    },
                                )
                            }
                            .semantics { contentDescription = "Mantén pulsado y arrastra para reordenar"; role = Role.Button },
                        contentAlignment = Alignment.Center,
                    ) {
                        MusicBoxIcon(MusicBoxIcon.DragHandle, tint = if (isDragging) AppAccent else Color.LightGray, size = 24.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Artwork(track: MusicTrack, sizeDp: Int) {
    val context = LocalContext.current
    val sizeBucket = if (sizeDp > 100) 640 else 192
    val artworkUri = track.artworkUri?.let(Uri::parse)
    val cacheKey = artworkCacheKey(track, sizeBucket)
    val artwork by produceState(ArtworkBitmapCache.get(cacheKey), cacheKey) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                ArtworkBitmapCache.get(cacheKey) ?: loadArtworkBitmap(context, track, artworkUri, sizeBucket)
                    ?.also { ArtworkBitmapCache.put(cacheKey, it) }
            }
        }
    }
    val artworkImage = remember(artwork) { artwork?.asImageBitmap() }
    Surface(
        modifier = Modifier.size(sizeDp.dp),
        color = Color(0xFF34343A),
        shape = RoundedCornerShape(if (sizeDp > 100) 28.dp else 12.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (artworkImage != null) {
                Image(
                    bitmap = artworkImage,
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

private fun artworkCacheKey(track: MusicTrack, sizeBucket: Int): String {
    val artworkUri = track.artworkUri?.let(Uri::parse)
    val sourceKey = artworkUri?.toString()
        ?: if (track.id.matches(Regex("[A-Za-z0-9_-]{11}"))) "https://i.ytimg.com/vi/${track.id}/hqdefault.jpg"
        else track.filePath
    return "${track.id}:$sourceKey@$sizeBucket"
}

private suspend fun preloadArtworkBitmap(context: android.content.Context, track: MusicTrack, sizeBucket: Int) {
    val key = artworkCacheKey(track, sizeBucket)
    if (ArtworkBitmapCache.get(key) != null) return
    val uri = track.artworkUri?.let(Uri::parse)
    withContext(Dispatchers.IO) {
        if (ArtworkBitmapCache.get(key) == null) {
            runCatching { loadArtworkBitmap(context, track, uri, sizeBucket) }
                .getOrNull()
                ?.let { ArtworkBitmapCache.put(key, it) }
        }
    }
}

private object ArtworkBitmapCache {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int = (bitmap.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
}

private fun loadArtworkBitmap(context: android.content.Context, track: MusicTrack, uri: Uri?, sizeBucket: Int): Bitmap? {
    val stream = when {
        uri != null && uri.scheme in setOf("http", "https") -> {
            URL(uri.toString()).openConnection().apply {
                connectTimeout = 5_000
                readTimeout = 5_000
            }.getInputStream()
        }
        uri?.scheme == "file" -> File(uri.path.orEmpty()).inputStream()
        uri != null -> context.contentResolver.openInputStream(uri)
        track.id.matches(Regex("[A-Za-z0-9_-]{11}")) -> {
            URL("https://i.ytimg.com/vi/${track.id}/hqdefault.jpg").openConnection().apply {
                connectTimeout = 5_000
                readTimeout = 5_000
            }.getInputStream()
        }
        else -> null
    } ?: return null
    val bytes = stream.use { it.readBytes() }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val targetPixels = (sizeBucket * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > targetPixels * 2 || bounds.outHeight / sampleSize > targetPixels * 2) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    val isYouTubeArtwork = uri?.host?.endsWith("ytimg.com") == true ||
        (uri == null && track.id.matches(Regex("[A-Za-z0-9_-]{11}")))
    return if (isYouTubeArtwork) cropYouTubeArtwork(decoded) else decoded
}

private fun cropYouTubeArtwork(bitmap: Bitmap): Bitmap {
    var left = 0
    var top = 0
    var right = bitmap.width
    var bottom = bitmap.height
    val maxTrimX = (bitmap.width * 0.24f).toInt()
    val maxTrimY = (bitmap.height * 0.24f).toInt()

    fun nearlyUniformEdge(isRow: Boolean, edge: Int, start: Int, end: Int): Boolean {
        val length = end - start
        if (length <= 0) return false
        val reference = if (isRow) bitmap.getPixel(start, edge) else bitmap.getPixel(edge, start)
        val step = (length / 72).coerceAtLeast(1)
        var matches = 0
        var samples = 0
        var position = start
        while (position < end) {
            val color = if (isRow) bitmap.getPixel(position, edge) else bitmap.getPixel(edge, position)
            val difference = maxOf(
                kotlin.math.abs(android.graphics.Color.red(color) - android.graphics.Color.red(reference)),
                kotlin.math.abs(android.graphics.Color.green(color) - android.graphics.Color.green(reference)),
                kotlin.math.abs(android.graphics.Color.blue(color) - android.graphics.Color.blue(reference)),
            )
            if (difference <= 18) matches++
            samples++
            position += step
        }
        return samples > 0 && matches.toFloat() / samples >= 0.94f
    }

    while (top < maxTrimY && bottom - top > bitmap.height * 0.52f && nearlyUniformEdge(true, top, left, right)) top++
    while (bitmap.height - bottom < maxTrimY && bottom - top > bitmap.height * 0.52f && nearlyUniformEdge(true, bottom - 1, left, right)) bottom--
    while (left < maxTrimX && right - left > bitmap.width * 0.52f && nearlyUniformEdge(false, left, top, bottom)) left++
    while (bitmap.width - right < maxTrimX && right - left > bitmap.width * 0.52f && nearlyUniformEdge(false, right - 1, top, bottom)) right--

    val contentWidth = right - left
    val contentHeight = bottom - top
    val side = minOf(contentWidth, contentHeight)
    if (side <= 0) return bitmap
    val cropLeft = left + (contentWidth - side) / 2
    val cropTop = top + (contentHeight - side) / 2
    return Bitmap.createBitmap(bitmap, cropLeft, cropTop, side, side)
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
