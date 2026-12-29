package com.musicbox.app.car

import android.util.Log
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.player.LocalAudioPlayer
import com.musicbox.app.player.PlaybackQueue
import com.musicbox.app.ui.search.toStreamedTrack
import com.musicbox.app.youtube.YouTubeKind
import com.musicbox.app.youtube.YouTubeSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Finds and plays what is asked for from outside the app: the car screen or the voice assistant. */
internal class PlayRequests(
    private val playback: LocalAudioPlayer,
    private val repository: MusicLibraryRepository,
    private val youTube: YouTubeSearch,
    /** Gets ready what the first song from YouTube would wait for. */
    private val prepareStream: suspend (videoId: String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** What the library has or, when it has nothing, the songs of YouTube. */
    suspend fun searchEverywhere(query: String): List<CarEntry> = search(query).ifEmpty { searchOutside(query) }

    /** The songs of YouTube or, without them, those of the library that are written almost like that. */
    suspend fun searchOutside(query: String): List<CarEntry> = searchYouTube(query).ifEmpty {
        CarSearch.tracks(query, repository.tracks.first(), tolerant = true).take(MAX_RESULTS)
            .map { CarCatalog.songEntry(it, PlaybackSource.LIBRARY, null) }
    }

    /** Empty without a connection. */
    private suspend fun searchYouTube(query: String): List<CarEntry> {
        if (query.isBlank()) return emptyList()
        val found = try {
            youTube.search(query.trim(), YouTubeKind.SONGS).items.map { it.toStreamedTrack() }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not search on YouTube", error)
            return emptyList()
        }
        found.forEach(repository.streamed::add)
        found.firstOrNull()?.let { scope.launch { prepareStream(it.id) } }
        return found.map(CarCatalog::youTubeEntry)
    }

    /** The songs of [source] that match, which is also what plays after them. The library finds playlists too. */
    suspend fun search(query: String, source: CarNode.Songs = CarNode.LIBRARY): List<CarEntry> {
        if (source != CarNode.LIBRARY) {
            return CarSearch.tracks(query, repository.sourceTracks(source.sourceType, source.playlistId), tolerant = true).take(MAX_RESULTS)
                .map { CarCatalog.songEntry(it, source.sourceType, source.playlistId) }
        }
        val playlist = CarSearch.playlist(query, repository.playlists.first())
            ?.let(CarCatalog::playlistEntry)
        val songs = CarSearch.tracks(query, repository.tracks.first()).take(MAX_RESULTS)
            .map { CarCatalog.songEntry(it, PlaybackSource.LIBRARY, null) }
        return listOfNotNull(playlist) + songs
    }

    suspend fun play(node: CarNode?) {
        playback.awaitRestored()
        if (node is CarNode.Queued) {
            playQueued(node.entryId)
            return
        }
        if (node is CarNode.Adding) {
            (node.node as? CarNode.Song)?.let { enqueue(it) }
            return
        }
        if (node is CarNode.Song && node.sourceType == PlaybackSource.YOUTUBE && node.playlistId == null) {
            repository.findTrack(node.trackId)?.let { playback.playNow(it, PlaybackSource.YOUTUBE) }
            return
        }
        val (type, playlistId) = when (node) {
            is CarNode.Song -> node.sourceType to node.playlistId
            is CarNode.Songs -> node.sourceType to node.playlistId
            else -> return
        }
        val tracks = repository.sourceTracks(type, playlistId)
        val track = when {
            node is CarNode.Song -> tracks.firstOrNull { it.id == node.trackId }
            playback.state.value.shuffleEnabled -> tracks.randomOrNull()
            else -> tracks.firstOrNull()
        } ?: return
        playback.playNow(track, type, playlistId)
    }

    /** Picking the current song only resumes it. */
    private fun playQueued(entryId: String) {
        val state = playback.state.value
        if (PlaybackQueue.current(state)?.entryId == entryId) {
            if (!state.isPlaying) playback.togglePlayback()
        } else {
            playback.playQueueItem(entryId)
        }
    }

    suspend fun enqueue(song: CarNode.Song) {
        val track = repository.findTrack(song.trackId) ?: return
        playback.enqueue(track, song.sourceType, song.playlistId)
    }

    fun removeFromQueue(entry: CarNode.Queued) = playback.removeFromQueue(entry.entryId)

    /** Without words, as in "play music", it goes on with what was playing. */
    suspend fun playSearch(query: String) {
        playback.awaitRestored()
        when {
            query.isNotBlank() -> searchEverywhere(query).firstOrNull()?.let { play(it.node) }
            playback.state.value.track == null -> play(CarNode.LIBRARY)
            !playback.state.value.isPlaying -> playback.togglePlayback()
        }
    }

    private companion object {
        const val TAG = "PlayRequests"
        const val MAX_RESULTS = 200
    }
}
