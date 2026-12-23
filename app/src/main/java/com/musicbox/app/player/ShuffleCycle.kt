package com.musicbox.app.player

import com.musicbox.app.data.MusicTrack
import kotlin.random.Random

/** Remembers which tracks of a source were already played, so shuffle does not repeat them. */
internal class ShuffleCycle(private val random: Random = Random.Default) {
    var sourceType: String? = null
        private set
    var playlistId: String? = null
        private set
    private var playedIds: MutableSet<String>? = null

    /** Newline-separated form stored in the playback session. */
    val serializedPlayedIds: String? get() = playedIds?.joinToString("\n")

    fun restore(sourceType: String?, playlistId: String?, serializedPlayedIds: String?) {
        this.sourceType = sourceType
        this.playlistId = playlistId
        playedIds = serializedPlayedIds?.split('\n')?.filter(String::isNotBlank)?.toMutableSet()
    }

    fun reset() = restore(null, null, null)

    /** Starts or continues the cycle of a source, marking [alreadyPlayed] as played. */
    fun ensure(sourceType: String, playlistId: String?, sourceTracks: List<MusicTrack>, alreadyPlayed: Set<String>) {
        val sourceIds = sourceTracks.map { it.id }.toSet()
        val played = if (isSameSource(sourceType, playlistId)) {
            playedIds.orEmpty().filter { it in sourceIds }.toMutableSet()
        } else {
            mutableSetOf()
        }
        played.addAll(alreadyPlayed.filter { it in sourceIds })
        this.sourceType = sourceType
        this.playlistId = playlistId
        playedIds = played
    }

    /** Picks the next track and marks it as played. Call [ensure] first. */
    fun takeNext(sourceTracks: List<MusicTrack>, anchorId: String?, repeatAll: Boolean): MusicTrack? {
        if (sourceTracks.isEmpty()) return null
        var candidates = sourceTracks.filter { it.id !in playedIds.orEmpty() }
        if (candidates.isEmpty()) {
            if (!repeatAll) return null
            playedIds = mutableSetOf<String>().apply {
                anchorId?.takeIf { id -> sourceTracks.any { it.id == id } }?.let(::add)
            }
            candidates = sourceTracks.filter { it.id !in playedIds.orEmpty() }
            if (candidates.isEmpty()) candidates = sourceTracks
        }
        val next = candidates.random(random)
        playedIds?.add(next.id)
        return next
    }

    /** A plausible next track, without advancing the cycle. Used to preload artwork. */
    fun peek(
        sourceType: String,
        playlistId: String?,
        sourceTracks: List<MusicTrack>,
        alreadyPlayed: Set<String>,
        anchorId: String,
        repeatAll: Boolean,
    ): MusicTrack? {
        val inCycle = if (isSameSource(sourceType, playlistId)) playedIds.orEmpty() else emptySet()
        var candidates = sourceTracks.filter { it.id !in alreadyPlayed && it.id !in inCycle }
        if (candidates.isEmpty() && repeatAll) candidates = sourceTracks.filter { it.id != anchorId }
        return candidates.randomOrNull(random)
    }

    fun hasPlayedAll(sourceTracks: List<MusicTrack>, anchorId: String?): Boolean {
        val played = playedIds.orEmpty() + listOfNotNull(anchorId)
        return sourceTracks.all { it.id in played }
    }

    private fun isSameSource(sourceType: String, playlistId: String?) =
        this.sourceType == sourceType && this.playlistId == playlistId

    companion object {
        /** Tracks of a source that count as heard even though shuffle did not pick them. */
        fun consumedIds(
            state: PlaybackState,
            anchorId: String?,
            sourceTracks: List<MusicTrack>,
            sourceType: String,
            playlistId: String?,
        ): Set<String> {
            val sourceIds = sourceTracks.map { it.id }.toSet()
            return buildSet {
                anchorId?.takeIf { it in sourceIds }?.let(::add)
                if (state.currentSourceType == sourceType && state.currentSourcePlaylistId == playlistId) {
                    state.track?.id?.takeIf { it in sourceIds }?.let(::add)
                }
                state.queue.map { it.track.id }.filter { it in sourceIds }.forEach(::add)
            }
        }
    }
}
