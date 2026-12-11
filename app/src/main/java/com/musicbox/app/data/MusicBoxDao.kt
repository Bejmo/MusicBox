package com.musicbox.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicBoxDao {
    @Query("SELECT * FROM tracks ORDER BY addedAt DESC")
    fun observeTracks(): Flow<List<MusicTrack>>

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<MusicPlaylist>>

    @Query("SELECT * FROM tracks WHERE id = :trackId")
    suspend fun getTrack(trackId: String): MusicTrack?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTrack(track: MusicTrack)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePlaylist(playlist: MusicPlaylist)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTrackToPlaylist(link: PlaylistTrack)

    @Query("SELECT * FROM tracks WHERE id IN (SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position)")
    fun observePlaylistTracks(playlistId: String): Flow<List<MusicTrack>>
}
