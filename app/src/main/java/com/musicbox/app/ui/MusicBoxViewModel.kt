package com.musicbox.app.ui

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.musicbox.app.AppContainer
import com.musicbox.app.backup.BackupFrequency
import com.musicbox.app.backup.ImportedAudio
import com.musicbox.app.backup.LibraryBackup
import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MissingTrack
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.data.PlaylistGap
import com.musicbox.app.data.PlaylistTrack
import com.musicbox.app.data.entryId
import com.musicbox.app.data.playlistSummaries
import com.musicbox.app.lyrics.LyricsState
import com.musicbox.app.player.TransitionMode
import com.musicbox.app.playlistfile.LibraryMatcher
import com.musicbox.app.playlistfile.PlaylistFile
import com.musicbox.app.ui.navigation.CollectionRef
import com.musicbox.app.ui.navigation.Destination
import com.musicbox.app.ui.navigation.LibraryTab
import com.musicbox.app.ui.navigation.NavigationState
import com.musicbox.app.ui.navigation.Place
import com.musicbox.app.ui.search.YouTubeSearcher
import com.musicbox.app.ui.search.toStreamedTrack
import com.musicbox.app.ui.settings.BackupWork
import com.musicbox.app.youtube.AudioQuality
import com.musicbox.app.youtube.YouTubeResult
import com.musicbox.app.youtube.YouTubeSearch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The dialog on screen, if any. */
sealed interface AppDialog {
    data class Download(val initialUrl: String = "") : AppDialog
    data object SleepTimer : AppDialog
    /** With [tracks], the new playlist starts with them. */
    data class CreatePlaylist(val tracks: List<MusicTrack> = emptyList()) : AppDialog
    data class AddTracks(val playlist: MusicPlaylist) : AppDialog
    data class RenamePlaylist(val playlist: MusicPlaylist) : AppDialog
    data class PlaylistCover(val playlist: MusicPlaylist) : AppDialog
    data class DeletePlaylist(val playlist: MusicPlaylist) : AppDialog
    data class UnlinkPlaylist(val playlist: MusicPlaylist) : AppDialog
    data class DeleteTrack(val track: MusicTrack) : AppDialog
    data class EditTrack(val track: MusicTrack) : AppDialog
    data class RefreshMetadata(val playlist: MusicPlaylist) : AppDialog
    data object RefreshLibraryMetadata : AppDialog
    data class RestoreBackup(val source: Uri, val backup: LibraryBackup) : AppDialog
}

/** A removal that can still be taken back. */
class PendingUndo(val message: String, val undo: () -> Unit)

data class MusicBoxUiState(
    val tracks: List<MusicTrack> = emptyList(),
    val playlists: List<MusicPlaylist> = emptyList(),
    val favorites: List<MusicTrack> = emptyList(),
    val navigation: NavigationState = NavigationState(),
) {
    val localPlaylists: List<MusicPlaylist> get() = playlists.filter { it.sourcePlaylistId == null }

    /** As it is stored now: the one in [navigation] keeps the name it had when it was opened. */
    val selectedPlaylist: MusicPlaylist?
        get() = navigation.selectedPlaylist?.let { selected -> playlists.firstOrNull { it.id == selected.id } ?: selected }
}

/** Navigation and library actions. Playback commands go straight to [player]. */
class MusicBoxViewModel(container: AppContainer) : ViewModel() {
    private val repository = container.repository
    private val importer = container.importer
    private val playlistFiles = container.playlistFiles
    private val playlistCovers = container.playlistCovers
    private val downloadManager = container.downloads
    private val librarySettings = container.librarySettings
    private val lyricsService = container.lyrics
    private val lyricsSettings = container.lyricsSettings
    private val downloadSettings = container.downloadSettings
    private val transitionSettings = container.transitionSettings
    private val updateManager = container.updates
    private val playlistService = container.playlistService
    private val metadataRefresher = container.metadataRefresher
    private val backups = container.backups
    private val automaticBackups = container.automaticBackups
    val player = container.player
    val playback = player.state
    val downloads = downloadManager.state
    val defaultLibraryTab = librarySettings.defaultTab
    val downloadQuality = downloadSettings.quality
    val transitionMode = transitionSettings.mode
    val transitionSeconds = transitionSettings.seconds
    val metadataProgress = metadataRefresher.progress
    val metadataOutcome = metadataRefresher.outcome
    val updateState = updateManager.state
    val updateNotice = updateManager.notice
    val verseVisible = lyricsSettings.verseVisible
    val lyricsOffset = lyricsSettings.offsetMs

