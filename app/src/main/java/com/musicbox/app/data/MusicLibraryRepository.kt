package com.musicbox.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.io.File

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

    /** Does nothing if the track was deleted meanwhile. */
    suspend fun updateTrack(update: TrackUpdate) = dao.updateTrack(update)

    suspend fun deleteTracks(trackIds: List<String>) {
        val uniqueIds = trackIds.distinct()
        val paths = uniqueIds.mapNotNull { dao.getTrack(it)?.filePath }
        if (uniqueIds.isNotEmpty()) dao.deleteTracks(uniqueIds)
        paths.forEach { path -> File(path).delete() }
    }

    suspend fun savePlaylist(playlist: MusicPlaylist): MusicPlaylist {
        val existing = dao.getPlaylist(playlist.id)
        val ordered = if (existing == null) {
            playlist.copy(sortOrder = dao.maxPlaylistOrder() + 1)
        } else {
            playlist.copy(sortOrder = existing.sortOrder)
        }
        dao.savePlaylist(ordered)
        return ordered
    }

    suspend fun deletePlaylistAndPruneOrphans(playlistId: String) {
        dao.deletePlaylistAndGetTrackIds(playlistId).forEach { trackId ->
            pruneTrackIfUnreferenced(trackId)
        }
    }

    suspend fun playlistBySourceId(sourcePlaylistId: String): MusicPlaylist? = dao.getPlaylistBySourceId(sourcePlaylistId)

    suspend fun playlistLinks(playlistId: String): List<PlaylistTrack> = dao.getPlaylistLinks(playlistId)

    /**
     * Sets the content of a synchronized playlist and prunes what left it. Returns false if the
     * playlist was removed meanwhile.
     */
    suspend fun applyPlaylistSync(
        playlistId: String,
        links: List<PlaylistTrack>,
        updates: List<TrackUpdate> = emptyList(),
    ): Boolean {
        val removed = dao.applyPlaylistSync(playlistId, links, updates)
        (removed ?: links.map { it.trackId }).forEach { trackId -> pruneTrackIfUnreferenced(trackId) }
        return removed != null
    }

    suspend fun movePlaylistTrack(playlistId: String, trackId: String, offset: Int) {
        val links = dao.getPlaylistLinks(playlistId).toMutableList()
        val from = links.indexOfFirst { it.trackId == trackId }
        val to = from + offset
        if (from < 0 || to !in links.indices) return
        val moved = links.removeAt(from)
        links.add(to, moved)
        dao.replacePlaylistTracks(playlistId, links.mapIndexed { index, link -> link.copy(position = index) })
    }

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
        val links = dao.getPlaylistLinks(playlistId)
        val existingIds = links.map { it.trackId }.toHashSet()
        var position = (links.maxOfOrNull { it.position } ?: -1) + 1
        tracks.distinctBy { it.id }.filterNot { it.id in existingIds }.forEach { track ->
            dao.addTrackToPlaylist(PlaylistTrack(playlistId, track.id, position++))
        }
    }

    /** Returns the links as they were, so the removal can be undone. Tracks are never pruned here. */
    suspend fun removeTracksFromPlaylist(playlistId: String, trackIds: List<String>): List<PlaylistTrack> {
        val before = dao.getPlaylistLinks(playlistId)
        if (trackIds.isNotEmpty()) dao.removePlaylistTracks(playlistId, trackIds.distinct())
        return before
    }

    /** Links removed tracks again at their former places. Tracks deleted meanwhile stay out. */
    suspend fun restorePlaylistTracks(playlistId: String, before: List<PlaylistTrack>, trackIds: Set<String>) {
        if (dao.getPlaylist(playlistId) == null) return
        val existing = trackIds.filterTo(HashSet()) { dao.getTrack(it) != null }
        val links = restoreRemoved(dao.getPlaylistLinks(playlistId), before, existing, PlaylistTrack::trackId)
        dao.replacePlaylistTracks(playlistId, links.mapIndexed { index, link -> link.copy(position = index) })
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
