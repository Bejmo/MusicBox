package com.musicbox.app.data

import kotlinx.coroutines.flow.Flow

class MusicLibraryRepository(private val dao: MusicBoxDao) {
    val tracks: Flow<List<MusicTrack>> = dao.observeTracks()
    val playlists: Flow<List<MusicPlaylist>> = dao.observePlaylists()
    val favorites: Flow<List<MusicTrack>> = dao.observeFavorites()

    suspend fun saveTrack(track: MusicTrack) = dao.saveTrack(track)

    suspend fun savePlaylist(playlist: MusicPlaylist) = dao.savePlaylist(playlist)

    suspend fun setFavorite(trackId: String, isFavorite: Boolean) = dao.setFavorite(trackId, isFavorite)

    fun tracksInPlaylist(playlistId: String): Flow<List<MusicTrack>> = dao.observePlaylistTracks(playlistId)

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String, position: Int) =
        dao.addTrackToPlaylist(PlaylistTrack(playlistId, trackId, position))
}
