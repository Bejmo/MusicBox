package com.musicbox.app.car

import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource

/** What the car can browse: library, favorites and playlists, in the same order the app plays them. */
internal class CarCatalog(
    private val playlists: suspend () -> List<MusicPlaylist>,
    private val sourceTracks: suspend (sourceType: String, playlistId: String?) -> List<MusicTrack>,
) {
    suspend fun children(node: CarNode): List<CarEntry> = when (node) {
        CarNode.Root -> listOf(
            CarEntry(CarNode.LIBRARY, "Biblioteca"),
            CarEntry(CarNode.FAVORITES, "Favoritas"),
            CarEntry(CarNode.Playlists, "Playlists"),
        )
        CarNode.Playlists -> playlists().map(::playlistEntry)
        is CarNode.Songs -> sourceTracks(node.sourceType, node.playlistId).map { songEntry(it, node.sourceType, node.playlistId) }
        is CarNode.Song -> emptyList()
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
    }
}