    /** Lyrics of the current track. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val lyrics = playback.map { it.track?.id }.distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(LyricsState()) else lyricsService.observe(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), LyricsState())

    private val navigation = MutableStateFlow(NavigationState(libraryTab = librarySettings.defaultTab.value))
    private val playlistMoves = Mutex()
    private val trackMoves = Mutex()
    private val mutablePendingUndo = MutableStateFlow<PendingUndo?>(null)
    val pendingUndo = mutablePendingUndo.asStateFlow()

    val uiState = combine(repository.tracks, repository.playlists, repository.favorites, navigation, ::MusicBoxUiState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, MusicBoxUiState())

    val played = repository.played.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    internal val youTubeSearcher = YouTubeSearcher(YouTubeSearch(), viewModelScope)

    /** Of the songs missing from a playlist, apart so that the search screen keeps its results. */
    internal val missingSearcher = YouTubeSearcher(YouTubeSearch(), viewModelScope)

    private val mutableOpeningId = MutableStateFlow<String?>(null)

    /** The YouTube playlist whose songs are being read, to play them. */
    val openingId = mutableOpeningId.asStateFlow()
    private var openingJob: Job? = null
    private val mutableNotices = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** What went wrong while playing or importing, to show it for a moment. */
    val notices = merge(player.failures, automaticBackups.messages, mutableNotices)

