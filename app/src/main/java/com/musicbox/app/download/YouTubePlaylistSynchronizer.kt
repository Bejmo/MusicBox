package com.musicbox.app.download

import android.util.Log
import com.musicbox.app.data.MissingTrack
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistTrack
import com.musicbox.app.data.TrackUpdate
import com.musicbox.app.data.entryId
import com.musicbox.app.lyrics.LyricsService
import com.musicbox.app.spotify.SpotifyLinks
import com.musicbox.app.spotify.SpotifyList
import com.musicbox.app.spotify.SpotifyPlaylistReader
import com.musicbox.app.spotify.SpotifySong
import com.musicbox.app.youtube.DownloadsRefusedException
import com.musicbox.app.youtube.YouTubeArtists
import com.musicbox.app.youtube.YouTubeIds
import com.musicbox.app.youtube.YouTubePlaylistItem
import com.musicbox.app.youtube.YouTubePlaylistService
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/** Outcome of a synchronization. [changed] is false when the playlist was already up to date. */
data class PlaylistSyncResult(
    val playlist: MusicPlaylist,
    val trackCount: Int,
    val changed: Boolean,
    val downloadErrors: Int,
    val metadataErrors: Int,
    /** Songs of Spotify that were not found on YouTube. */
    val notFound: Int,
    /** Songs of Spotify still to be looked for, because Google refused. */
    val notSearched: Int,
    /** Songs of the original playlist that Spotify does not show. */
    val hiddenCount: Int,
)

/**
 * A place of the original playlist.
 *
 * @param item null if it is not known which video it is, which only happens with the songs of Spotify.
 * @param song only in the playlists of Spotify.
 */
class ListedEntry(val item: YouTubePlaylistItem?, val song: SpotifySong? = null)

/** Current content of a playlist and which of its songs are not on the device. */
class PlaylistListing(
    val title: String,
    val entries: List<ListedEntry>,
    /** Stored tracks by video ID, whether or not their file exists. */
    val library: Map<String, MusicTrack?>,
    skippedIds: Set<String>,
    /** Whether the original has songs that could not be read, so those that are not here may still be in it. */
    val isCut: Boolean = false,
    val hiddenCount: Int = 0,
    val notSearched: Int = 0,
) {
    val items: List<YouTubePlaylistItem> = entries.mapNotNull { it.item }.distinctBy { it.videoId }
    val available: List<YouTubePlaylistItem>
    val absent: List<YouTubePlaylistItem>

    /** Songs to download: the absent ones that are not skipped. */
    val missing: List<YouTubePlaylistItem>

    init {
        val (available, absent) = items.partition { library[it.videoId]?.filePath?.let(::File)?.exists() == true }
        this.available = available
        this.absent = absent
        missing = absent.filterNot { it.videoId in skippedIds }
    }
}

/**
 * Mirrors a playlist of YouTube, or a playlist or album of Spotify with the songs found on YouTube, touching only what differs: the stored playlist is never emptied,
 * and metadata is read only for tracks whose listing changed.
 */
