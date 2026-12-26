package com.musicbox.app.download

import com.musicbox.app.youtube.AttestationRejectedException
import com.musicbox.app.youtube.DownloadsRefusedException

/** Tries once more, with a fresh attestation, what YouTube rejects. When songs in a row are still rejected, stops them all. */
internal class AttestationRetry {
    /** Songs in a row that a fresh attestation did not fix. */
    private var rejectedSongs = 0

    /** @param attempt gets whether it has to renew the attestation. */
    suspend fun <T> run(attempt: suspend (fresh: Boolean) -> T): T {
        val result = try {
            try {
                attempt(false)
            } catch (_: AttestationRejectedException) {
                attempt(true)
            }
        } catch (error: AttestationRejectedException) {
            // One may be a problem of that song: it must not hold up the rest.
            if (++rejectedSongs < MAX_REJECTED_SONGS) throw error
            rejectedSongs = 0
            throw DownloadsRefusedException("YouTube está rechazando todas las descargas")
        }
        rejectedSongs = 0
        return result
    }

    private companion object {
        const val MAX_REJECTED_SONGS = 2
    }
}
