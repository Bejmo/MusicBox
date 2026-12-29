package com.musicbox.app.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player

/** Owns Android audio focus: pauses when another app takes it and resumes when it comes back. */
internal class AudioFocusController(context: Context, private val currentPlayer: () -> Player) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val player get() = currentPlayer()
    private var held = false
    private var resumeAfterGain = false
    private var pausingForFocusLoss = false

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener(::onFocusChange, Handler(Looper.getMainLooper()))
        .build()

    fun request(): Boolean {
        if (held) return true
        held = audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        resumeAfterGain = false
        return held
    }

    fun abandon() {
        resumeAfterGain = false
        if (held) audioManager.abandonAudioFocusRequest(request)
        held = false
    }

    /** Forward of [Player.Listener.onPlayWhenReadyChanged]. */
    fun onPlayWhenReadyChanged(playWhenReady: Boolean) {
        if (playWhenReady && !request()) {
            player.pause()
        } else if (!playWhenReady && !pausingForFocusLoss) {
            abandon()
        }
    }

    private fun onFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                held = true
                val shouldResume = resumeAfterGain
                resumeAfterGain = false
                if (shouldResume) player.play()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                resumeAfterGain = player.playWhenReady
                held = false
                pauseKeepingFocusState()
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeAfterGain = false
                held = false
                pauseKeepingFocusState()
            }
        }
    }

    private fun pauseKeepingFocusState() {
        pausingForFocusLoss = true
        player.pause()
        pausingForFocusLoss = false
    }
}
