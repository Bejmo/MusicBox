package com.musicbox.app.data

/** What the lists show of a playlist besides its name. */
data class PlaylistSummary(val count: Int, val cover: MusicTrack?)

/** By playlist ID; the empty ones are left out. The cover is that of the first song that has one. */
fun playlistSummaries(tracks: List<MusicTrack>, links: List<PlaylistTrack>): Map<String, PlaylistSummary> {
    val byId = tracks.associateBy { it.id }
    return links.groupBy { it.playlistId }.mapValues { (_, playlistLinks) ->
        val songs = playlistLinks.sortedBy { it.position }.mapNotNull { byId[it.trackId] }
        PlaylistSummary(songs.size, songs.firstOrNull { it.artworkUri != null } ?: songs.firstOrNull())
    }
}
