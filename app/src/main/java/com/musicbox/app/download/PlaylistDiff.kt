package com.musicbox.app.download

import com.musicbox.app.data.PlaylistTrack
import com.musicbox.app.youtube.UNKNOWN_ARTIST
import com.musicbox.app.youtube.YouTubePlaylistItem

/** What a new listing changes with respect to the stored playlist. All values are video IDs. */
data class PlaylistDiff(
    val added: List<String>,
    val removed: List<String>,
    /** Kept tracks whose place among the other kept tracks is different. */
    val moved: List<String>,
    /** Kept tracks whose title, artist or duration differ from the previous listing. */
    val changed: List<String>,
) {
    val hasChanges: Boolean
        get() = added.isNotEmpty() || removed.isNotEmpty() || moved.isNotEmpty() || changed.isNotEmpty()

    companion object {
        /**
         * @param stored links in playlist order. Their listing columns, not the editable track
         * metadata, are what the new listing is compared with.
         */
        fun between(stored: List<PlaylistTrack>, listing: List<YouTubePlaylistItem>): PlaylistDiff {
            val storedById = stored.associateBy { it.trackId }
            val listedIds = listing.map { it.videoId }
            val listedSet = listedIds.toSet()
            val keptBefore = stored.map { it.trackId }.filter { it in listedSet }
            val keptAfter = listedIds.filter { it in storedById }
            return PlaylistDiff(
                added = listedIds.filterNot { it in storedById },
                removed = stored.map { it.trackId }.filterNot { it in listedSet },
                moved = keptAfter.filterIndexed { index, id -> keptBefore[index] != id },
                changed = listing.filter { item -> storedById[item.videoId]?.let { differs(it, item) } == true }
                    .map { it.videoId },
            )
        }

        // A value missing on either side is not a change: YouTube sometimes leaves it out.
        private fun differs(link: PlaylistTrack, item: YouTubePlaylistItem): Boolean {
            val title = link.listingTitle ?: return false
            val artist = link.listingArtist
            val duration = link.listingDurationMs ?: 0L
            return title != item.title ||
                (artist != null && artist != UNKNOWN_ARTIST && item.artist != UNKNOWN_ARTIST && artist != item.artist) ||
                (duration > 0L && item.durationMs > 0L && duration != item.durationMs)
        }
    }
}
