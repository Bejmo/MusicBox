package com.musicbox.app.data

import com.musicbox.app.spotify.SpotifyLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.UUID

class MusicLibraryRepository(private val dao: MusicBoxDao, private val orphans: OrphanTracks) {
    /** What is played without being in the library. */
    val streamed = StreamedTracks()

    val tracks: Flow<List<MusicTrack>> = dao.observeTracks()
    val playlists: Flow<List<MusicPlaylist>> = dao.observePlaylists()
    val favorites: Flow<List<MusicTrack>> = dao.observeFavorites()

    /** Emits when the content or order of any playlist changes. */
    val allPlaylistLinks: Flow<List<PlaylistTrack>> = dao.observeAllPlaylistLinks()

    /** The last songs listened to, the latest first. */
    val played: Flow<List<MusicTrack>> = dao.observePlayed(PLAYED_LIMIT)

    suspend fun recordPlay(trackId: String) = dao.recordPlay(trackId, System.currentTimeMillis())

    suspend fun saveTrack(track: MusicTrack) {
        orphans.remove(track.id)
        dao.saveTrack(track)
        streamed.takeLyrics(track.id)?.let { dao.saveLyrics(it) }
    }

    /** Saves a song just downloaded. One that was only waiting for its audio, from a backup, keeps the data it has. */
    suspend fun saveDownloaded(track: MusicTrack) {
        val stored = dao.getTrack(track.id)
        val waiting = stored != null && withContext(Dispatchers.IO) { !File(stored.filePath).exists() }
        saveTrack(if (waiting) stored.copy(filePath = track.filePath, mimeType = track.mimeType) else track)
    }

    /** Sets the audio of a song that waited for it. Returns false if it was deleted meanwhile. */
    suspend fun setAudio(trackId: String, file: File, mimeType: String): Boolean = dao.setAudio(trackId, file.absolutePath, mimeType) > 0

    /** The songs from YouTube whose audio is not on the device. */
    val withoutAudio: Flow<List<MusicTrack>> = tracks.map { all -> all.filter { it.playsFromYouTube } }.flowOn(Dispatchers.IO)

    suspend fun libraryContent(): LibraryContent = dao.libraryContent()

    suspend fun restoreLibrary(content: LibraryContent) {
        content.tracks.forEach { orphans.remove(it.id) }
        val covers = dao.playlistsInOrder().mapNotNull { it.artworkUri }
        dao.restoreLibrary(content)
        covers.forEach { deleteCover(it) }
    }

    /** Does nothing if the track was deleted meanwhile. */
    suspend fun updateTrack(update: TrackUpdate) = dao.updateTrack(update)

    suspend fun deleteTracks(trackIds: List<String>) {
        val uniqueIds = trackIds.distinct()
        val paths = uniqueIds.mapNotNull { dao.getTrack(it)?.filePath }
        if (uniqueIds.isNotEmpty()) dao.deleteTracks(uniqueIds)
        paths.forEach { path -> File(path).delete() }
    }

    /** The cover of one that exists only changes with [setPlaylistCover]. */
    suspend fun savePlaylist(playlist: MusicPlaylist): MusicPlaylist {
        val existing = dao.getPlaylist(playlist.id)
        val ordered = if (existing == null) {
            playlist.copy(sortOrder = dao.maxPlaylistOrder() + 1)
        } else {
            playlist.copy(sortOrder = existing.sortOrder, artworkUri = existing.artworkUri)
        }
        dao.savePlaylist(ordered)
        return ordered
    }

    /** Null goes back to the cover of its songs. */
    suspend fun setPlaylistCover(playlistId: String, artworkUri: String?) {
        val previous = dao.getPlaylist(playlistId)?.artworkUri
        // The playlist may have been deleted meanwhile.
        val saved = dao.setPlaylistArtwork(playlistId, artworkUri) > 0
        deleteCover(if (saved) previous else artworkUri)
    }

    private suspend fun deleteCover(artworkUri: String?) {
        if (artworkUri != null) withContext(Dispatchers.IO) { File(URI(artworkUri)).delete() }
    }

    suspend fun deletePlaylistAndPruneOrphans(playlistId: String) {
        val cover = dao.getPlaylist(playlistId)?.artworkUri
        dao.deletePlaylistAndGetTrackIds(playlistId).forEach { trackId ->
            pruneTrackIfUnreferenced(trackId)
        }
        deleteCover(cover)
    }

    suspend fun playlistBySourceId(sourcePlaylistId: String): MusicPlaylist? = dao.getPlaylistBySourceId(sourcePlaylistId)

