package com.musicbox.app.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.musicbox.app.data.MusicTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlaybackState(
    val track: MusicTrack? = null,
    val isPlaying: Boolean = false,
)

class LocalAudioPlayer(context: Context) : Player.Listener {
    private val player = ExoPlayer.Builder(context.applicationContext).build()
    private val mutableState = MutableStateFlow(PlaybackState())
    val state = mutableState.asStateFlow()

    init {
        player.addListener(this)
    }

    fun play(track: MusicTrack) {
        val uri = Uri.fromFile(java.io.File(track.filePath))
        mutableState.value = PlaybackState(track, true)
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
    }

    fun togglePlayback() {
        if (player.isPlaying) player.pause() else player.play()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        mutableState.value = mutableState.value.copy(isPlaying = isPlaying)
    }

    fun release() {
        player.release()
    }
}
