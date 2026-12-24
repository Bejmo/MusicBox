package com.musicbox.app.car

import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource

/** What the car can browse: songs, favorites and playlists, in the same order the app plays them. */
internal class CarCatalog(
    private val playlists: suspend () -> List<MusicPlaylist>,
    private val sourceTracks: suspend (sourceType: String, playlistId: String?) -> List<MusicTrack>,
) {
    suspend fun entry(node: CarNode): CarEntry? = when (node) {
        CarNode.Root -> ROOT
        CarNode.Playlists -> CarEntry(node, "Playlists")
        is CarNode.Songs -> songsTitle(node)?.let { title ->
            if (node.part == null) CarEntry(node, title) else parts(node.copy(part = null)).getOrNull(node.part)
        }
        is CarNode.Song -> sourceTracks(node.sourceType, node.playlistId).firstOrNull { it.id == node.trackId }
            ?.let { songEntry(it, node.sourceType, node.playlistId) }
    }

    suspend fun children(node: CarNode): List<CarEntry> = when (node) {
        CarNode.Root -> listOfNotNull(entry(CarNode.LIBRARY), entry(CarNode.FAVORITES), entry(CarNode.Playlists))
        CarNode.Playlists -> playlists().map { CarEntry(CarNode.Songs(PlaybackSource.PLAYLIST, it.id), it.name) }
        is CarNode.Songs -> songs(node)
        is CarNode.Song -> emptyList()
    }

    private suspend fun songs(node: CarNode.Songs): List<CarEntry> {
        val tracks = sourceTracks(node.sourceType, node.playlistId)
        val shown = when {
            node.part != null -> tracks.chunked(PART_SIZE).getOrNull(node.part).orEmpty()
            tracks.size > PART_SIZE -> return parts(node)
            else -> tracks
        }
        return shown.map { songEntry(it, node.sourceType, node.playlistId) }
    }

    private suspend fun parts(node: CarNode.Songs): List<CarEntry> =
        sourceTracks(node.sourceType, node.playlistId).chunked(PART_SIZE).mapIndexed { index, tracks ->
            val first = index * PART_SIZE + 1
            CarEntry(
                node = node.copy(part = index),
                title = "Canciones $first–${first + tracks.size - 1}",
                subtitle = "${tracks.first().title} … ${tracks.last().title}",
            )
        }

    private suspend fun songsTitle(node: CarNode.Songs): String? = when (node.sourceType) {
        PlaybackSource.LIBRARY -> "Canciones"
        PlaybackSource.FAVORITES -> "Favoritas"
        else -> playlists().firstOrNull { it.id == node.playlistId }?.name
    }

    companion object {
        val ROOT = CarEntry(CarNode.Root, "MusicBox")

        /** Media3 cuts what it sends to the car at 256 KB, so longer lists would lose their end. */
        const val PART_SIZE = 200

        fun songEntry(track: MusicTrack, sourceType: String, playlistId: String?) = CarEntry(
            node = CarNode.Song(sourceType, playlistId, track.id),
            title = track.title,
            subtitle = track.artist,
            album = track.album,
            songCover = track,
        )
    }
}
