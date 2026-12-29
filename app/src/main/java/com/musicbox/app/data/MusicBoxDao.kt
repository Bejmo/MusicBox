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

    @Query("SELECT * FROM missing_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getMissingTracks(playlistId: String): List<MissingTrack>

    @Query("SELECT missing_tracks.*, (SELECT COUNT(*) FROM playlist_tracks WHERE playlist_tracks.playlistId = missing_tracks.playlistId AND playlist_tracks.position < missing_tracks.position) AS songsBefore FROM missing_tracks WHERE missing_tracks.playlistId = :playlistId ORDER BY missing_tracks.position ASC")
    fun observeGaps(playlistId: String): Flow<List<PlaylistGap>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMissingTracks(tracks: List<MissingTrack>)

    @Query("UPDATE missing_tracks SET chosenId = :trackId WHERE id = :missingId")
    suspend fun setChosen(missingId: String, trackId: String)

    /** Also remembered for the next synchronizations. */
    @Transaction
    suspend fun chooseForMissing(missing: MissingTrack, trackId: String) {
        setChosen(missing.id, trackId)
        missing.sourceId?.let { replaceSongMatch(SongMatch(it, trackId)) }
    }

    @Query("SELECT * FROM song_matches WHERE sourceId IN (:sourceIds)")
    suspend fun getSongMatches(sourceIds: List<String>): List<SongMatch>

    /** Those already known stay as they are. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addSongMatches(matches: List<SongMatch>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceSongMatch(match: SongMatch)

    @Query("DELETE FROM song_matches WHERE sourceId IN (:sourceIds)")
    suspend fun deleteSongMatches(sourceIds: List<String>)

    @Query("DELETE FROM missing_tracks WHERE playlistId = :playlistId")
    suspend fun clearMissingTracks(playlistId: String)

    @Query("DELETE FROM missing_tracks WHERE playlistId = :playlistId AND id IN (:ids)")
    suspend fun removeMissingTracks(playlistId: String, ids: List<String>)

    @Query("DELETE FROM missing_tracks WHERE playlistId = :playlistId AND chosenId IN (:trackIds)")
    suspend fun removeFilledGaps(playlistId: String, trackIds: List<String>)

    /** Songs and missing ones, in order. */
    @Transaction
    suspend fun getPlaylistEntries(playlistId: String): List<PlaylistEntry> =
        (getMissingTracks(playlistId) + getPlaylistLinks(playlistId)).sortedBy { it.position }

    /** Replaces the content with what [change] makes of it, or leaves it as it is if that is null. */
    @Transaction
    suspend fun changePlaylistEntries(playlistId: String, change: (List<PlaylistEntry>) -> List<PlaylistEntry>?) {
        val entries = change(getPlaylistEntries(playlistId)) ?: return
        clearPlaylistTracks(playlistId)
        clearMissingTracks(playlistId)
        insertPlaylistTracks(entries.filterIsInstance<PlaylistTrack>())
        insertMissingTracks(entries.filterIsInstance<MissingTrack>())
    }

    @Transaction
    suspend fun addTracksToPlaylist(playlistId: String, trackIds: List<String>) {
        linksToAdd(playlistId, getPlaylistEntries(playlistId), trackIds).forEach { addTrackToPlaylist(it) }
        removeFilledGaps(playlistId, trackIds)
    }

    /** Returns the content as it was. */
    @Transaction
    suspend fun removePlaylistEntries(playlistId: String, ids: List<String>): List<PlaylistEntry> {
        val before = getPlaylistEntries(playlistId)
        removePlaylistTracks(playlistId, ids)
        removeMissingTracks(playlistId, ids)
        return before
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
    suspend fun applyPlaylistSync(playlistId: String, entries: List<PlaylistEntry>, updates: List<TrackUpdate>): List<String>? {
        if (getPlaylist(playlistId) == null) return null
        updates.forEach { update -> getTrack(update.trackId)?.let { saveTrack(update.applyTo(it)) } }
        // A track deleted by the user while synchronizing cannot be linked.
        val available = entries.mapNotNull { entry ->
            when (entry) {
                is PlaylistTrack -> entry.takeIf { getTrack(it.trackId) != null }
                is MissingTrack -> withMatch(entry)
            }
        }.distinctBy { it.entryId }.numbered()
        if (available == getPlaylistEntries(playlistId)) return emptyList()
        clearMissingTracks(playlistId)
        insertMissingTracks(available.filterIsInstance<MissingTrack>())
        return replacePlaylistTracks(playlistId, available.filterIsInstance<PlaylistTrack>())
    }

    /** The song that goes in the place of [missing], which the user may have just chosen, or else the place itself. */
    private suspend fun withMatch(missing: MissingTrack): PlaylistEntry {
        val trackId = missing.sourceId?.let { getSongMatches(listOf(it)).firstOrNull() }?.trackId ?: return missing
        return if (getTrack(trackId) != null) PlaylistTrack(missing.playlistId, trackId, 0) else missing.copy(chosenId = trackId)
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

    @Query("UPDATE playlists SET artworkUri = :artworkUri WHERE id = :playlistId")
    suspend fun setPlaylistArtwork(playlistId: String, artworkUri: String?): Int

    @Query("UPDATE playlists SET sourcePlaylistId = NULL, sourceUrl = NULL, lastSyncedAt = NULL WHERE id = :playlistId")
    suspend fun clearPlaylistSource(playlistId: String)

    @Query("UPDATE playlist_tracks SET listingTitle = NULL, listingArtist = NULL, listingDurationMs = NULL WHERE playlistId = :playlistId")
    suspend fun clearListings(playlistId: String)

    /** Turns a synchronized playlist into a local one. */
    @Transaction
    suspend fun unlinkPlaylist(playlistId: String) {
        clearPlaylistSource(playlistId)
        clearListings(playlistId)
    }

    @Query("SELECT trackId, offsetMs FROM track_lyrics WHERE offsetMs IS NOT NULL")
    suspend fun getLyricsOffsets(): List<LyricsOffset>

    @Query("SELECT * FROM song_matches")
    suspend fun getAllSongMatches(): List<SongMatch>

    @Upsert
    suspend fun restoreSongMatches(matches: List<SongMatch>)

    @Query("SELECT * FROM track_plays")
    suspend fun getPlays(): List<TrackPlay>

    @Transaction
    suspend fun libraryContent(): LibraryContent {
        val playlists = playlistsInOrder()
        return LibraryContent(
            tracks = getTracks(),
            playlists = playlists,
            entries = playlists.flatMap { getPlaylistEntries(it.id) },
            lyricsOffsets = getLyricsOffsets().associate { it.trackId to it.offsetMs },
            plays = getPlays(),
            matches = getAllSongMatches(),
        )
    }

    @Query("DELETE FROM playlists")
    suspend fun deletePlaylists()

    @Query("UPDATE track_lyrics SET offsetMs = :offsetMs WHERE trackId = :trackId")
    suspend fun setLyricsOffset(trackId: String, offsetMs: Long?)

    /** Replaces the playlists and the data of the tracks in [content]. The other tracks stay as they are. */
    @Transaction
    suspend fun restoreLibrary(content: LibraryContent) {
        deletePlaylists()
        content.tracks.forEach { track ->
            saveTrack(track)
            val offsetMs = content.lyricsOffsets[track.id]
            if (getLyrics(track.id) != null) {
                setLyricsOffset(track.id, offsetMs)
            } else if (offsetMs != null) {
                // Never searched: the lyrics found later take the offset.
                upsertLyrics(TrackLyrics(track.id, synced = null, plain = null, instrumental = false, offsetMs = offsetMs, checkedAt = 0L))
            }
        }
        content.playlists.forEach { savePlaylist(it) }
        insertPlaylistTracks(content.entries.filterIsInstance<PlaylistTrack>())
        insertMissingTracks(content.entries.filterIsInstance<MissingTrack>())
        content.plays.forEach { recordPlay(it.trackId, it.playedAt) }
        restoreSongMatches(content.matches)
    }

    /** Sets where the audio of a track is. Returns how many tracks changed: none if it was deleted. */
    @Query("UPDATE tracks SET filePath = :filePath, mimeType = :mimeType WHERE id = :trackId")
    suspend fun setAudio(trackId: String, filePath: String, mimeType: String): Int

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
