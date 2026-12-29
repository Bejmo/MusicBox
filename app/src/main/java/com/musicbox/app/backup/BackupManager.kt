package com.musicbox.app.backup

import android.content.ContentResolver
import android.net.Uri
import com.musicbox.app.artwork.PlaylistCovers
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.download.DownloadSettings
import com.musicbox.app.lyrics.LyricsSettings
import com.musicbox.app.player.TransitionMode
import com.musicbox.app.player.TransitionSettings
import com.musicbox.app.ui.library.LibrarySettings
import com.musicbox.app.ui.navigation.LibraryTab
import com.musicbox.app.widget.WidgetAppearance
import com.musicbox.app.widget.WidgetSettings
import com.musicbox.app.youtube.AudioQuality
import com.musicbox.app.youtube.YouTubeIds
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The songs imported from files of the phone, which cannot be downloaded again. */
data class ImportedAudio(val count: Int = 0, val bytes: Long = 0L)

/** A backup with the files that go with it: by the ID of their song, and [playlistCovers] by [BackupPlaylist.cover]. */
class PreparedBackup(
    val backup: LibraryBackup,
    val covers: Map<String, File>,
    val audio: Map<String, File>,
    val playlistCovers: Map<String, File>,
) {
    val isEmpty: Boolean get() = backup.tracks.isEmpty() && backup.playlists.isEmpty()

    /** A cover changed by the user keeps its name. */
    fun fingerprint(): String = backup.fingerprint(covers.map { (id, file) -> "$id:${file.length()}:${file.lastModified()}" })
}

