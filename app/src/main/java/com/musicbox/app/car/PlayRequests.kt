package com.musicbox.app.car

import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.player.LocalAudioPlayer
import com.musicbox.app.player.PlaybackQueue
import kotlinx.coroutines.flow.first

/** Finds and plays what is asked for from outside the app: the car screen or the voice assistant. */
internal class PlayRequests(
    private val playback: LocalAudioPlayer,
    private val repository: MusicLibraryRepository,
) {
    /** The songs of [source] that match, which is also what plays after them. The library finds playlists too. */
    suspend fun search(query: String, source: CarNode.Songs = CarNode.LIBRARY): List<CarEntry> {
        if (source != CarNode.LIBRARY) {
            return CarSearch.tracks(query, repository.sourceTracks(source.sourceType, source.playlistId)).take(MAX_RESULTS)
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
        val track = repository.getTrack(song.trackId) ?: return
        playback.enqueue(track, song.sourceType, song.playlistId)
    }

    fun removeFromQueue(entry: CarNode.Queued) = playback.removeFromQueue(entry.entryId)

    /** Without words, as in "play music", it goes on with what was playing. */
    suspend fun playSearch(query: String) {
        playback.awaitRestored()
        when {
            query.isNotBlank() -> search(query).firstOrNull()?.let { play(it.node) }
            playback.state.value.track == null -> play(CarNode.LIBRARY)
            !playback.state.value.isPlaying -> playback.togglePlayback()
        }
    }

    private companion object {
        const val MAX_RESULTS = 200
    }
}
