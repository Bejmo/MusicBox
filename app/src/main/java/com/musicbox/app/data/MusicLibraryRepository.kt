package com.musicbox.app.data

import kotlinx.coroutines.flow.Flow
import java.io.File

class MusicLibraryRepository(private val dao: MusicBoxDao) {
    val tracks: Flow<List<MusicTrack>> = dao.observeTracks()
    val playlists: Flow<List<MusicPlaylist>> = dao.observePlaylists()
    val favorites: Flow<List<MusicTrack>> = dao.observeFavorites()

    suspend fun saveTrack(track: MusicTrack) = dao.saveTrack(track)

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

    suspend fun playlistTrackIds(playlistId: String): List<String> = dao.getPlaylistLinks(playlistId).map { it.trackId }

    suspend fun clearPlaylistContentsForStaging(playlistId: String) = dao.clearPlaylistTracks(playlistId)

    suspend fun stagePlaylistTrack(playlistId: String, trackId: String, position: Int) =
        dao.addTrackToPlaylist(PlaylistTrack(playlistId, trackId, position))

    suspend fun syncPlaylistContents(
        playlistId: String,
        tracks: List<MusicTrack>,
        previousTrackIds: List<String> = emptyList(),
    ) {
        val removedTrackIds = dao.replacePlaylistTracks(
            playlistId,
            tracks.mapIndexed { index, track -> PlaylistTrack(playlistId, track.id, index) },
        )
        (removedTrackIds + (previousTrackIds - tracks.map { it.id }.toSet())).distinct().forEach { trackId ->
            pruneTrackIfUnreferenced(trackId)
        }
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
        val links = dao.getPlaylistLinks(playlistId)
        val existingIds = links.map { it.trackId }.toHashSet()
        var position = (links.maxOfOrNull { it.position } ?: -1) + 1
        tracks.distinctBy { it.id }.filterNot { it.id in existingIds }.forEach { track ->
            dao.addTrackToPlaylist(PlaylistTrack(playlistId, track.id, position++))
        }
    }

    suspend fun removeTracksFromPlaylist(playlistId: String, trackIds: List<String>) {
        if (trackIds.isNotEmpty()) dao.removePlaylistTracks(playlistId, trackIds.distinct())
    }

    suspend fun setFavorite(trackId: String, isFavorite: Boolean) = dao.setFavorite(trackId, isFavorite)

    fun tracksInPlaylist(playlistId: String): Flow<List<MusicTrack>> = dao.observePlaylistTracks(playlistId)

    suspend fun getTrack(trackId: String): MusicTrack? = dao.getTrack(trackId)

    suspend fun playbackQueue(): List<PlaybackQueueEntry> = dao.getPlaybackQueue()

    suspend fun playbackSession(): PlaybackSessionEntity? = dao.getPlaybackSession()

    suspend fun replacePlaybackQueue(entries: List<PlaybackQueueEntry>) {
        dao.replacePlaybackQueue(entries)
    }

    suspend fun savePlaybackSession(session: PlaybackSessionEntity) = dao.savePlaybackSession(session)

    suspend fun sourceTracks(sourceType: String, sourcePlaylistId: String?): List<MusicTrack> = when (sourceType) {
        PlaybackSource.FAVORITES -> dao.getFavoriteTracks()
        PlaybackSource.PLAYLIST -> sourcePlaylistId?.let { id ->
            dao.getPlaylistLinks(id).mapNotNull { dao.getTrack(it.trackId) }
        }.orEmpty()
        PlaybackSource.LIBRARY -> dao.getTracks()
        else -> emptyList()
    }

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String, position: Int) =
        dao.addTrackToPlaylist(PlaylistTrack(playlistId, trackId, position))

    private suspend fun pruneTrackIfUnreferenced(trackId: String) {
        if (!dao.canPruneTrack(trackId)) return
        val orphan = dao.getTrack(trackId) ?: return
        dao.deleteTrack(trackId)
        File(orphan.filePath).delete()
    }
}
