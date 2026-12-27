package com.musicbox.app.download

import android.util.Log
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.SongMatch
import com.musicbox.app.playlistfile.LibraryMatcher
import com.musicbox.app.spotify.SpotifyMatcher
import com.musicbox.app.spotify.SpotifySong
import com.musicbox.app.youtube.SearchRefusedException
import com.musicbox.app.youtube.YouTubeIds
import com.musicbox.app.youtube.YouTubeKind
import com.musicbox.app.youtube.YouTubeSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/**
 * @param trackIds track or video IDs by Spotify URI, without the songs that have no sure match.
 * @param notSearched how many songs could not be looked for because Google refused.
 */
class FoundSongs(val trackIds: Map<String, String>, val notSearched: Int)

/** Finds the songs of Spotify in the library or on YouTube Music, and remembers them. */
class SpotifySongFinder(
    private val search: YouTubeSearch,
    private val repository: MusicLibraryRepository,
    private val network: NetworkMonitor,
) {
    /** The songs without a sure match are looked for again the next time. */
    suspend fun find(songs: List<SpotifySong>, onProgress: (String) -> Unit): FoundSongs {
        val uris = songs.map { it.uri }
        val tracks = repository.tracks.first()
        val library = withContext(Dispatchers.IO) { tracks.filter { File(it.filePath).exists() } }
        val libraryIds = library.mapTo(HashSet()) { it.id }
        // What came from a file of the user cannot be downloaded again once it is deleted.
        val (known, lost) = repository.songMatches(uris).entries
            .partition { (_, trackId) -> trackId in libraryIds || YouTubeIds.isVideoId(trackId) }
        repository.forgetSongMatches(lost.map { it.key })
        val knownUris = known.mapTo(HashSet()) { it.key }
        val pending = songs.filter { it.uri !in knownUris }
        if (pending.isEmpty()) return FoundSongs(known.associate { it.key to it.value }, notSearched = 0)

        val owned = withContext(Dispatchers.Default) {
            val matcher = LibraryMatcher(library)
            pending.mapNotNull { song -> SpotifyMatcher.inLibrary(song, matcher)?.let { SongMatch(song.uri, it.id) } }
        }
        repository.addSongMatches(owned)
        val ownedUris = owned.mapTo(HashSet()) { it.sourceId }
        val notSearched = searchAll(pending.filter { it.uri !in ownedUris }, onProgress)
        // Read again: the user may have chosen some meanwhile.
        val trackIds = repository.songMatches(uris)
        // Without any song there is nothing to go on with.
        if (notSearched > 0 && trackIds.isEmpty()) throw SearchRefusedException()
        return FoundSongs(trackIds, notSearched)
    }

    /**
     * One at a time and with a pause, as Google blocks the connection after many searches in a row. A search that fails
     * leaves its song for the next time, unless all of them do. Returns how many songs were left because Google refused.
     */
    private suspend fun searchAll(songs: List<SpotifySong>, onProgress: (String) -> Unit): Int {
        var failures = 0
        songs.forEachIndexed { index, song ->
            if (index > 0) delay(SEARCH_PAUSE_MS)
            onProgress("Buscando canciones ${index + 1} de ${songs.size}…")
            try {
                val results = search.search(SpotifyMatcher.searchText(song), YouTubeKind.SONGS).items
                SpotifyMatcher.choose(song, results)?.let { repository.addSongMatches(listOf(SongMatch(song.uri, it.id))) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: SearchRefusedException) {
                Log.w(TAG, "Searches refused after $index songs")
                return songs.size - index
            } catch (error: Exception) {
                if (!network.isOnline() || ++failures == songs.size) throw error
                Log.w(TAG, "Could not look for ${song.uri}", error)
            }
        }
        return 0
    }

    private companion object {
        const val TAG = "SpotifySongFinder"
        const val SEARCH_PAUSE_MS = 1_000L
    }
}
