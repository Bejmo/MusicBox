package com.musicbox.app.data

enum class CollectionKind { ARTIST, ALBUM, YEAR }

/** The songs of the library that share an artist, an album or a year. */
data class TrackCollection(val kind: CollectionKind, val name: String, val tracks: List<MusicTrack>)

/** Artists, albums and years, taken from the data of the songs. */
object TrackCollections {
    /** Sorted by name, with the songs that lack it at the end. */
    fun all(kind: CollectionKind, tracks: List<MusicTrack>): List<TrackCollection> = tracks
        .flatMap { track -> namesOf(kind, track).map { it to track } }
        .groupBy { (name, _) -> name.lowercase() }.values
        .map { named -> TrackCollection(kind, named.first().first, inOrder(kind, named.map { it.second })) }
        .sortedWith(compareBy({ it.name == unknown(kind) }, { it.name.lowercase() }))

    /** The songs of one collection, in the order they are shown and played. */
    fun tracks(kind: CollectionKind, name: String, tracks: List<MusicTrack>): List<MusicTrack> =
        inOrder(kind, tracks.filter { track -> namesOf(kind, track).any { it.equals(name, ignoreCase = true) } })

    /** The collections a song is in: one for each of its artists, one album and one year. */
    fun namesOf(kind: CollectionKind, track: MusicTrack): List<String> = when (kind) {
        CollectionKind.ARTIST -> ArtistNames.split(track.artist)
        CollectionKind.ALBUM -> listOf(track.album.trim()).filter { it.isNotEmpty() }
        CollectionKind.YEAR -> listOfNotNull(track.year?.toString())
    }.ifEmpty { listOf(unknown(kind)) }

    /** An album is usually downloaded in its order; of an artist or a year, the latest songs go first. */
    private fun inOrder(kind: CollectionKind, tracks: List<MusicTrack>) = when (kind) {
        CollectionKind.ARTIST, CollectionKind.YEAR -> tracks.sortedByDescending { it.addedAt }
        CollectionKind.ALBUM -> tracks.sortedBy { it.addedAt }
    }

    private fun unknown(kind: CollectionKind) = when (kind) {
        CollectionKind.ARTIST -> "Artista desconocido"
        CollectionKind.ALBUM -> "Álbum desconocido"
        CollectionKind.YEAR -> "Año desconocido"
    }
}
