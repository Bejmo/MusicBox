package com.musicbox.app.player

import com.musicbox.app.data.MusicTrack
import kotlin.random.Random

/**
 * The shuffled order of a source and which of its tracks were already played, so that none repeats.
 * The order comes from [seed] alone: it can be shown beforehand and is the same after a restart, and
 * the tracks added to the source meanwhile get a place in it.
 */
internal class ShuffleCycle(private val random: Random = Random.Default) {
    var sourceType: String? = null
        private set
    var playlistId: String? = null
        private set
    var seed: Long = random.nextLong()
        private set
    private var playedIds: MutableSet<String>? = null

    /** Newline-separated form stored in the playback session. */
    val serializedPlayedIds: String? get() = playedIds?.joinToString("\n")

    /** Without a [seed], as in the sessions saved before it existed, the order is a new one. */
    fun restore(sourceType: String?, playlistId: String?, serializedPlayedIds: String?, seed: Long? = null) {
        this.sourceType = sourceType
        this.playlistId = playlistId
        playedIds = serializedPlayedIds?.split('\n')?.filter(String::isNotBlank)?.toMutableSet()
        this.seed = seed ?: random.nextLong()
    }

    fun reset() = restore(null, null, null)

    /** A list chosen by the user gets a new order, unless its cycle is already under way. */
    fun startSource(sourceType: String, playlistId: String?) {
        if (!isSameSource(sourceType, playlistId)) restore(sourceType, playlistId, "")
    }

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

    /**
     * Counts [trackId] as played, and also the tracks that came before it in [upcoming], which are
     * skipped. Starts a new cycle if this one was over. Call [ensure] first.
     */
    fun advanceTo(trackId: String, sourceTracks: List<MusicTrack>, anchorId: String?, repeatAll: Boolean) {
        val order = upcoming(sourceType ?: return, playlistId, sourceTracks, emptySet(), anchorId, repeatAll).map { it.id }
        val played = playedIds.orEmpty()
        if (repeatAll && sourceTracks.all { it.id in played }) {
            seed++
            playedIds = sourceTracks.filter { it.id == anchorId }.mapTo(mutableSetOf()) { it.id }
        }
        val counted = playedIds ?: mutableSetOf<String>().also { playedIds = it }
        counted.addAll(order.take(order.indexOf(trackId) + 1))
        counted.add(trackId)
    }

    /**
     * The tracks left in the cycle, in the order they will play. Once it is over, those of the next
     * one if [repeatAll]. It does not advance the cycle.
     */
    fun upcoming(
        sourceType: String,
        playlistId: String?,
        sourceTracks: List<MusicTrack>,
        alreadyPlayed: Set<String>,
        anchorId: String?,
        repeatAll: Boolean,
    ): List<MusicTrack> {
        val inCycle = if (isSameSource(sourceType, playlistId)) playedIds.orEmpty() else emptySet()
        val left = sourceTracks.filter { it.id !in alreadyPlayed && it.id !in inCycle }
        if (left.isNotEmpty() || !repeatAll) return left.sortedBy { rank(seed, it.id) }
        return sourceTracks.filter { it.id != anchorId }.ifEmpty { sourceTracks }.sortedBy { rank(seed + 1, it.id) }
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
        /** Place of a track in the order of [seed]: SplitMix64, so that close seeds give unrelated orders. */
        private fun rank(seed: Long, trackId: String): Long {
            var mixed = seed * 0x9E3779B97F4A7C15uL.toLong() + trackId.hashCode()
            mixed = (mixed xor (mixed ushr 30)) * 0xBF58476D1CE4E5B9uL.toLong()
            mixed = (mixed xor (mixed ushr 27)) * 0x94D049BB133111EBuL.toLong()
            return mixed xor (mixed ushr 31)
        }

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
