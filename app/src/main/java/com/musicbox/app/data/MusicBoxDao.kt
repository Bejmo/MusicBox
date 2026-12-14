package com.musicbox.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicBoxDao {
    @Query("SELECT * FROM tracks ORDER BY addedAt DESC")
    fun observeTracks(): Flow<List<MusicTrack>>

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<MusicPlaylist>>

    @Query("SELECT * FROM tracks WHERE isFavorite = 1 ORDER BY addedAt DESC")
    fun observeFavorites(): Flow<List<MusicTrack>>

    @Query("SELECT * FROM tracks WHERE id = :trackId")
    suspend fun getTrack(trackId: String): MusicTrack?

    @Upsert
    suspend fun saveTrack(track: MusicTrack)

    @Upsert
    suspend fun savePlaylist(playlist: MusicPlaylist)

    @Query("UPDATE tracks SET isFavorite = :isFavorite WHERE id = :trackId")
    suspend fun setFavorite(trackId: String, isFavorite: Boolean)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTrackToPlaylist(link: PlaylistTrack)

    @Query("SELECT tracks.* FROM tracks INNER JOIN playlist_tracks ON tracks.id = playlist_tracks.trackId WHERE playlist_tracks.playlistId = :playlistId ORDER BY playlist_tracks.position ASC")
    fun observePlaylistTracks(playlistId: String): Flow<List<MusicTrack>>
}
