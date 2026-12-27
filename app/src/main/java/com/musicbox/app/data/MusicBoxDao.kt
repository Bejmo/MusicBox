package com.musicbox.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicBoxDao {
    @Query("SELECT * FROM tracks ORDER BY addedAt DESC")
    fun observeTracks(): Flow<List<MusicTrack>>

    @Query("SELECT * FROM playlists ORDER BY sortOrder ASC, createdAt ASC")
    fun observePlaylists(): Flow<List<MusicPlaylist>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylist(playlistId: String): MusicPlaylist?

    @Query("SELECT * FROM playlists ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun playlistsInOrder(): List<MusicPlaylist>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM playlists")
    suspend fun maxPlaylistOrder(): Int

    @Query("UPDATE playlists SET sortOrder = :sortOrder WHERE id = :playlistId")
    suspend fun updatePlaylistOrder(playlistId: String, sortOrder: Int)

    @Query("SELECT * FROM playlists WHERE sourcePlaylistId = :sourcePlaylistId LIMIT 1")
    suspend fun getPlaylistBySourceId(sourcePlaylistId: String): MusicPlaylist?

    @Query("SELECT * FROM tracks WHERE isFavorite = 1 ORDER BY addedAt DESC")
    fun observeFavorites(): Flow<List<MusicTrack>>

    @Query("SELECT tracks.* FROM tracks INNER JOIN track_plays ON tracks.id = track_plays.trackId ORDER BY track_plays.playedAt DESC LIMIT :limit")
    fun observePlayed(limit: Int): Flow<List<MusicTrack>>

    /** Does nothing if the track no longer exists. */
    @Query("INSERT OR REPLACE INTO track_plays (trackId, playedAt) SELECT id, :playedAt FROM tracks WHERE id = :trackId")
    suspend fun recordPlay(trackId: String, playedAt: Long)

    @Query("SELECT * FROM tracks WHERE id = :trackId")
    suspend fun getTrack(trackId: String): MusicTrack?

    @Query("SELECT * FROM tracks ORDER BY addedAt DESC")
    suspend fun getTracks(): List<MusicTrack>

    @Query("SELECT * FROM tracks WHERE isFavorite = 1 ORDER BY addedAt DESC")
    suspend fun getFavoriteTracks(): List<MusicTrack>

    @Query("SELECT * FROM playlist_tracks")
    fun observeAllPlaylistLinks(): Flow<List<PlaylistTrack>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistLinks(playlistId: String): List<PlaylistTrack>

    @Query("SELECT tracks.* FROM tracks INNER JOIN playlist_tracks ON tracks.id = playlist_tracks.trackId WHERE playlist_tracks.playlistId = :playlistId ORDER BY playlist_tracks.position ASC")
    suspend fun getPlaylistTracks(playlistId: String): List<MusicTrack>

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: String)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId IN (:trackIds)")
    suspend fun removePlaylistTracks(playlistId: String, trackIds: List<String>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTracks(links: List<PlaylistTrack>)

    @Transaction
    suspend fun replacePlaylistTracks(playlistId: String, links: List<PlaylistTrack>): List<String> {
        val previousIds = getPlaylistLinks(playlistId).map { it.trackId }
        clearPlaylistTracks(playlistId)
        insertPlaylistTracks(links)
        return previousIds - links.map { it.trackId }.toSet()
    }

    @Transaction
    suspend fun updateTrack(update: TrackUpdate) {
        getTrack(update.trackId)?.let { saveTrack(update.applyTo(it)) }
    }

    /**
     * Applies one synchronization step at once. Returns the IDs that left the playlist,
     * or null if the playlist no longer exists.
     */
    @Transaction
    suspend fun applyPlaylistSync(playlistId: String, links: List<PlaylistTrack>, updates: List<TrackUpdate>): List<String>? {
        if (getPlaylist(playlistId) == null) return null
        updates.forEach { update -> getTrack(update.trackId)?.let { saveTrack(update.applyTo(it)) } }
        // A track deleted by the user while synchronizing cannot be linked.
        val available = links.filter { getTrack(it.trackId) != null }
            .mapIndexed { index, link -> link.copy(position = index) }
        if (available == getPlaylistLinks(playlistId)) return emptyList()
        return replacePlaylistTracks(playlistId, available)
    }

    /** Whether a playlist or the favorites have the track. */
    @Query("SELECT EXISTS(SELECT 1 FROM playlist_tracks WHERE trackId = :trackId) OR EXISTS(SELECT 1 FROM tracks WHERE id = :trackId AND isFavorite = 1)")
    suspend fun isTrackKept(trackId: String): Boolean

    /** Whether the track is the current one or is pending in the queue. */
    @Query("SELECT EXISTS(SELECT 1 FROM playback_queue WHERE trackId = :trackId AND isCompleted = 0) OR EXISTS(SELECT 1 FROM playback_session WHERE currentTrackId = :trackId)")
    suspend fun isTrackInPlayer(trackId: String): Boolean

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrack(trackId: String)

    @Query("DELETE FROM tracks WHERE id IN (:trackIds)")
    suspend fun deleteTracks(trackIds: List<String>)

    @Query("SELECT * FROM playback_queue ORDER BY position ASC")
    suspend fun getPlaybackQueue(): List<PlaybackQueueEntry>

    @Query("SELECT * FROM playback_session WHERE id = 1")
    suspend fun getPlaybackSession(): PlaybackSessionEntity?

    @Upsert
    suspend fun saveTrack(track: MusicTrack)

    @Upsert
    suspend fun savePlaylist(playlist: MusicPlaylist)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Transaction
    suspend fun deletePlaylistAndGetTrackIds(playlistId: String): List<String> {
        val trackIds = getPlaylistLinks(playlistId).map { it.trackId }
        deletePlaylist(playlistId)
        return trackIds
    }

    @Query("UPDATE tracks SET isFavorite = :isFavorite WHERE id = :trackId")
    suspend fun setFavorite(trackId: String, isFavorite: Boolean)

    @Query("SELECT * FROM track_lyrics WHERE trackId = :trackId")
    fun observeLyrics(trackId: String): Flow<TrackLyrics?>

    @Query("SELECT * FROM track_lyrics WHERE trackId = :trackId")
    suspend fun getLyrics(trackId: String): TrackLyrics?

    @Upsert
    suspend fun upsertLyrics(lyrics: TrackLyrics)

    /** The track may have been deleted during the search. */
    @Transaction
    suspend fun saveLyrics(lyrics: TrackLyrics) {
        if (getTrack(lyrics.trackId) != null) upsertLyrics(lyrics)
    }

    /** Starts from [defaultMs] if the track had no offset of its own. */
    @Query("UPDATE track_lyrics SET offsetMs = COALESCE(offsetMs, :defaultMs) + :deltaMs WHERE trackId = :trackId")
    suspend fun shiftLyrics(trackId: String, deltaMs: Long, defaultMs: Long)

    @Query("UPDATE track_lyrics SET offsetMs = NULL WHERE trackId = :trackId")
    suspend fun resetLyricsOffset(trackId: String)

    @Query("DELETE FROM playback_queue")
    suspend fun clearPlaybackQueue()

    @Query("SELECT id FROM tracks")
    suspend fun getTrackIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaybackQueue(entries: List<PlaybackQueueEntry>)

    @Transaction
    suspend fun replacePlaybackQueue(entries: List<PlaybackQueueEntry>) {
        clearPlaybackQueue()
        // A thread entry can outlive its track for a moment; inserting it would break the foreign key.
        val trackIds = getTrackIds().toHashSet()
        insertPlaybackQueue(entries.filter { it.trackId in trackIds })
    }

    @Upsert
    suspend fun savePlaybackSession(session: PlaybackSessionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTrackToPlaylist(link: PlaylistTrack)

    @Query("SELECT tracks.* FROM tracks INNER JOIN playlist_tracks ON tracks.id = playlist_tracks.trackId WHERE playlist_tracks.playlistId = :playlistId ORDER BY playlist_tracks.position ASC")
    fun observePlaylistTracks(playlistId: String): Flow<List<MusicTrack>>
}
