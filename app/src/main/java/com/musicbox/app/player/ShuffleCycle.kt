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

    /** Pick handed out by [peek] and not played yet, so that asking again gives the same one. */
    private var reserved: Triple<String, String?, String>? = null

    /** Newline-separated form stored in the playback session. */
    val serializedPlayedIds: String? get() = playedIds?.joinToString("\n")

    fun restore(sourceType: String?, playlistId: String?, serializedPlayedIds: String?) {
        this.sourceType = sourceType
        this.playlistId = playlistId
        playedIds = serializedPlayedIds?.split('\n')?.filter(String::isNotBlank)?.toMutableSet()
        reserved = null
    }

    fun reset() = restore(null, null, null)

    /** Counts a track that was played without shuffle picking it. */
    fun markPlayed(trackId: String) {
        playedIds?.add(trackId)
    }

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
        val next = candidates.firstOrNull { it.id == reserved?.third } ?: candidates.random(random)
        reserved = null
        playedIds?.add(next.id)
        return next
    }

    /** The track [takeNext] will pick, without advancing the cycle. Used to preload it. */
    fun peek(
        sourceType: String,
        playlistId: String?,
        sourceTracks: List<MusicTrack>,
        alreadyPlayed: Set<String>,
        anchorId: String?,
        repeatAll: Boolean,
    ): MusicTrack? {
        val inCycle = if (isSameSource(sourceType, playlistId)) playedIds.orEmpty() else emptySet()
        var candidates = sourceTracks.filter { it.id !in alreadyPlayed && it.id !in inCycle }
        if (candidates.isEmpty() && repeatAll) {
            candidates = sourceTracks.filter { it.id != anchorId }.ifEmpty { sourceTracks }
        }
        val key = reserved?.takeIf { it.first == sourceType && it.second == playlistId }
        val next = candidates.firstOrNull { it.id == key?.third } ?: candidates.randomOrNull(random)
        reserved = next?.let { Triple(sourceType, playlistId, it.id) }
        return next
    }

    /** Whether nothing would be left to play after [ensure], without changing the cycle. */
    fun hasPlayedAll(
        sourceType: String,
        playlistId: String?,
        sourceTracks: List<MusicTrack>,
        alreadyPlayed: Set<String>,
        anchorId: String?,
    ): Boolean {
        val inCycle = if (isSameSource(sourceType, playlistId)) playedIds.orEmpty() else emptySet()
        val played = inCycle + alreadyPlayed + listOfNotNull(anchorId)
        return sourceTracks.all { it.id in played }
    }

    private fun isSameSource(sourceType: String, playlistId: String?) =
        this.sourceType == sourceType && this.playlistId == playlistId

    companion object {
        /** Tracks of a source that count as heard even though shuffle did not pick them. */
        fun consumedIds(
            state: PlaybackState,
            sourceTracks: List<MusicTrack>,
            sourceType: String,
            playlistId: String?,
        ): Set<String> {
            val sourceIds = sourceTracks.map { it.id }.toSet()
            return buildSet {
                state.thread.lastOrNull()?.track?.id?.let(::add)
                PlaybackQueue.current(state)
                    ?.takeIf { it.sourceType == sourceType && it.sourcePlaylistId == playlistId }
                    ?.let { add(it.track.id) }
                state.queue.forEach { add(it.track.id) }
            }.filterTo(mutableSetOf()) { it in sourceIds }
        }
    }
}
