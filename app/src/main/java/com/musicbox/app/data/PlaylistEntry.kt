package com.musicbox.app.data

/** What takes a place in a playlist: a song, or one that is missing from the library. */
sealed interface PlaylistEntry {
    val playlistId: String
    val position: Int
}

internal val PlaylistEntry.entryId: String
    get() = when (this) {
        is PlaylistTrack -> trackId
        is MissingTrack -> id
    }

private fun PlaylistEntry.at(position: Int): PlaylistEntry = when (this) {
    is PlaylistTrack -> copy(position = position)
    is MissingTrack -> copy(position = position)
}

internal fun List<PlaylistEntry>.numbered(): List<PlaylistEntry> = mapIndexed { index, entry -> entry.at(index) }

/** Moves an entry [offset] places; negative is up. Null if it cannot move that far. */
internal fun moveEntry(entries: List<PlaylistEntry>, entryId: String, offset: Int): List<PlaylistEntry>? {
    val from = entries.indexOfFirst { it.entryId == entryId }
    val to = from + offset
    if (from < 0 || to !in entries.indices) return null
    return entries.toMutableList().apply { add(to, removeAt(from)) }.numbered()
}

/**
 * The links that add [trackIds] to a playlist with these [entries], without those already there. Each one takes the
 * place of the missing song it was chosen for, or else goes last.
 */
internal fun linksToAdd(playlistId: String, entries: List<PlaylistEntry>, trackIds: List<String>): List<PlaylistTrack> {
    val existing = entries.filterIsInstance<PlaylistTrack>().mapTo(HashSet()) { it.trackId }
    val missing = entries.filterIsInstance<MissingTrack>()
    var last = entries.maxOfOrNull { it.position } ?: -1
    return trackIds.distinct().filterNot { it in existing }.map { trackId ->
        PlaylistTrack(playlistId, trackId, missing.firstOrNull { it.chosenId == trackId }?.position ?: ++last)
    }
}
