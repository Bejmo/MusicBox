package com.musicbox.app.car

import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.player.PlaybackQueue
import com.musicbox.app.player.PlaybackState

/** What the car can browse: library, favorites, playlists and queue, in the same order the app plays them. */
internal class CarCatalog(
    private val playlists: suspend () -> List<MusicPlaylist>,
    private val playback: suspend () -> PlaybackState,
    private val sourceTracks: suspend (sourceType: String, playlistId: String?) -> List<MusicTrack>,
) {
    suspend fun children(node: CarNode): List<CarEntry> = when (node) {
        CarNode.Root -> listOf(
            CarEntry(CarNode.LIBRARY, "Biblioteca"),
            CarEntry(CarNode.FAVORITES, "Favoritas"),
            CarEntry(CarNode.Playlists, "Playlists"),
            CarEntry(CarNode.Queue, "Cola"),
        )
        CarNode.Playlists -> playlists().map(::playlistEntry)
        is CarNode.Songs -> sourceTracks(node.sourceType, node.playlistId).map { songEntry(it, node.sourceType, node.playlistId) }
        CarNode.Queue -> listOf(CarEntry(CarNode.Adding(CarNode.Root), "Añadir canciones")) + queueEntries(playback())
        is CarNode.Adding -> {
            val queued = playback().queue.mapTo(HashSet()) { it.track.id }
            children(node.node).filter { it.node != CarNode.Queue }.map { addingEntry(it, queued) }
        }
        is CarNode.Song, is CarNode.Queued -> emptyList()
    }

    companion object {
        fun playlistEntry(playlist: MusicPlaylist) =
            CarEntry(CarNode.Songs(PlaybackSource.PLAYLIST, playlist.id), playlist.name)

        fun songEntry(track: MusicTrack, sourceType: String, playlistId: String?) = CarEntry(
            node = CarNode.Song(sourceType, playlistId, track.id),
            title = track.title,
            subtitle = track.artist,
            songCover = track,
        )

        /** A song found on YouTube, which is played without saving it. */
        fun youTubeEntry(track: MusicTrack) = songEntry(track, PlaybackSource.YOUTUBE, null)
            .copy(subtitle = listOf("YouTube", track.artist).filter(String::isNotBlank).joinToString(" · "))

        /** The subtitle tells which songs are already in the queue, since the car shows nothing else after picking one. */
        private fun addingEntry(entry: CarEntry, queued: Set<String>) = entry.copy(
            node = CarNode.Adding(entry.node),
            subtitle = if (entry.songCover?.id in queued) {
                listOf("En la cola", entry.subtitle).filter(String::isNotBlank).joinToString(" · ")
            } else {
                entry.subtitle
            },
        )

        /** The current song first and then the pending ones. */
        fun queueEntries(state: PlaybackState): List<CarEntry> {
            val current = PlaybackQueue.current(state)?.takeIf { it.track.id == state.track?.id }?.let {
                CarEntry(
                    node = CarNode.Queued(it.entryId),
                    title = it.track.title,
                    subtitle = listOf("Canción actual", it.track.artist).filter(String::isNotBlank).joinToString(" · "),
                    songCover = it.track,
                )
            }
            return listOfNotNull(current) + state.queue.map {
                CarEntry(CarNode.Queued(it.entryId), it.track.title, it.track.artist, it.track)
            }
        }
    }
}
