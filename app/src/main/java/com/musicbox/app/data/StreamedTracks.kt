package com.musicbox.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * The songs that are played from YouTube without being in the library, with their lists and lyrics. They are only
 * kept while the app is running. Main thread only.
 */
class StreamedTracks {
    private val tracks = HashMap<String, MusicTrack>()
    private val playlists = HashMap<String, List<MusicTrack>>()
    private val lyrics = MutableStateFlow<Map<String, TrackLyrics>>(emptyMap())

    operator fun get(trackId: String): MusicTrack? = tracks[trackId]

    fun add(track: MusicTrack) {
        tracks[track.id] = track
    }

    fun addPlaylist(id: String, content: List<MusicTrack>) {
        content.forEach(::add)
        playlists[id] = content
    }

    fun playlist(id: String?): List<MusicTrack> = playlists[id].orEmpty()

    fun lyrics(trackId: String): TrackLyrics? = lyrics.value[trackId]

    fun observeLyrics(trackId: String): Flow<TrackLyrics?> = lyrics.map { it[trackId] }.distinctUntilChanged()

    fun saveLyrics(found: TrackLyrics) = lyrics.update { it + (found.trackId to found) }

    fun changeLyrics(trackId: String, change: (TrackLyrics) -> TrackLyrics) = lyrics.update { all ->
        all[trackId]?.let { all + (trackId to change(it)) } ?: all
    }

    /** Hands over the lyrics of a song that is now in the library. */
    fun takeLyrics(trackId: String): TrackLyrics? = lyrics(trackId)?.also { lyrics.update { all -> all - trackId } }
}
