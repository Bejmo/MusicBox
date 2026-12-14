package com.musicbox.app.data

import kotlinx.coroutines.flow.Flow
import java.io.File

class MusicLibraryRepository(private val dao: MusicBoxDao) {
    val tracks: Flow<List<MusicTrack>> = dao.observeTracks()
    val playlists: Flow<List<MusicPlaylist>> = dao.observePlaylists()
    val favorites: Flow<List<MusicTrack>> = dao.observeFavorites()

    suspend fun saveTrack(track: MusicTrack) = dao.saveTrack(track)

    suspend fun savePlaylist(playlist: MusicPlaylist) = dao.savePlaylist(playlist)

    suspend fun playlistBySourceId(sourcePlaylistId: String): MusicPlaylist? = dao.getPlaylistBySourceId(sourcePlaylistId)

    suspend fun syncPlaylistContents(playlistId: String, tracks: List<MusicTrack>) {
        val removedTrackIds = dao.replacePlaylistTracks(
            playlistId,
            tracks.mapIndexed { index, track -> PlaylistTrack(playlistId, track.id, index) },
        )
        removedTrackIds.forEach { trackId ->
            if (dao.canPruneTrack(trackId)) {
                val staleTrack = dao.getTrack(trackId)
                dao.deleteTrack(trackId)
                staleTrack?.let { File(it.filePath).delete() }
            }
        }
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
        else -> dao.getTracks()
    }

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String, position: Int) =
        dao.addTrackToPlaylist(PlaylistTrack(playlistId, trackId, position))
}
