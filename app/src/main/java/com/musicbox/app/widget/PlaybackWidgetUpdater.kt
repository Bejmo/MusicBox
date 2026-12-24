package com.musicbox.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import com.musicbox.app.artwork.ArtworkLoader
import com.musicbox.app.player.LocalAudioPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps the placed widgets equal to the player state for as long as the process lives. */
class PlaybackWidgetUpdater(
    private val context: Context,
    private val settings: WidgetSettings,
    private val scope: CoroutineScope,
) {
    private val manager = AppWidgetManager.getInstance(context)
    private val provider = ComponentName(context, PlaybackWidgetProvider::class.java)

    fun follow(player: LocalAudioPlayer) {
        scope.launch {
            // The state is empty until then: drawing it would blank the widget for a moment.
            player.awaitRestored()
            combine(player.state.map { it.widgetContent() }.distinctUntilChanged(), settings.appearance, ::Pair)
                .collectLatest { (content, appearance) -> draw(content, appearance) }
        }
    }

    internal suspend fun draw(content: WidgetContent, appearance: WidgetAppearance) {
        if (manager.getAppWidgetIds(provider).isEmpty()) return
        val track = content.track
        if (track == null || appearance.hideCover && !appearance.coverColors) {
            push(content, appearance, null)
            return
        }
        // Loaded apart so that a slow network does not hold the next state back.
        val loading = scope.async { ArtworkLoader.load(context, track, WIDGET_COVER_DP) }
        val ready = withTimeoutOrNull(COVER_WAIT_MS) { loading.await() }
        push(content, appearance, ready)
        if (ready != null) return
        val late = loading.await() ?: ArtworkLoader.retry(context, track, WIDGET_COVER_DP) ?: return
        push(content, appearance, late)
    }

    private fun push(content: WidgetContent, appearance: WidgetAppearance, cover: Bitmap?) {
        manager.updateAppWidget(provider, playbackWidgetViews(context, content, appearance, cover))
    }

    private companion object {
        /** How long the previous song stays on screen waiting for the new cover. */
        const val COVER_WAIT_MS = 400L
    }
}