    /** ID for a playlist that starts to be synchronized. One that was turned into a local playlist keeps the usual one. */
    suspend fun newSyncedPlaylistId(sourcePlaylistId: String): String {
        val id = if (SpotifyLinks.isSourceId(sourcePlaylistId)) sourcePlaylistId else "youtube:$sourcePlaylistId"
        return if (dao.getPlaylist(id) == null) id else "$id:${UUID.randomUUID()}"
    }

    /** Turns a synchronized playlist into a local one, with the songs it has. */
    suspend fun unlinkPlaylist(playlistId: String) = dao.unlinkPlaylist(playlistId)

    suspend fun playlistEntries(playlistId: String): List<PlaylistEntry> = dao.getPlaylistEntries(playlistId)

    /** Track or video IDs by the ID of the song in the other service. */
    suspend fun songMatches(sourceIds: List<String>): Map<String, String> = dao.getSongMatches(sourceIds).associate { it.sourceId to it.trackId }

    /** Those already known stay as they are. */
    suspend fun addSongMatches(matches: List<SongMatch>) = dao.addSongMatches(matches)

    suspend fun forgetSongMatches(sourceIds: List<String>) = dao.deleteSongMatches(sourceIds)

    /**
     * Sets the content of a synchronized playlist and prunes what left it. Returns false if the
     * playlist was removed meanwhile.
     */
    suspend fun applyPlaylistSync(
        playlistId: String,
        entries: List<PlaylistEntry>,
        updates: List<TrackUpdate> = emptyList(),
    ): Boolean {
        val removed = dao.applyPlaylistSync(playlistId, entries, updates)
        (removed ?: entries.filterIsInstance<PlaylistTrack>().map { it.trackId }).forEach { trackId -> pruneTrackIfUnreferenced(trackId) }
        return removed != null
    }

    /** Moves a song, or one that is missing. */
    suspend fun movePlaylistEntry(playlistId: String, entryId: String, offset: Int) =
        dao.changePlaylistEntries(playlistId) { moveEntry(it, entryId, offset) }

    /** Saves a new local playlist with its songs and the missing ones, in order. */
    suspend fun importPlaylist(playlist: MusicPlaylist, entries: List<PlaylistEntry>) {
        entries.forEach { if (it is PlaylistTrack) orphans.remove(it.trackId) }
        savePlaylist(playlist)
        dao.changePlaylistEntries(playlist.id) { entries.numbered() }
    }

    fun gapsInPlaylist(playlistId: String): Flow<List<PlaylistGap>> = dao.observeGaps(playlistId)

    /** The song takes the place of the missing one when it is added to the playlist. */
    suspend fun chooseForMissing(missing: MissingTrack, trackId: String) = dao.chooseForMissing(missing, trackId)

    suspend fun movePlaylist(playlistId: String, offset: Int) {
        val ordered = dao.playlistsInOrder().toMutableList()
        val from = ordered.indexOfFirst { it.id == playlistId }
        val to = from + offset
        if (from < 0 || to !in ordered.indices) return
        val moved = ordered.removeAt(from)
        ordered.add(to, moved)
        ordered.forEachIndexed { index, playlist -> dao.updatePlaylistOrder(playlist.id, index) }
    }

    suspend fun addTracksToPlaylist(playlistId: String, tracks: List<MusicTrack>) {
        // It may have been deleted while a song for it was downloading.
        if (dao.getPlaylist(playlistId) == null) return
        tracks.forEach { orphans.remove(it.id) }
        dao.addTracksToPlaylist(playlistId, tracks.map { it.id })
    }

    /**
     * Removes songs or missing ones. Returns the content as it was, so the removal can be undone. Tracks are never
     * pruned here.
     */
    suspend fun removeFromPlaylist(playlistId: String, entryIds: Set<String>): List<PlaylistEntry> =
        dao.removePlaylistEntries(playlistId, entryIds.toList())

    /** Puts what was removed back at its former places. Tracks deleted meanwhile stay out. */
    suspend fun restoreToPlaylist(playlistId: String, before: List<PlaylistEntry>, entryIds: Set<String>) {
        if (dao.getPlaylist(playlistId) == null) return
        val available = before.filter { it.entryId in entryIds && (it is MissingTrack || dao.getTrack(it.entryId) != null) }
            .mapTo(HashSet()) { it.entryId }
        dao.changePlaylistEntries(playlistId) { current ->
            restoreRemoved(current, before, available, PlaylistEntry::entryId).numbered()
        }
    }

