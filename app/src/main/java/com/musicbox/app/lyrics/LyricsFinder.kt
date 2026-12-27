package com.musicbox.app.lyrics

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.TrackLyrics
import kotlin.coroutines.cancellation.CancellationException

/** Result of a source. Without [synced] the track is instrumental. */
data class FoundLyrics(val synced: String?)

/** Asks the sources in order. Each returns null when it has no lyrics with times and throws when it cannot be read. */
class LyricsFinder(
    /** Knows the exact video, so its times are the best. */
    private val youTubeMusic: suspend (MusicTrack) -> FoundLyrics?,
    private val lrcLib: suspend (MusicTrack) -> FoundLyrics?,
) {
    /**
     * @param stored lyrics that the result would replace.
     * @return null when no source has them; throws when that is not certain because one failed.
     */
    suspend fun find(track: MusicTrack, stored: TrackLyrics?): FoundLyrics? {
        var failure: Exception? = null
        try {
            youTubeMusic(track)?.let { return it }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // The stored ones may come from here: do not replace them with those of the other source.
            if (stored?.synced != null) throw error
            failure = error
        }
        return lrcLib(track) ?: failure?.let { throw it }
    }
}

/** What to store after a search that found [found], or null to leave [stored] as it is. */
internal fun lyricsToSave(trackId: String, stored: TrackLyrics?, found: FoundLyrics?): TrackLyrics? {
    if (stored?.found == true && (found?.synced == null || found.synced == stored.synced)) return null
    return TrackLyrics(
        trackId = trackId,
        synced = found?.synced,
        plain = stored?.plain,
        instrumental = found != null && found.synced == null,
        // One restored from a backup waits for its lyrics. That of other lyrics would not suit the new ones.
        offsetMs = stored?.offsetMs?.takeUnless { stored.found },
    )
}
