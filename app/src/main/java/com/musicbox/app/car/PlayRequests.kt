package com.musicbox.app.car

import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.player.LocalAudioPlayer
import kotlinx.coroutines.flow.first

/** Finds and plays what is asked for from outside the app: the car screen or the voice assistant. */
internal class PlayRequests(
    private val playback: LocalAudioPlayer,
    private val repository: MusicLibraryRepository,
) {
    suspend fun search(query: String): List<CarEntry> {
        val playlist = CarSearch.playlist(query, repository.playlists.first())
            ?.let(CarCatalog::playlistEntry)
        val songs = CarSearch.tracks(query, repository.tracks.first()).take(MAX_RESULTS)
            .map { CarCatalog.songEntry(it, PlaybackSource.LIBRARY, null) }
        return listOfNotNull(playlist) + songs
    }

    suspend fun play(node: CarNode?) {
        playback.awaitRestored()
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
