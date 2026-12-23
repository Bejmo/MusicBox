package com.musicbox.app.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.musicbox.app.MainActivity
import com.musicbox.app.MusicBoxApplication
import com.musicbox.app.R

@UnstableApi
class MusicPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val playback = (application as MusicBoxApplication).container.player
        val previousCommand = SessionCommand(ACTION_PREVIOUS, Bundle.EMPTY)
        val nextCommand = SessionCommand(ACTION_NEXT, Bundle.EMPTY)
        val previousButton = CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setDisplayName("Anterior")
            .setSessionCommand(previousCommand)
            .setSlots(CommandButton.SLOT_BACK)
            .build()
        val nextButton = CommandButton.Builder(CommandButton.ICON_NEXT)
            .setDisplayName("Siguiente")
            .setSessionCommand(nextCommand)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_music_notification)
            },
        )
        mediaSession = MediaSession.Builder(this, playback.mediaSessionPlayer())
            .setSessionActivity(openApp)
            .setMediaButtonPreferences(listOf(previousButton, nextButton))
            .setCallback(PlaybackSessionCallback(playback, previousCommand, nextCommand))
            .build()
        Log.i(TAG, "Media session ready")
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private class PlaybackSessionCallback(
        private val playback: LocalAudioPlayer,
        private val previousCommand: SessionCommand,
        private val nextCommand: SessionCommand,
    ) : MediaSession.Callback {
        override fun onConnectAsync(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.ConnectionResult> {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(previousCommand)
                .add(nextCommand)
                .build()
            // The player's second item is only a preload: no controller may see it or skip to it
            // past the app's own rules.
            val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                .removeAll(
                    Player.COMMAND_GET_TIMELINE,
                    Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                )
                .build()
            return Futures.immediateFuture(
                MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                    .setAvailableSessionCommands(commands)
                    .setAvailablePlayerCommands(playerCommands)
                    .build(),
            )
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_PREVIOUS -> playback.skipToPrevious()
                ACTION_NEXT -> playback.skipToNext()
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    companion object {
        private const val TAG = "MusicPlaybackService"
        const val ACTION_PREVIOUS = "com.musicbox.app.action.PREVIOUS"
        const val ACTION_NEXT = "com.musicbox.app.action.NEXT"
    }
}