    suspend fun setFavorite(trackId: String, isFavorite: Boolean) {
        if (isFavorite) orphans.remove(trackId)
        dao.setFavorite(trackId, isFavorite)
    }

    fun tracksInPlaylist(playlistId: String): Flow<List<MusicTrack>> = dao.observePlaylistTracks(playlistId)

    suspend fun getTrack(trackId: String): MusicTrack? = dao.getTrack(trackId)

    /** Also finds those that are played without being in the library. */
    suspend fun findTrack(trackId: String): MusicTrack? = dao.getTrack(trackId) ?: streamed[trackId]

    fun observeLyrics(trackId: String): Flow<TrackLyrics?> =
        combine(dao.observeLyrics(trackId), streamed.observeLyrics(trackId)) { saved, temporary -> saved ?: temporary }

    suspend fun lyrics(trackId: String): TrackLyrics? = dao.getLyrics(trackId) ?: streamed.lyrics(trackId)

    suspend fun saveLyrics(lyrics: TrackLyrics) {
        if (streamed[lyrics.trackId] != null && dao.getTrack(lyrics.trackId) == null) streamed.saveLyrics(lyrics) else dao.saveLyrics(lyrics)
    }

    suspend fun shiftLyrics(trackId: String, deltaMs: Long, defaultMs: Long) {
        streamed.changeLyrics(trackId) { it.copy(offsetMs = (it.offsetMs ?: defaultMs) + deltaMs) }
        dao.shiftLyrics(trackId, deltaMs, defaultMs)
    }

    suspend fun resetLyricsOffset(trackId: String) {
        streamed.changeLyrics(trackId) { it.copy(offsetMs = null) }
        dao.resetLyricsOffset(trackId)
    }

    suspend fun playbackQueue(): List<PlaybackQueueEntry> = dao.getPlaybackQueue()

    suspend fun playbackSession(): PlaybackSessionEntity? = dao.getPlaybackSession()

    suspend fun replacePlaybackQueue(entries: List<PlaybackQueueEntry>) {
        dao.replacePlaybackQueue(entries)
    }

    suspend fun savePlaybackSession(session: PlaybackSessionEntity) = dao.savePlaybackSession(session)

    suspend fun sourceTracks(sourceType: String, sourcePlaylistId: String?): List<MusicTrack> = when (sourceType) {
        PlaybackSource.FAVORITES -> dao.getFavoriteTracks()
        PlaybackSource.PLAYLIST -> sourcePlaylistId?.let { dao.getPlaylistTracks(it) }.orEmpty()
        PlaybackSource.LIBRARY -> dao.getTracks()
        PlaybackSource.ARTIST -> collectionTracks(CollectionKind.ARTIST, sourcePlaylistId)
        PlaybackSource.ALBUM -> collectionTracks(CollectionKind.ALBUM, sourcePlaylistId)
        PlaybackSource.YEAR -> collectionTracks(CollectionKind.YEAR, sourcePlaylistId)
        PlaybackSource.YOUTUBE -> streamedPlaylist(sourcePlaylistId)
        else -> emptyList()
    }

    /** With the saved copy of the songs that were downloaded meanwhile. */
    private suspend fun streamedPlaylist(id: String?): List<MusicTrack> {
        val content = streamed.playlist(id).ifEmpty { return emptyList() }
        val saved = dao.getTracks().associateBy { it.id }
        return content.map { saved[it.id] ?: it }
    }

    private suspend fun collectionTracks(kind: CollectionKind, name: String?): List<MusicTrack> =
        name?.let { TrackCollections.tracks(kind, it, dao.getTracks()) }.orEmpty()

    /** Whether the track goes away as soon as the player lets it go. */
    fun isOrphan(trackId: String): Boolean = trackId in orphans.ids

    /** Deletes the orphans that are neither in [inPlayer] nor in the saved playback. */
    suspend fun pruneReleasedTracks(inPlayer: Set<String>) {
        (orphans.ids - inPlayer).forEach { trackId -> pruneTrackIfUnreferenced(trackId) }
    }

    private suspend fun pruneTrackIfUnreferenced(trackId: String) {
        val track = dao.getTrack(trackId)
        if (track != null && !dao.isTrackKept(trackId)) {
            if (dao.isTrackInPlayer(trackId)) {
                orphans.add(trackId)
                return
            }
            dao.deleteTrack(trackId)
            File(track.filePath).delete()
        }
        orphans.remove(trackId)
    }

    private companion object {
        const val PLAYED_LIMIT = 15
    }
}