class YouTubePlaylistSynchronizer(
    private val playlistService: YouTubePlaylistService,
    private val trackDownloader: TrackDownloader,
    private val repository: MusicLibraryRepository,
    private val network: NetworkMonitor,
    private val lyrics: LyricsService,
    private val artists: YouTubeArtists,
    private val spotify: SpotifyPlaylistReader,
    private val spotifySongs: SpotifySongFinder,
) {
    /** The name of a Spotify playlist or album, without looking for its songs. */
    suspend fun spotifyTitle(sourceUrl: String): String = SpotifyLinks.findList(sourceUrl)?.let { spotify.title(it) }.orEmpty()

    /** Reads the original playlist without changing the stored one. @param onWork progress of the search for the songs of Spotify. */
    suspend fun read(sourceUrl: String, skippedIds: Set<String> = emptySet(), onWork: (String) -> Unit = {}): PlaylistListing {
        SpotifyLinks.findList(sourceUrl)?.let { return readSpotify(it, skippedIds, onWork) }
        val (rawTitle, items) = playlistService.fetchAll(sourceUrl)
        return PlaylistListing(
            title = rawTitle.replace(Regex("(?i)^\\s*(?:album|álbum)\\s*[:·–—-]\\s*"), "").trim(),
            entries = items.map { ListedEntry(it) },
            library = items.associate { it.videoId to repository.getTrack(it.videoId) },
            skippedIds = skippedIds,
        )
    }

    private suspend fun readSpotify(list: SpotifyList, skippedIds: Set<String>, onWork: (String) -> Unit): PlaylistListing {
        val playlist = spotify.read(list)
        val album = playlist.title.takeIf { list.isAlbum }
        val found = spotifySongs.find(playlist.songs, onWork)
        val trackIds = found.trackIds
        return PlaylistListing(
            title = playlist.title,
            // Without duration: the one of the audio counts, and it may differ a little.
            entries = playlist.songs.map { song ->
                ListedEntry(trackIds[song.uri]?.let { YouTubePlaylistItem(it, song.title, song.artist, 0L, album, playlist.year) }, song)
            },
            library = trackIds.values.associateWith { repository.getTrack(it) },
            skippedIds = skippedIds,
            isCut = playlist.isCut,
            notSearched = found.notSearched,
            hiddenCount = ((playlist.totalCount ?: 0) - playlist.listedCount).coerceAtLeast(0),
        )
    }

    /**
     * @param allMetadata reads the metadata of every track again, replacing manual edits, and searches for the lyrics
     *   that are missing.
     * @param skippedIds tracks not to download even if they are missing.
     * @param onListed called as soon as it is known what remains to download.
     * @param onWork progress of the slow part; not called when there is nothing to fetch.
     */
    suspend fun sync(
        sourceUrl: String,
        allMetadata: Boolean = false,
        skippedIds: Set<String> = emptySet(),
        onWork: (String) -> Unit = {},
        onListed: (PlaylistListing) -> Unit = {},
        onTrackStatus: (videoId: String, status: String) -> Unit = { _, _ -> },
        onTrackProgress: (videoId: String, downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit = { _, _, _ -> },
        onTrackCompleted: (videoId: String) -> Unit = {},
        onTrackFailed: (videoId: String, error: Exception) -> Unit = { _, _ -> },
        onPlaylistReady: (MusicPlaylist) -> Unit = {},
    ): PlaylistSyncResult {
        val listing = read(sourceUrl, skippedIds, onWork)
        val title = listing.title
        val items = listing.items
        val playlistSourceId = SpotifyLinks.findList(sourceUrl)?.sourceId
            ?: YouTubeIds.extractPlaylistId(sourceUrl)
            ?: error("No se pudo identificar la playlist")
        val previous = repository.playlistBySourceId(playlistSourceId)
        val playlist = repository.savePlaylist(
            previous?.copy(name = title, sourceUrl = sourceUrl)
                ?: MusicPlaylist(
                    id = repository.newSyncedPlaylistId(playlistSourceId),
                    name = title,
                    sourcePlaylistId = playlistSourceId,
                    sourceUrl = sourceUrl,
                ),
        )
        onPlaylistReady(playlist)

        fun gap(song: SpotifySong) =
            MissingTrack("missing:${playlist.id}:${song.uri}", playlist.id, song.title, song.artist, song.durationMs, 0, sourceId = song.uri)
        val storedEntries = repository.playlistEntries(playlist.id)
        val stored = storedEntries.filterIsInstance<PlaylistTrack>().associateBy { it.trackId }
        val listedIds = items.map { it.videoId } + listing.entries.mapNotNull { entry -> entry.song?.let { gap(it).id } }
        // They go last, as they are not known to have left the original.
        val unseen = if (listing.isCut) storedEntries.filterNot { it.entryId in listedIds.toSet() } else emptyList()
        val diff = PlaylistDiff.between(stored.values - unseen.filterIsInstance<PlaylistTrack>().toSet(), items)
        val available = listing.available
        val missing = listing.missing
        onListed(listing)

        val changedIds = diff.changed.toSet()
        val stale = available.filter { YouTubeIds.isVideoId(it.videoId) && (allMetadata || it.videoId in changedIds) }
        val updates = fetchUpdates(stale, resetArtwork = allMetadata) { done ->
            onWork("Actualizando metadatos $done de ${stale.size}…")
        }
        val updatedIds = updates.map { it.trackId }.toSet()
        val metadataErrors = stale.size - updates.size
        // Tracks that already were in the library take the album name of an album playlist.
        val albumUpdates = available.filter { it.videoId !in stored && it.videoId !in updatedIds }
            .mapNotNull { item ->
                item.album?.takeIf { listing.library[item.videoId]?.album.isNullOrBlank() }
                    ?.let { TrackUpdate(item.videoId, album = it) }
            }

        // Tracks whose new data is still to be read keep the previous reference, to retry them later.
        val pending = (stale.map { it.videoId } - updatedIds + listing.absent.map { it.videoId }).toMutableSet()
        // A stored track stays in place while its file is downloaded again.
        val linked = (available.map { it.videoId } + stored.keys).toMutableSet()
        suspend fun applyStep(changes: List<TrackUpdate> = emptyList()) {
            val entries = listing.entries.mapNotNull { entry ->
                val item = entry.item?.takeIf { it.videoId in linked } ?: return@mapNotNull entry.song?.let(::gap)
                stored[item.videoId]?.takeIf { item.videoId in pending && it.listingTitle != null }
                    ?: PlaylistTrack(playlist.id, item.videoId, 0, item.title, item.artist, item.durationMs)
            }
            check(repository.applyPlaylistSync(playlist.id, entries + unseen, changes)) { "La playlist se quitó de MusicBox" }
        }
        applyStep(updates + albumUpdates)
        if (allMetadata) {
            fetchLyrics(available.map { it.videoId }, onWork)
        }

        var downloadErrors = 0
        missing.forEachIndexed { index, item ->
            val song = listing.entries.firstOrNull { it.item?.videoId == item.videoId }?.song
            if (song != null && repository.songMatches(listOf(song.uri))[song.uri] != item.videoId) {
                // The user chose another one for its place meanwhile.
                onTrackCompleted(item.videoId)
                return@forEachIndexed
            }
            onWork("Descargando canción ${index + 1} de ${missing.size}: ${item.title}")
            val track = try {
                downloadWhenOnline(item, onTrackStatus, onTrackProgress)
            } catch (error: CancellationException) {
                throw error
            } catch (error: DownloadsRefusedException) {
                // The rest would fail too.
                throw error
            } catch (error: Exception) {
                downloadErrors++
                onTrackFailed(item.videoId, error)
                return@forEachIndexed
            }
            repository.saveDownloaded(track)
            linked += track.id
            pending -= track.id
            applyStep()
            onTrackStatus(track.id, "Buscando letra…")
            lyrics.fetchIfMissing(track.id)
            onTrackCompleted(item.videoId)
        }

        val current = repository.playlistBySourceId(playlistSourceId) ?: error("La playlist se quitó de MusicBox")
        val syncedPlaylist = repository.savePlaylist(current.copy(lastSyncedAt = System.currentTimeMillis()))
        return PlaylistSyncResult(
            playlist = syncedPlaylist,
            trackCount = linked.count { id -> items.any { it.videoId == id } } + unseen.count { it is PlaylistTrack },
            changed = diff.hasChanges || missing.isNotEmpty() || stale.isNotEmpty() || previous?.name != title,
            downloadErrors = downloadErrors,
            metadataErrors = metadataErrors,
            notFound = (listing.entries.count { it.item == null } - listing.notSearched).coerceAtLeast(0),
            notSearched = listing.notSearched,
            hiddenCount = listing.hiddenCount,
        )
    }

    /** Gives up after several failures in a row: the service is down or there is no connection. */
    private suspend fun fetchLyrics(trackIds: List<String>, onProgress: (String) -> Unit) {
        val missing = trackIds.filter { lyrics.isMissing(it) }
        var failures = 0
        missing.forEachIndexed { index, trackId ->
            if (failures == MAX_LYRICS_FAILURES) return
            onProgress("Buscando letras ${index + 1} de ${missing.size}…")
            failures = if (lyrics.fetchIfMissing(trackId, force = true)) 0 else failures + 1
        }
    }

    /** Reads several videos at once. The ones that fail are left out. */
    private suspend fun fetchUpdates(
        items: List<YouTubePlaylistItem>,
        resetArtwork: Boolean,
        onFetched: (done: Int) -> Unit,
    ): List<TrackUpdate> = coroutineScope {
        val permits = Semaphore(METADATA_CONCURRENCY)
        var done = 0
        items.map { item ->
            async {
                permits.withPermit {
                    try {
                        val remote = playlistService.fetchMetadata(item.videoId)
                        TrackUpdate(
                            trackId = item.videoId,
                            title = remote.title,
                            artist = remote.artist,
                            album = item.album ?: remote.album,
                            durationMs = remote.durationMs.takeIf { it > 0L },
                            year = remote.year ?: item.year,
                            // A custom cover is only replaced when the user asks for all the metadata.
                            artworkUri = YouTubeIds.thumbnailUrl(item.videoId).takeIf { resetArtwork },
                        )
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        Log.w("YouTubePlaylistSync", "No se pudieron actualizar los datos de ${item.videoId}", error)
                        null
                    } finally {
                        onFetched(++done)
                    }
                }
            }
        }.awaitAll().filterNotNull()
    }

    /** Losing the connection pauses the queue at this track; only failures while online are the track's own. */
    private suspend fun downloadWhenOnline(
        item: YouTubePlaylistItem,
        onTrackStatus: (videoId: String, status: String) -> Unit,
        onTrackProgress: (videoId: String, downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit,
    ): MusicTrack {
        while (true) {
            if (!network.isOnline()) {
                onTrackStatus(item.videoId, "Esperando conexión…")
                network.awaitOnline()
            }
            try {
                return download(item, onTrackStatus, onTrackProgress)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (network.isOnline()) throw error
            }
        }
    }

    private suspend fun download(
        item: YouTubePlaylistItem,
        onTrackStatus: (videoId: String, status: String) -> Unit,
        onTrackProgress: (videoId: String, downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit,
    ): MusicTrack {
        onTrackStatus(item.videoId, "Preparando audio…")
        val (resolved, file) = trackDownloader.download(
            input = item.videoId,
            onResolved = { onTrackStatus(item.videoId, "Descargando…") },
            onRetry = { onTrackStatus(item.videoId, "Renovando acceso…") },
            onProgress = onTrackProgress,
        )
        // Read after downloading: the favorite mark may have changed meanwhile.
        val existing = repository.getTrack(item.videoId)
        return MusicTrack(
            id = item.videoId,
            title = resolved.title,
            artist = artists.find(item.videoId) ?: resolved.artist,
            album = item.album ?: resolved.album.orEmpty(),
            durationMs = item.durationMs.takeIf { it > 0L } ?: resolved.durationMs,
            filePath = file.absolutePath,
            artworkUri = YouTubeIds.thumbnailUrl(item.videoId),
            mimeType = resolved.mimeType,
            addedAt = existing?.addedAt ?: System.currentTimeMillis(),
            year = resolved.year ?: item.year,
            isFavorite = existing?.isFavorite ?: false,
        )
    }

    private companion object {
        const val METADATA_CONCURRENCY = 4
        const val MAX_LYRICS_FAILURES = 3
    }
}