    val playlistSummaries = combine(repository.tracks, repository.allPlaylistLinks, ::playlistSummaries)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyMap())

    init {
        container.prefetchArtwork()
        // What the first song from YouTube would wait for, once there is one to tap.
        viewModelScope.launch {
            val song = youTubeSearcher.state.mapNotNull { state -> state.results.firstOrNull { !it.isPlaylist } }.first()
            container.audioResolver.prepare(song.id)
        }
        viewModelScope.launch {
            downloadManager.playlistSynced.collect { playlist ->
                navigation.update {
                    // Only the playlist on screen: a download must not take the user to another one.
                    if (it.selectedPlaylist?.id == playlist.id) it.copy(selectedPlaylist = playlist) else it
                }
            }
        }
    }

    // --- Navigation ---

    fun navigate(destination: Destination) = navigation.update { it.switchTo(destination) }

    fun openSettings() = navigation.update { it.enter(Place(Destination.SETTINGS)) }

    fun openBackups() = navigation.update { it.enter(Place(Destination.BACKUP)) }

    fun open(place: Place) = navigation.update { it.enter(place) }

    fun openFavorites() = navigation.update { it.enter(Place(Destination.FAVORITES)) }

    fun openPlaylist(playlist: MusicPlaylist) = navigation.update { it.enter(Place(Destination.PLAYLIST, playlist = playlist)) }

    fun openCollection(kind: CollectionKind, name: String) = navigation.update {
        it.enter(Place(Destination.COLLECTION, collection = CollectionRef(kind, name)))
    }

    fun goBack() = navigation.update { it.back(playerAvailable = playback.value.track != null) }

    fun selectLibraryTab(tab: LibraryTab) = navigation.update { it.copy(libraryTab = tab) }

    fun openFullPlayer() = navigation.update {
        it.copy(
            destinationBeforePlayer = if (it.destination != Destination.PLAYER) it.destination else it.destinationBeforePlayer,
            destination = Destination.PLAYER,
            playerQueueVisible = false,
        )
    }

    fun collapseFullPlayer() = navigation.update {
        it.copy(
            destination = it.destinationBeforePlayer.takeIf { d -> d != Destination.PLAYER } ?: Destination.HOME,
            playerQueueVisible = false,
            playerLyricsVisible = false,
        )
    }

    fun showPlayerQueue(visible: Boolean) = navigation.update { it.copy(playerQueueVisible = visible) }

    /** Opening them also looks for a newer version. */
    fun showPlayerLyrics(visible: Boolean) {
        navigation.update { it.copy(playerLyricsVisible = visible) }
        if (visible) playback.value.track?.let { lyricsService.refresh(it.id) }
    }

    fun showDialog(dialog: AppDialog) = navigation.update { it.copy(dialog = dialog) }

    fun dismissDialog() = navigation.update { it.copy(dialog = null) }

    // --- Backups ---

    private val mutableBackupWork = MutableStateFlow<BackupWork?>(null)
    val backupWork = mutableBackupWork.asStateFlow()

    val importedAudio = backups.importedAudio.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ImportedAudio())

    /** Songs of a restored backup whose audio is not on the phone. */
    val songsWithoutAudio = repository.withoutAudio.map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    fun exportBackup(target: Uri, includeAudio: Boolean) = workOnBackup(BackupWork.EXPORTING, "No se ha podido guardar la copia") {
        backups.write(target, backups.prepare(includeAudio))
        automaticBackups.backupSaved()
        mutableNotices.emit("Copia de seguridad guardada")
    }

    val automaticBackup = automaticBackups.state

    fun setBackupFrequency(frequency: BackupFrequency) = automaticBackups.setFrequency(frequency)

    fun setBackupFolder(folder: Uri, frequency: BackupFrequency) = automaticBackups.setFolder(folder, frequency)

    fun backUpNow() = automaticBackups.runNow()

    fun backUpIfDue() = automaticBackups.runIfDue()

    /** Reads the file and asks before changing anything. */
    fun openBackup(source: Uri) {
        viewModelScope.launch {
            val backup = try {
                backups.read(source)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("MusicBoxViewModel", "Could not read the backup", error)
                null
            }
            if (backup == null) mutableNotices.emit("Ese archivo no es una copia de MusicBox, o es de una versión más nueva") else showDialog(AppDialog.RestoreBackup(source, backup))
        }
    }

    fun restoreBackup(source: Uri, backup: LibraryBackup) {
        dismissDialog()
        // A download could change a playlist that is being replaced.
        if (downloads.value.isDownloading) {
            mutableNotices.tryEmit("Espera a que terminen las descargas, o ponlas en pausa")
            return
        }
        workOnBackup(BackupWork.RESTORING, "No se ha podido restaurar la copia") {
            backups.restore(source, backup)
            val kept = backup.playlists.mapTo(HashSet()) { it.id }
            navigation.update { state ->
                val open = state.origins + state.leftInLibrary
                (open.mapNotNull { it.playlist?.id } + listOfNotNull(state.selectedPlaylist?.id)).filterNot { it in kept }
                    .fold(state) { cleaned, id -> cleaned.without(id) }
            }
            val pending = repository.withoutAudio.first().size
            if (pending > 0) downloadManager.downloadPendingSongs()
            val songs = if (pending == 1) "1 canción" else "$pending canciones"
            mutableNotices.emit(if (pending == 0) "Copia restaurada" else "Copia restaurada. Se descargarán $songs")
        }
    }

    fun downloadPendingSongs() {
        if (downloadManager.downloadPendingSongs()) navigation.update { it.switchTo(Destination.DOWNLOADS) }
    }

    private fun workOnBackup(work: BackupWork, failure: String, action: suspend () -> Unit) {
        if (mutableBackupWork.value != null) return
        mutableBackupWork.value = work
        viewModelScope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("MusicBoxViewModel", failure, error)
                mutableNotices.emit(failure)
            } finally {
                mutableBackupWork.value = null
            }
        }
    }

    // --- Downloads ---

    fun openDownloadDialog() {
        // While paused the message tells why.
        if (!downloads.value.isPaused) downloadManager.showMessage("")
        showDialog(AppDialog.Download())
    }

    /** With [inPlace] the playlist is updated without leaving its screen. */
    fun download(url: String, inPlace: Boolean = false) {
        if (!downloadManager.enqueue(url, inPlace)) return
        if (!inPlace) navigation.update { it.switchTo(Destination.DOWNLOADS).copy(dialog = null) }
    }

    fun downloadStreamed(track: MusicTrack) {
        downloadManager.enqueue(videoUrl(track.id))
    }

    /** The search shows how it goes, so it stays on screen. */
    fun downloadFound(result: YouTubeResult) {
        downloadManager.enqueue(result.url)
    }

    /** Reads every track of a YouTube playlist again, replacing manual edits. */
    fun refreshMetadata(playlist: MusicPlaylist) {
        downloadManager.enqueue(playlist.sourceUrl.orEmpty(), inPlace = true, allMetadata = true)
        dismissDialog()
    }

    /** The same for every song of the library that comes from YouTube. */
    fun refreshLibraryMetadata() {
        metadataRefresher.start()
        dismissDialog()
    }

    fun consumeMetadataOutcome() = metadataRefresher.consumeOutcome()

    fun retryFailedDownloads() = downloadManager.retryFailed()

    fun cancelDownloads() = downloadManager.cancelAll()

    fun pauseDownloads() = downloadManager.pauseByUser()

    fun resumeDownloads() = downloadManager.resume()

    /** Goes on with what the app left halfway, not with what the user paused. */
    fun resumeInterruptedDownloads() = downloadManager.resumeUnlessPaused()

    fun postponeDownload(requestId: String) = downloadManager.postpone(requestId)

    fun goOnWithDownload(requestId: String) = downloadManager.goOn(requestId)

    fun removeDownload(requestId: String) = downloadManager.remove(requestId)

    fun moveDownload(requestId: String, steps: Int) = downloadManager.move(requestId, steps)

    fun consumeRefreshNotice() = downloadManager.consumeRefreshNotice()

    /** The library also changes to it now, not only the next time the app starts. */
    fun setDefaultLibraryTab(tab: LibraryTab) {
        librarySettings.setDefaultTab(tab)
        selectLibraryTab(tab)
    }

    // --- Playing from YouTube ---

    /** Plays a song or a whole list without saving it. */
    fun playFound(result: YouTubeResult) {
        openingJob?.cancel()
        mutableOpeningId.value = null
        if (!result.isPlaylist) {
            val track = result.toStreamedTrack()
            repository.streamed.add(track)
            player.playNow(track, PlaybackSource.YOUTUBE)
            return
        }
        mutableOpeningId.value = result.id
        openingJob = viewModelScope.launch {
            try {
                val (_, items) = playlistService.fetchAll(result.url)
                repository.streamed.addPlaylist(result.id, items.map { it.toStreamedTrack() })
                val first = repository.sourceTracks(PlaybackSource.YOUTUBE, result.id).firstOrNull()
                if (first != null) player.playNow(first, PlaybackSource.YOUTUBE, result.id) else mutableNotices.emit("No tiene canciones")
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableNotices.emit("No se ha podido abrir. Comprueba la conexión.")
            }
            mutableOpeningId.value = null
        }
    }

    fun playNextStreamed(track: MusicTrack, sourceType: String, sourcePlaylistId: String?) {
        repository.streamed.add(track)
        player.playNext(track, sourceType, sourcePlaylistId)
    }

    fun enqueueStreamed(track: MusicTrack, sourceType: String, sourcePlaylistId: String?) {
        repository.streamed.add(track)
        player.enqueue(track, sourceType, sourcePlaylistId)
    }

    // --- Updates ---

    fun checkUpdates() = updateManager.check()

    fun checkUpdatesDaily() = updateManager.checkDaily()

    fun downloadUpdate() = updateManager.download()

    fun installUpdate() = updateManager.install()

    fun consumeUpdateNotice() = updateManager.consumeNotice()

    // --- Lyrics ---

    fun toggleVerse() = lyricsSettings.setVerseVisible(!verseVisible.value)

    fun retryLyrics() {
        playback.value.track?.let { lyricsService.request(it.id) }
    }

    fun shiftLyrics(deltaMs: Long) = withCurrentTrack { repository.shiftLyrics(it, deltaMs, lyricsOffset.value) }

    fun setDownloadQuality(quality: AudioQuality) = downloadSettings.setQuality(quality)

    fun setTransitionMode(mode: TransitionMode) = transitionSettings.setMode(mode)

    fun setTransitionSeconds(seconds: Int) = transitionSettings.setSeconds(seconds)

    fun setLyricsOffset(offsetMs: Long) = lyricsSettings.setOffset(offsetMs)

    fun resetLyricsOffset() = withCurrentTrack { repository.resetLyricsOffset(it) }

    private fun withCurrentTrack(action: suspend (trackId: String) -> Unit) {
        val trackId = playback.value.track?.id ?: return
        viewModelScope.launch { action(trackId) }
    }

    // --- Library ---

    fun importAudio(uri: Uri) {
        viewModelScope.launch {
            runCatching { importer.import(uri) }
                .onSuccess { repository.saveTrack(it) }
                .onFailure { downloadManager.showMessage(it.message ?: "No se pudo importar el audio") }
        }
    }

    fun saveTrack(track: MusicTrack) {
        viewModelScope.launch {
            repository.saveTrack(track)
            // The new title or artist may find the lyrics that were missing.
            lyricsService.request(track.id)
        }
        dismissDialog()
    }

    fun toggleFavorite(track: MusicTrack) {
        val isFavorite = uiState.value.favorites.any { it.id == track.id }
        viewModelScope.launch { repository.setFavorite(track.id, !isFavorite) }
    }

    fun deleteTracks(tracks: List<MusicTrack>) {
        viewModelScope.launch {
            val ids = tracks.map { it.id }.toSet()
            player.forgetTracks(ids)
            repository.deleteTracks(ids.toList())
        }
    }

    // --- Playlists ---

    fun playlistTracks(playlistId: String): Flow<List<MusicTrack>> = repository.tracksInPlaylist(playlistId)

    /** The songs of the playlist that are not in the library. */
    fun playlistGaps(playlistId: String): Flow<List<PlaylistGap>> = repository.gapsInPlaylist(playlistId)

    /** Makes a playlist with the songs of the library that a file names, keeping the place of the ones it lacks. */
    fun importPlaylist(uri: Uri) {
        viewModelScope.launch {
            try {
                val file = playlistFiles.read(uri)
                if (file == null) {
                    mutableNotices.emit("Ese archivo no es una playlist M3U8 o XSPF")
                    return@launch
                }
                val playlist = MusicPlaylist(id = "local:${UUID.randomUUID()}", name = file.name)
                val library = repository.tracks.first()
                val entries = withContext(Dispatchers.Default) {
                    val matcher = LibraryMatcher(library)
                    file.songs.distinct().map { song ->
                        matcher.find(song)?.let { PlaylistTrack(playlist.id, it.id, 0) }
                            ?: MissingTrack("missing:${UUID.randomUUID()}", playlist.id, song.title, song.artist, song.durationMs, 0)
                    }.distinctBy { it.entryId }
                }
                repository.importPlaylist(playlist, entries)
                openPlaylist(playlist)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableNotices.emit("No se ha podido importar la playlist")
            }
        }
    }

    fun exportPlaylist(playlist: MusicPlaylist, target: Uri) {
        viewModelScope.launch {
            try {
                val tracks = repository.tracksInPlaylist(playlist.id).first()
                val gaps = repository.gapsInPlaylist(playlist.id).first()
                playlistFiles.write(target, PlaylistFile.of(playlist.name, tracks, gaps))
                mutableNotices.emit("Playlist exportada")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("MusicBoxViewModel", "Could not export the playlist", error)
                mutableNotices.emit("No se ha podido exportar la playlist")
            }
        }
    }

    /** Puts a song of the library in the place of a missing one. */
    fun fillGap(missing: MissingTrack, track: MusicTrack) {
        viewModelScope.launch {
            repository.chooseForMissing(missing, track.id)
            repository.addTracksToPlaylist(missing.playlistId, listOf(track))
        }
    }

    /** The same with a song of YouTube, once it is downloaded. */
    fun downloadForGap(missing: MissingTrack, result: YouTubeResult) {
        viewModelScope.launch {
            repository.chooseForMissing(missing, result.id)
            downloadManager.enqueue(result.url, targetPlaylistId = missing.playlistId)
        }
    }

    /** Opens the new playlist, unless it is only made to put [tracks] in it. */
    fun createPlaylist(name: String, tracks: List<MusicTrack> = emptyList()) {
        val playlist = MusicPlaylist(id = "local:${UUID.randomUUID()}", name = name.trim())
        viewModelScope.launch {
            repository.savePlaylist(playlist)
            if (tracks.isEmpty()) openPlaylist(playlist) else saveToPlaylist(tracks, playlist.id)
        }
        dismissDialog()
    }

    fun renamePlaylist(playlist: MusicPlaylist, name: String) {
        viewModelScope.launch { repository.savePlaylist(playlist.copy(name = name.trim())) }
        dismissDialog()
    }

    /** The picture to cut the cover from, or null if it cannot be read. */
    suspend fun readPicture(uri: Uri): Bitmap? = playlistCovers.read(uri)

    fun setPlaylistCover(playlist: MusicPlaylist, cover: Bitmap) {
        viewModelScope.launch {
            try {
                repository.setPlaylistCover(playlist.id, playlistCovers.save(cover))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("MusicBoxViewModel", "Could not save the cover", error)
                mutableNotices.emit("No se ha podido guardar la portada")
            }
        }
        dismissDialog()
    }

    /** Goes back to the cover of its songs. */
    fun removePlaylistCover(playlist: MusicPlaylist) {
        viewModelScope.launch { repository.setPlaylistCover(playlist.id, null) }
        dismissDialog()
    }

    /** Turns a YouTube playlist into a local one, which is no longer synchronized. */
    fun unlinkPlaylist(playlist: MusicPlaylist) {
        // What is left of its download would import it again.
        playlist.sourcePlaylistId?.let(downloadManager::remove)
        viewModelScope.launch {
            repository.unlinkPlaylist(playlist.id)
            mutableNotices.emit("Ahora es una playlist local")
        }
        dismissDialog()
    }

    fun deletePlaylist(playlist: MusicPlaylist) {
        // Otherwise its download would create it again.
        playlist.sourcePlaylistId?.let(downloadManager::remove)
        viewModelScope.launch { repository.deletePlaylistAndPruneOrphans(playlist.id) }
        navigation.update { it.without(playlist.id).copy(dialog = null) }
    }

    /** Moves a playlist [steps] places; negative is up. */
    fun movePlaylist(playlistId: String, steps: Int) {
        viewModelScope.launch {
            playlistMoves.withLock { repeat(abs(steps)) { repository.movePlaylist(playlistId, steps.sign) } }
        }
    }

    /** Moves a song, or one that is missing. */
    fun movePlaylistEntry(playlistId: String, entryId: String, steps: Int) {
        viewModelScope.launch {
            trackMoves.withLock { repeat(abs(steps)) { repository.movePlaylistEntry(playlistId, entryId, steps.sign) } }
        }
    }

    fun addToPlaylist(tracks: List<MusicTrack>, playlistId: String) {
        viewModelScope.launch { saveToPlaylist(tracks, playlistId) }
    }

    /** The songs that are not in the library join the playlist once they are downloaded. */
    private suspend fun saveToPlaylist(tracks: List<MusicTrack>, playlistId: String) {
        val (streamed, saved) = tracks.partition { it.isStreamed }
        repository.addTracksToPlaylist(playlistId, saved)
        streamed.forEach { downloadManager.enqueue(videoUrl(it.id), targetPlaylistId = playlistId) }
    }

    fun removeFromPlaylist(tracks: List<MusicTrack>, playlistId: String) = removeEntries(tracks.mapTo(HashSet()) { it.id }, playlistId)

    /** Takes out of its playlist a song that is not in the library. */
    fun removeMissing(missing: MissingTrack) = removeEntries(setOf(missing.id), missing.playlistId)

    private fun removeEntries(ids: Set<String>, playlistId: String) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val before = trackMoves.withLock { repository.removeFromPlaylist(playlistId, ids) }
            val message = if (ids.size == 1) "Canción quitada de la playlist" else "${ids.size} canciones quitadas de la playlist"
            offerUndo(message) {
                viewModelScope.launch { trackMoves.withLock { repository.restoreToPlaylist(playlistId, before, ids) } }
            }
        }
    }

    // --- Queue ---

    fun removeFromQueue(entryId: String) {
        val before = playback.value.queue
        player.removeFromQueue(entryId)
        offerUndo("Canción quitada de la cola") { player.restoreToQueue(before, setOf(entryId)) }
    }

    fun clearQueue() {
        val before = playback.value.queue
        player.clearQueue()
        offerUndo("Cola vaciada") { player.restoreToQueue(before, before.mapTo(HashSet()) { it.entryId }) }
    }

    // --- Undo ---

    /** Only the latest removal can be undone. */
    private fun offerUndo(message: String, undo: () -> Unit) {
        mutablePendingUndo.value = PendingUndo(message, undo)
    }

    fun resolveUndo(pending: PendingUndo, undo: Boolean) {
        if (mutablePendingUndo.compareAndSet(pending, null) && undo) pending.undo()
    }

    private fun videoUrl(videoId: String) = "https://www.youtube.com/watch?v=$videoId"

    companion object {
        fun factory(container: AppContainer) = viewModelFactory { initializer { MusicBoxViewModel(container) } }
    }
}