/** Writes the library to a file that the user picks, and puts it back from it. */
class BackupManager(
    private val contentResolver: ContentResolver,
    private val repository: MusicLibraryRepository,
    private val librarySettings: LibrarySettings,
    private val lyricsSettings: LyricsSettings,
    private val widgetSettings: WidgetSettings,
    private val downloadSettings: DownloadSettings,
    private val transitionSettings: TransitionSettings,
    private val musicDirectory: File,
    private val coversDirectory: File,
) {
    val importedAudio: Flow<ImportedAudio> = repository.tracks.map { tracks ->
        val files = tracks.mapNotNull(::importedFile)
        ImportedAudio(files.size, files.sumOf { it.length() })
    }.flowOn(Dispatchers.IO)

    /** @param includeAudio also of the imported songs, which would be lost otherwise. */
    suspend fun prepare(includeAudio: Boolean): PreparedBackup = withContext(Dispatchers.IO) {
        val content = repository.libraryContent()
        val covers = content.tracks.mapNotNull { track -> customCover(track.artworkUri)?.let { track.id to it } }.toMap()
        val audio = if (includeAudio) content.tracks.mapNotNull { track -> importedFile(track)?.let { track.id to it } }.toMap() else emptyMap()
        val playlistCovers = content.playlists.mapNotNull { playlist -> customCover(playlist.artworkUri)?.let { playlist.id to it } }.toMap()
        val backup = LibraryBackup.of(
            content,
            covers.keys,
            currentSettings(),
            System.currentTimeMillis(),
            playlistCovers.mapValues { it.value.nameWithoutExtension },
        )
        PreparedBackup(backup, covers, audio, playlistCovers.values.associateBy { it.nameWithoutExtension })
    }

    suspend fun write(target: Uri, content: PreparedBackup) = withContext(Dispatchers.IO) {
        // Truncated, in case it takes the place of a longer file.
        val output = checkNotNull(contentResolver.openOutputStream(target, "wt")) { "Could not open the file to write" }
        BackupArchive.write(output, content.backup, content.covers, content.audio, content.playlistCovers)
    }

    /** Null if it is not a backup that can be read. */
    suspend fun read(source: Uri): LibraryBackup? = withContext(Dispatchers.IO) { open(source).use(BackupArchive::read) }

    /** Playlists and settings are replaced. Songs that are not in [backup] stay in the library, and no audio is deleted. */
    suspend fun restore(source: Uri, backup: LibraryBackup) {
        withContext(Dispatchers.IO) {
            val audio = repository.libraryContent().tracks.filter { File(it.filePath).exists() }
                .associateTo(HashMap()) { it.id to StoredAudio(it.filePath, it.mimeType) }
            val covers = HashMap<String, String>()
            val playlistCovers = HashMap<String, String>()
            val songs = backup.tracks.associateBy { it.id }
            val playlistCoverNames = backup.playlists.mapNotNullTo(HashSet()) { it.cover }
            val restoredAt = System.currentTimeMillis()
            open(source).use { input ->
                BackupArchive.readFiles(input) { kind, id, extension, content ->
                    if (kind == BackupArchive.Kind.PLAYLIST_COVER) {
                        if (id in playlistCoverNames) playlistCovers[id] = Uri.fromFile(save(content, PlaylistCovers.newFile(coversDirectory))).toString()
                        return@readFiles
                    }
                    val song = songs[id] ?: return@readFiles
                    when (kind) {
                        // With a name of its own: covers are kept in memory by their address.
                        BackupArchive.Kind.COVER ->
                            covers[id] = Uri.fromFile(save(content, File(coversDirectory, "$id-$restoredAt.artwork"))).toString()
                        BackupArchive.Kind.PLAYLIST_COVER -> Unit
                        BackupArchive.Kind.AUDIO -> if (id !in audio) {
                            audio[id] = StoredAudio(save(content, File(musicDirectory, "$id.${extension.ifEmpty { "m4a" }}")).absolutePath, song.mimeType)
                        }
                    }
                }
            }
            repository.restoreLibrary(
                backup.toContent(
                    audioOf = audio::get,
                    coverOf = covers::get,
                    playlistCoverOf = playlistCovers::get,
                    pendingPath = { File(musicDirectory, "pending/$it").absolutePath },
                ),
            )
        }
        apply(backup.settings)
    }

    private fun open(source: Uri): InputStream = checkNotNull(contentResolver.openInputStream(source)) { "Could not open the backup" }

    /** Written apart, so that a file is never left half done. */
    private fun save(content: InputStream, target: File): File {
        target.parentFile?.mkdirs()
        val partial = File(target.path + ".part")
        try {
            partial.outputStream().use(content::copyTo)
            check(partial.renameTo(target)) { "Could not save ${target.name}" }
        } finally {
            partial.delete()
        }
        return target
    }

    private fun importedFile(track: MusicTrack): File? =
        if (YouTubeIds.isVideoId(track.id)) null else File(track.filePath).takeIf { it.exists() }

    private fun customCover(artworkUri: String?): File? =
        artworkUri?.let(Uri::parse)?.takeIf { it.scheme == ContentResolver.SCHEME_FILE }?.path?.let(::File)?.takeIf { it.exists() }

    private fun currentSettings() = BackupSettings(
        libraryTab = librarySettings.defaultTab.value.name,
        lyricsOffsetMs = lyricsSettings.offsetMs.value,
        verseVisible = lyricsSettings.verseVisible.value,
        carLyricsVisible = lyricsSettings.carLyricsVisible.value,
        widget = widgetSettings.appearance.value.let { BackupWidget(it.background, it.primary, it.secondary, it.hideCover, it.coverColors) },
        downloadQuality = downloadSettings.quality.value.name,
        transition = transitionSettings.mode.value.name,
        transitionSeconds = transitionSettings.seconds.value,
    )

    private fun apply(settings: BackupSettings) {
        LibraryTab.entries.firstOrNull { it.name == settings.libraryTab }?.let(librarySettings::setDefaultTab)
        settings.lyricsOffsetMs?.let(lyricsSettings::setOffset)
        settings.verseVisible?.let(lyricsSettings::setVerseVisible)
        settings.carLyricsVisible?.let(lyricsSettings::setCarLyricsVisible)
        AudioQuality.entries.firstOrNull { it.name == settings.downloadQuality }?.let(downloadSettings::setQuality)
        TransitionMode.entries.firstOrNull { it.name == settings.transition }?.let(transitionSettings::setMode)
        settings.transitionSeconds?.let(transitionSettings::setSeconds)
        settings.widget?.let { widgetSettings.setAppearance(WidgetAppearance(it.background, it.primary, it.secondary, it.hideCover, it.coverColors)) }
    }
}
