package com.musicbox.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.musicbox.app.AppContainer
import com.musicbox.app.MusicBoxApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Entry point of the home screen widget: draws new copies and runs the buttons, also without the app open. */
class PlaybackWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = COMMANDS[intent.action]
        if (command == null) super.onReceive(context, intent) else runInBackground(context, command)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = runInBackground(context) {
        widget.draw(player.state.value.widgetContent(), widgetSettings.appearance.value)
    }

    private fun runInBackground(context: Context, work: suspend AppContainer.() -> Unit) {
        val container = (context.applicationContext as MusicBoxApplication).container
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                withTimeoutOrNull(TIME_LIMIT_MS) {
                    container.player.awaitRestored()
                    container.work()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.musicbox.app.widget.PLAY_PAUSE"
        const val ACTION_PREVIOUS = "com.musicbox.app.widget.PREVIOUS"
        const val ACTION_NEXT = "com.musicbox.app.widget.NEXT"
        const val ACTION_SHUFFLE = "com.musicbox.app.widget.SHUFFLE"
        const val ACTION_REPEAT = "com.musicbox.app.widget.REPEAT"
        const val ACTION_FAVORITE = "com.musicbox.app.widget.FAVORITE"

        /** Android gives a receiver ten seconds. */
        private const val TIME_LIMIT_MS = 8_000L

        /** The process may be frozen as soon as the receiver ends, so starting to play is waited for. */
        private const val PLAY_WAIT_MS = 3_000L

        private val COMMANDS: Map<String?, suspend AppContainer.() -> Unit> = mapOf(
            ACTION_PLAY_PAUSE to {
                val wasPlaying = player.state.value.isPlaying
                player.togglePlayback()
                withTimeoutOrNull(PLAY_WAIT_MS) { player.state.first { it.isPlaying != wasPlaying } }
            },
            ACTION_PREVIOUS to { player.skipToPrevious() },
            ACTION_NEXT to { player.skipToNext() },
            ACTION_SHUFFLE to { player.toggleShuffle() },
            ACTION_REPEAT to { player.cycleRepeatMode() },
            ACTION_FAVORITE to { player.state.value.track?.let { repository.setFavorite(it.id, !it.isFavorite) } },
        )
    }
}
