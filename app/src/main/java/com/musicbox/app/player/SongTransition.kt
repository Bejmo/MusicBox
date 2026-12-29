package com.musicbox.app.player

import com.musicbox.app.data.MusicTrack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class TransitionMode {
    /** One song after the other, without a gap. */
    NONE,

    /** The end of a song sounds over the start of the next one. */
    CROSSFADE,

    /** The same without the silences of both songs, and with the bass of only one of them at a time. */
    MIX,
}

/** Where a song is heard: the rest, before and after, is silence. */
data class AudioEdges(val startMs: Long, val endMs: Long)

/** When and how two songs overlap. */
internal object SongTransition {
    /** With less than this left, the next song just follows. */
    const val SHORTEST_MS = 500L

    /** The songs of an album that follow each other may be joined on purpose, and a repeated one is not mixed with itself. */
    fun suits(step: NextStep, current: MusicTrack, next: MusicTrack, shuffled: Boolean): Boolean {
        if (step !is NextStep.Queued && step !is NextStep.FromSource) return false
        if (current.id == next.id) return false
        val album = current.album.trim()
        val sameAlbum = album.isNotEmpty() && album != "Local audio" && album == next.album.trim()
        return shuffled || !sameAlbum
    }

    /** The part of the current song that overlaps with the next one, which never takes more than a third of either. */
    fun overlap(seconds: Int, durationMs: Long, nextDurationMs: Long, edges: AudioEdges?): LongRange? {
        val endMs = edges?.endMs?.coerceAtMost(durationMs) ?: durationMs
        val shortest = if (nextDurationMs > 0L) minOf(endMs, nextDurationMs) else endMs
        val lengthMs = minOf(seconds * 1_000L, shortest / 3)
        return if (lengthMs < SHORTEST_MS) null else (endMs - lengthMs)..endMs
    }

    /** The volume of the song that ends. Both curves add up to the same loudness all the way. */
    fun outgoingVolume(progress: Float): Float = cos(progress.coerceIn(0f, 1f) * PI.toFloat() / 2)

    fun incomingVolume(progress: Float): Float = sin(progress.coerceIn(0f, 1f) * PI.toFloat() / 2)

    /** The bass of the song that starts, from 0 to 1. It is swapped halfway, and the other song has the rest. */
    fun incomingBass(progress: Float): Float = ((progress - 0.4f) / 0.2f).coerceIn(0f, 1f)
}
