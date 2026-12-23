package com.musicbox.app.download

import android.util.Log
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

class YouTubePlaylistSynchronizer(
    private val playlistService: YouTubePlaylistService,
    private val audioResolver: YouTubeAudioResolver,
    private val audioDownloader: DirectAudioDownloader,
    private val repository: MusicLibraryRepository,
    private val musicDirectory: File,
) {
    suspend fun sync(
        sourceUrl: String,
        onProgress: (String) -> Unit,
        onTrackQueued: (videoId: String, title: String, artist: String) -> Unit = { _, _, _ -> },
        onTrackStatus: (videoId: String, status: String) -> Unit = { _, _ -> },
        onTrackProgress: (videoId: String, downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit = { _, _, _ -> },
        onTrackCompleted: (videoId: String) -> Unit = {},
        onTrackFailed: (videoId: String, message: String) -> Unit = { _, _ -> },
        onPlaylistReady: (MusicPlaylist) -> Unit = {},
    ): MusicPlaylist {
        onProgress("Leyendo playlist de YouTube…")
        val (rawTitle, items) = playlistService.fetchAll(sourceUrl)
        val title = rawTitle.replace(Regex("(?i)^\\s*(?:album|álbum)\\s*[:·–—-]\\s*"), "").trim()
        val playlistSourceId = playlistService.extractPlaylistId(sourceUrl)
            ?: error("No se pudo identificar la playlist")
        val previous = repository.playlistBySourceId(playlistSourceId)
        val playlist = repository.savePlaylist(
            previous?.copy(name = title, sourceUrl = sourceUrl)
                ?: MusicPlaylist(
                    id = "youtube:$playlistSourceId",
                    name = title,
                    sourcePlaylistId = playlistSourceId,
                    sourceUrl = sourceUrl,
                ),
        )
        val previousTrackIds = repository.playlistTrackIds(playlist.id)
        repository.clearPlaylistContentsForStaging(playlist.id)
        onPlaylistReady(playlist)
        val resolvedTracks = ArrayList<MusicTrack>(items.size)

        // Publish the full pending list immediately so the Downloads screen can show what remains.
        items.forEach { item ->
            val existing = repository.getTrack(item.videoId)
            val fileAvailable = existing?.filePath?.let(::File)?.exists() == true
            if (!fileAvailable) onTrackQueued(item.videoId, item.title, item.artist)
        }

        items.forEachIndexed { index, item ->
            onProgress("Sincronizando canción ${index + 1} de ${items.size}: ${item.title}")
            val existing = repository.getTrack(item.videoId)
            val availableFile = existing?.filePath?.let(::File)?.takeIf { it.exists() }
            val track = if (existing != null && availableFile != null) {
                var album = item.album ?: existing.album
                var albumChecked = existing.albumChecked
                if (album.isBlank() && !albumChecked) {
                    onProgress("Buscando el álbum de ${item.title}…")
                    try {
                        album = audioResolver.resolve(item.videoId).album.orEmpty()
                        albumChecked = true
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        // Sin álbum no se interrumpe la sincronización; se reintenta en la siguiente.
                        Log.w("YouTubePlaylistSync", "No se pudo consultar el álbum de ${item.videoId}", error)
                    }
                }
                existing.copy(
                    title = item.title,
                    artist = item.artist,
                    album = album,
                    albumChecked = albumChecked,
                    durationMs = item.durationMs.takeIf { it > 0L } ?: existing.durationMs,
                    artworkUri = existing.artworkUri ?: "https://i.ytimg.com/vi/${item.videoId}/hqdefault.jpg",
                    year = item.year ?: existing.year,
                )
            } else {
                try {
                    onTrackStatus(item.videoId, "Preparando audio…")
                    var resolved = audioResolver.resolve(item.videoId)
                    val file = try {
                        onTrackStatus(item.videoId, "Descargando…")
                        audioDownloader.download(resolved, musicDirectory) { downloaded, total ->
                            onTrackProgress(item.videoId, downloaded, total)
                        }
                    } catch (error: Exception) {
                        if (error.message?.contains("YouTube no confirmó la atestación del stream") != true) throw error
                        onProgress("Renovando la atestación para ${item.title}…")
                        onTrackStatus(item.videoId, "Renovando acceso…")
                        resolved = audioResolver.resolve(item.videoId, freshAttestation = true)
                        audioDownloader.download(resolved, musicDirectory) { downloaded, total ->
                            onTrackProgress(item.videoId, downloaded, total)
                        }
                    }
                    MusicTrack(
                        id = item.videoId,
                        title = item.title.ifBlank { resolved.title },
                        artist = item.artist.ifBlank { resolved.artist },
                        album = item.album ?: resolved.album ?: existing?.album.orEmpty(),
                        albumChecked = true,
                        durationMs = item.durationMs.takeIf { it > 0L } ?: resolved.durationMs,
                        filePath = file.absolutePath,
                        artworkUri = "https://i.ytimg.com/vi/${item.videoId}/hqdefault.jpg",
                        mimeType = resolved.mimeType,
                        addedAt = existing?.addedAt ?: System.currentTimeMillis(),
                        year = item.year ?: resolved.year ?: existing?.year,
                        isFavorite = existing?.isFavorite ?: false,
                    )
                } catch (error: Exception) {
                    onTrackFailed(item.videoId, error.message ?: "No se pudo descargar")
                    throw error
                }
            }
            repository.saveTrack(track)
            resolvedTracks += track
            repository.stagePlaylistTrack(playlist.id, track.id, resolvedTracks.lastIndex)
            onTrackCompleted(item.videoId)
        }

        val syncedPlaylist = repository.savePlaylist(playlist.copy(lastSyncedAt = System.currentTimeMillis()))
        repository.syncPlaylistContents(syncedPlaylist.id, resolvedTracks, previousTrackIds)
        onPlaylistReady(syncedPlaylist)
        onProgress("Playlist sincronizada: ${resolvedTracks.size} canciones")
        return syncedPlaylist
    }
}
