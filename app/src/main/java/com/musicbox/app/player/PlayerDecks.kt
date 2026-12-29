package com.musicbox.app.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.download.AudioStreams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Two players that take turns, like the decks of a DJ, because one alone cannot play two songs at once.
 * [player] has the current song, and only it is listened to. The other one waits with the next song or
 * lets the previous one fade out. Main thread only.
 */
@UnstableApi
internal class PlayerDecks(
    private val context: Context,
    private val streams: AudioStreams,
    private val scope: CoroutineScope,
    private val listener: Player.Listener,
) {
    private class Deck(val player: ExoPlayer, val bassCut: BassCutProcessor) {
        fun empty() {
            player.stop()
            player.clearMediaItems()
            reset()
        }

        fun reset() {
            player.volume = 1f
            bassCut.bass = 1f
        }
    }

    private data class Waiting(val track: MusicTrack, val mode: TransitionMode)

    private var current = createDeck().also { it.player.addListener(listener) }

    /** Not created until a transition needs it. */
    private var other: Deck? = null
    private var waiting: Waiting? = null
    private var fade: Job? = null
    private val followers = mutableListOf<(ExoPlayer) -> Unit>()

    val player: ExoPlayer get() = current.player
    var isFading = false
        private set

    /** Tells [follower] when [player] is another one. */
    fun follow(follower: (ExoPlayer) -> Unit) {
        followers += follower
    }

    /** Leaves the next song loaded and silent in the other deck, from [startMs]. */
    fun prepare(track: MusicTrack, mode: TransitionMode, item: MediaItem, startMs: Long) {
        if (isFading) return
        val deck = otherDeck()
        waiting = Waiting(track, mode)
        deck.player.playWhenReady = false
        deck.player.volume = 0f
        deck.bassCut.bass = if (mode == TransitionMode.MIX) 0f else 1f
        deck.player.setMediaItem(item, startMs)
        deck.player.prepare()
    }

    fun hasPrepared(track: MusicTrack, mode: TransitionMode) = waiting == Waiting(track, mode)

    fun isReady() = waiting != null && other?.player?.playbackState == Player.STATE_READY

    fun discardPrepared() {
        if (waiting == null) return
        waiting = null
        other?.empty()
    }

    /** Starts the prepared song while the current one goes away in [lengthMs]. */
    fun crossfade(lengthMs: Long) {
        val mix = waiting?.mode == TransitionMode.MIX
        val (outgoing, incoming) = swap()
        startFade(outgoing, lengthMs) { progress ->
            outgoing.player.volume = SongTransition.outgoingVolume(progress)
            incoming.player.volume = SongTransition.incomingVolume(progress)
            if (mix) {
                incoming.bassCut.bass = SongTransition.incomingBass(progress)
                outgoing.bassCut.bass = 1f - incoming.bassCut.bass
            }
        }
        incoming.player.play()
        followers.forEach { it(player) }
    }

    /** Lets the current song go away in [lengthMs] while [load] puts another one in the other deck. */
    fun replace(lengthMs: Long, load: () -> Unit) {
        // Lower than usual if it was still coming in.
        val volume = player.volume
        settle()
        val (outgoing, _) = swap()
        startFade(outgoing, lengthMs) { outgoing.player.volume = volume * (1f - it) }
        load()
        followers.forEach { it(player) }
    }

    /** Leaves only the current song, at full volume. */
    fun settle() {
        fade?.cancel()
        isFading = false
        waiting = null
        other?.empty()
        current.reset()
    }

    /** The song that fades out pauses and goes on with the current one. */
    fun onPlayWhenReadyChanged(playWhenReady: Boolean) {
        if (isFading) other?.player?.playWhenReady = playWhenReady
    }

    private fun swap(): Pair<Deck, Deck> {
        val outgoing = current
        val incoming = otherDeck()
        outgoing.player.removeListener(listener)
        incoming.player.addListener(listener)
        current = incoming
        other = outgoing
        waiting = null
        return outgoing to incoming
    }

    /** Follows the position of the song that ends, which stands still while it is paused. */
    private fun startFade(outgoing: Deck, lengthMs: Long, apply: (Float) -> Unit) {
        isFading = true
        val fromMs = outgoing.player.currentPosition
        apply(0f)
        fade = scope.launch {
            var progress = 0f
            while (progress < 1f) {
                delay(FADE_STEP_MS)
                // Without audio left there is nothing to wait for.
                val sounding = outgoing.player.playbackState == Player.STATE_READY
                progress = if (!sounding) 1f else ((outgoing.player.currentPosition - fromMs).toFloat() / lengthMs).coerceIn(0f, 1f)
                apply(progress)
            }
            settle()
        }
    }

    private fun otherDeck() = other ?: createDeck().also { other = it }

    private fun createDeck(): Deck {
        val bassCut = BassCutProcessor()
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .setAudioProcessors(arrayOf(bassCut))
                    .build()
        }
        val player = ExoPlayer.Builder(
            context,
            renderers,
            // The files of the library go through the default source, and the rest through the other one.
            DefaultMediaSourceFactory(DefaultDataSource.Factory(context) { StreamDataSource(streams) }),
        ).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false,
            )
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_NETWORK)
        }
        return Deck(player, bassCut)
    }

    private companion object {
        const val FADE_STEP_MS = 30L
    }
}
