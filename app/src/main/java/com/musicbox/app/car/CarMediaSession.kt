package com.musicbox.app.car

import android.content.Context
import android.support.v4.media.session.MediaSessionCompat
import androidx.annotation.OptIn
import androidx.core.os.bundleOf
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import com.musicbox.app.AppContainer
import com.musicbox.app.car.screens.CarPlayer
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.UUID

/**
 * Keeps a media session for the car until it is cancelled. It is apart from the session of
 * MusicPlaybackService so that the lyrics stay out of the phone notification.
 */
@OptIn(UnstableApi::class)
internal suspend fun runCarMediaSession(
    context: Context,
    container: AppContainer,
    player: CarPlayer,
    buttons: Flow<List<CommandButton>>,
    toggleLyrics: () -> Unit = {},
    onReady: (MediaSessionCompat.Token) -> Unit,
) = coroutineScope {
    val session = MediaSession.Builder(context, player)
        .setId("car-${UUID.randomUUID()}")
        .setCallback(CarSessionCallback(container.player, container.repository, container.playRequests, this, toggleLyrics))
        .build()
    // Media3 only publishes the buttons of the car if a controller like this one accepts them.
    val controller = MediaController.Builder(context, session.token)
        .setConnectionHints(bundleOf(MediaController.KEY_MEDIA_NOTIFICATION_CONTROLLER_FLAG to true))
        .buildAsync()
    try {
        onReady(MediaSessionCompat.Token.fromToken(session.platformToken))
        buttons.distinctUntilChanged().collect { session.setMediaButtonPreferences(it) }
    } finally {
        MediaController.releaseFuture(controller)
        session.release()
    }
}
