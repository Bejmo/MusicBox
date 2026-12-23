package com.musicbox.app.download

import com.musicbox.app.youtube.YouTubeIds
import com.musicbox.app.youtube.YouTubePlaylistService
import android.util.Log
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

class YouTubePlaylistSynchronizer(
    private val playlistService: YouTubePlaylistService,
    private val trackDownloader: TrackDownloader,
    private val repository: MusicLibraryRepository,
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
        val playlistSourceId = YouTubeIds.extractPlaylistId(sourceUrl)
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

        var notUpdated = 0
        items.forEachIndexed { index, item ->
            onProgress("Sincronizando canción ${index + 1} de ${items.size}: ${item.title}")
            val existing = repository.getTrack(item.videoId)
            val availableFile = existing?.filePath?.let(::File)?.takeIf { it.exists() }
            val track = if (existing != null && availableFile != null) {
                // YouTube manda: se sustituye todo lo que describe el vídeo.
                try {
                    val remote = playlistService.fetchMetadata(item.videoId)
                    existing.copy(
                        title = remote.title,
                        artist = remote.artist,
                        album = item.album ?: remote.album.orEmpty(),
                        durationMs = remote.durationMs.takeIf { it > 0L } ?: existing.durationMs,
                        artworkUri = YouTubeIds.thumbnailUrl(item.videoId),
                        year = remote.year ?: item.year,
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    // Si no se puede leer, se conserva lo guardado y la sincronización sigue.
                    Log.w("YouTubePlaylistSync", "No se pudieron actualizar los datos de ${item.videoId}", error)
                    notUpdated++
                    existing
                }
            } else {
                try {
                    onTrackStatus(item.videoId, "Preparando audio…")
                    val (resolved, file) = trackDownloader.download(
                        input = item.videoId,
                        onResolved = { onTrackStatus(item.videoId, "Descargando…") },
                        onRetry = {
                            onProgress("Renovando la atestación para ${item.title}…")
                            onTrackStatus(item.videoId, "Renovando acceso…")
                        },
                        onProgress = onTrackProgress,
                    )
                    MusicTrack(
                        id = item.videoId,
                        title = resolved.title,
                        artist = resolved.artist,
                        album = item.album ?: resolved.album.orEmpty(),
                        durationMs = item.durationMs.takeIf { it > 0L } ?: resolved.durationMs,
                        filePath = file.absolutePath,
                        artworkUri = YouTubeIds.thumbnailUrl(item.videoId),
                        mimeType = resolved.mimeType,
                        addedAt = existing?.addedAt ?: System.currentTimeMillis(),
                        year = resolved.year ?: item.year,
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
        val warning = if (notUpdated > 0) " ($notUpdated sin actualizar sus datos)" else ""
        onProgress("Playlist sincronizada: ${resolvedTracks.size} canciones$warning")
        return syncedPlaylist
    }
}
