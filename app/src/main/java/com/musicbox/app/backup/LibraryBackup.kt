package com.musicbox.app.backup

import com.musicbox.app.data.LibraryContent
import com.musicbox.app.data.MissingTrack
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistEntry
import com.musicbox.app.data.PlaylistTrack
import com.musicbox.app.data.SongMatch
import com.musicbox.app.data.TrackPlay
import com.musicbox.app.data.entryId
import com.musicbox.app.data.numbered
import com.musicbox.app.youtube.YouTubeIds
import java.security.MessageDigest
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What cannot be read again from YouTube. The audio, the covers and the lyrics that come from there are left out.
 * Fields can be added with a default value; a change that older versions would misread needs a new [VERSION].
 */
@Serializable
data class LibraryBackup(
    val version: Int,
    val createdAt: Long,
    val tracks: List<BackupTrack>,
    val playlists: List<BackupPlaylist>,
    val settings: BackupSettings,
    /** Which song is each one of Spotify, by its URI. */
    val matches: Map<String, String> = emptyMap(),
) {
    /**
     * The library to store.
     *
     * @param audioOf the file of a song that is on the device, or null.
     * @param coverOf address of the cover chosen by the user, or null if it is not in the backup.
     * @param playlistCoverOf the same for a playlist, by [BackupPlaylist.cover].
     * @param pendingPath where the audio of a song is said to be until it is downloaded.
     */
    fun toContent(
        audioOf: (String) -> StoredAudio?,
        coverOf: (String) -> String?,
        playlistCoverOf: (String) -> String? = { null },
        pendingPath: (String) -> String,
    ): LibraryContent {
        val kept = tracks.mapNotNull { track ->
            // Without its audio, only a song from YouTube can be got back.
            val audio = audioOf(track.id) ?: if (YouTubeIds.isVideoId(track.id)) StoredAudio(pendingPath(track.id), track.mimeType) else return@mapNotNull null
            MusicTrack(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                filePath = audio.path,
                artworkUri = coverOf(track.id) ?: track.cover ?: track.id.takeIf(YouTubeIds::isVideoId)?.let(YouTubeIds::thumbnailUrl),
                mimeType = audio.mimeType,
                addedAt = track.addedAt,
                year = track.year,
                isFavorite = track.favorite,
            )
        }
        val keptIds = kept.mapTo(HashSet()) { it.id }
        val known = tracks.associateBy { it.id }
        return LibraryContent(
            tracks = kept,
            playlists = playlists.mapIndexed { index, playlist ->
                MusicPlaylist(
                    id = playlist.id,
                    name = playlist.name,
                    createdAt = playlist.createdAt,
                    sortOrder = index,
                    sourcePlaylistId = playlist.sourceId,
                    sourceUrl = playlist.sourceUrl,
                    lastSyncedAt = playlist.lastSyncedAt,
                    artworkUri = playlist.cover?.let(playlistCoverOf),
                )
            },
            entries = playlists.flatMap { playlist ->
                playlist.entries.mapNotNull { it.toEntry(playlist.id, keptIds, known) }.distinctBy { it.entryId }.numbered()
            },
            lyricsOffsets = tracks.mapNotNull { track -> track.lyricsOffsetMs?.takeIf { track.id in keptIds }?.let { track.id to it } }.toMap(),
            plays = tracks.mapNotNull { track -> track.playedAt?.takeIf { track.id in keptIds }?.let { TrackPlay(track.id, it) } },
            matches = matches.map { (sourceId, trackId) -> SongMatch(sourceId, trackId) },
        )
    }

    companion object {
        const val VERSION = 1
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * @param customCovers songs whose cover was chosen by the user, which goes apart.
         * @param playlistCovers name of the cover chosen for each playlist, by the ID of the playlist.
         */
        fun of(
            content: LibraryContent,
            customCovers: Set<String>,
            settings: BackupSettings,
            createdAt: Long,
            playlistCovers: Map<String, String> = emptyMap(),
        ): LibraryBackup {
            val plays = content.plays.associate { it.trackId to it.playedAt }
            val entries = content.entries.groupBy { it.playlistId }
            return LibraryBackup(
                version = VERSION,
                createdAt = createdAt,
                tracks = content.tracks.map { track ->
                    BackupTrack(
                        id = track.id,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        durationMs = track.durationMs,
                        year = track.year,
                        addedAt = track.addedAt,
                        favorite = track.isFavorite,
                        mimeType = track.mimeType,
                        cover = track.artworkUri?.takeUnless { track.id in customCovers || it == YouTubeIds.thumbnailUrl(track.id) },
                        lyricsOffsetMs = content.lyricsOffsets[track.id],
                        playedAt = plays[track.id],
                    )
                },
                playlists = content.playlists.map { playlist ->
                    BackupPlaylist(
                        id = playlist.id,
                        name = playlist.name,
                        createdAt = playlist.createdAt,
                        sourceId = playlist.sourcePlaylistId,
                        sourceUrl = playlist.sourceUrl,
                        lastSyncedAt = playlist.lastSyncedAt,
                        cover = playlistCovers[playlist.id],
                        entries = entries[playlist.id].orEmpty().sortedBy { it.position }.map(BackupEntry::of),
                    )
                },
                settings = settings,
                matches = content.matches.associate { it.sourceId to it.trackId },
            )
        }

        fun decode(text: String): LibraryBackup = json.decodeFromString(serializer(), text)
    }

    /** The same while nothing that matters changes: listening to music or updating a playlist without news does not count. */
    fun fingerprint(covers: List<String>): String {
        val same = copy(createdAt = 0L, tracks = tracks.map { it.copy(playedAt = null) }, playlists = playlists.map { it.copy(lastSyncedAt = null) })
        val digest = MessageDigest.getInstance("SHA-256").digest((same.encode() + covers.joinToString()).toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun encode(): String = json.encodeToString(serializer(), this)
}

data class StoredAudio(val path: String, val mimeType: String)

@Serializable
data class BackupTrack(
    val id: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val year: Int? = null,
    val addedAt: Long = 0L,
    val favorite: Boolean = false,
    val mimeType: String = "audio/mp4",
    /** Only if it is not the thumbnail of the video. */
    val cover: String? = null,
    val lyricsOffsetMs: Long? = null,
    val playedAt: Long? = null,
)

/** With [sourceId] it is synchronized with YouTube or Spotify. */
@Serializable
data class BackupPlaylist(
    val id: String,
    val name: String,
    val createdAt: Long = 0L,
    val sourceId: String? = null,
    val sourceUrl: String? = null,
    val lastSyncedAt: Long? = null,
    /** Name of the file with the cover chosen by the user. */
    val cover: String? = null,
    val entries: List<BackupEntry> = emptyList(),
)

/** A song, by its ID, or one that is missing from the library, by its data. */
@Serializable
data class BackupEntry(
    val track: String? = null,
    val title: String = "",
    val artist: String = "",
    val durationMs: Long = 0L,
    /** The song that will take the place of the missing one. */
    val chosen: String? = null,
    /** What Spotify knows the missing one by. */
    val sourceId: String? = null,
) {
    internal fun toEntry(playlistId: String, keptIds: Set<String>, known: Map<String, BackupTrack>): PlaylistEntry? {
        if (track == null) return missing(playlistId, title, artist, durationMs)
        if (track in keptIds) return PlaylistTrack(playlistId, track, 0)
        return known[track]?.let { missing(playlistId, it.title, it.artist, it.durationMs) }
    }

    private fun missing(playlistId: String, title: String, artist: String, durationMs: Long) =
        MissingTrack("missing:${UUID.randomUUID()}", playlistId, title, artist, durationMs, 0, chosen, sourceId)

    companion object {
        internal fun of(entry: PlaylistEntry) = when (entry) {
            is PlaylistTrack -> BackupEntry(track = entry.trackId)
            is MissingTrack -> BackupEntry(title = entry.title, artist = entry.artist, durationMs = entry.durationMs, chosen = entry.chosenId, sourceId = entry.sourceId)
        }
    }
}

/** Null is a setting that the backup does not have. */
@Serializable
data class BackupSettings(
    val libraryTab: String? = null,
    val lyricsOffsetMs: Long? = null,
    val verseVisible: Boolean? = null,
    val carLyricsVisible: Boolean? = null,
    val widget: BackupWidget? = null,
    val downloadQuality: String? = null,
    val transition: String? = null,
    val transitionSeconds: Int? = null,
)

@Serializable
data class BackupWidget(val background: Int, val primary: Int, val secondary: Int, val hideCover: Boolean, val coverColors: Boolean)
