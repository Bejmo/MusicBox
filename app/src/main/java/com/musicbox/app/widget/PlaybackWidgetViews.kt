package com.musicbox.app.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.musicbox.app.MainActivity
import com.musicbox.app.R
import com.musicbox.app.artwork.cropArtworkToSquare
import com.musicbox.app.artwork.dominantColor
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.player.RepeatMode

internal const val WIDGET_COVER_DP = 76
private const val COVER_RADIUS_DP = 11

/** What the widget shows of the player. */
internal data class WidgetContent(
    val track: MusicTrack?,
    val isPlaying: Boolean,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode,
)

internal fun PlaybackState.widgetContent() = WidgetContent(track, isPlaying, shuffleEnabled, repeatMode)

/** Draws the widget. Without [interactive] nothing reacts to touches, as the settings preview needs. */
internal fun playbackWidgetViews(
    context: Context,
    content: WidgetContent,
    appearance: WidgetAppearance,
    cover: Bitmap?,
    interactive: Boolean = true,
): RemoteViews {
    val colors = appearance.resolve(cover?.takeIf { appearance.coverColors }?.let(::coverColor))
    val views = RemoteViews(context.packageName, R.layout.widget_playback)
    val track = content.track

    fun visible(id: Int, visible: Boolean) = views.setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)
    fun tint(id: Int, color: Int) {
        views.setInt(id, "setColorFilter", withAlpha(color, 0xFF))
        views.setInt(id, "setImageAlpha", color ushr 24)
    }
    fun icon(id: Int, drawable: Int, color: Int, description: String) {
        views.setImageViewResource(id, drawable)
        views.setContentDescription(id, description)
        tint(id, color)
    }
    fun line(id: Int, text: String?, color: Int) {
        visible(id, !text.isNullOrBlank())
        views.setTextViewText(id, text)
        views.setTextColor(id, color)
    }

    visible(R.id.widget_background, colors.background ushr 24 != 0)
    tint(R.id.widget_background, colors.background)

    visible(R.id.widget_cover, !appearance.hideCover)
    if (!appearance.hideCover) {
        views.setImageViewBitmap(R.id.widget_cover, cover?.let { roundedCover(context, it) } ?: logo(context, colors.primary))
    }

    line(R.id.widget_title, track?.title ?: "MusicBox", colors.primary)
    line(R.id.widget_artist, track?.artist, colors.secondary)
    line(R.id.widget_album, track?.album, colors.secondary)
    line(R.id.widget_year, track?.year?.toString(), colors.secondary)

    val favorite = track?.isFavorite == true
    visible(R.id.widget_favorite, track != null)
    icon(
        R.id.widget_favorite,
        if (favorite) R.drawable.ic_widget_heart_filled else R.drawable.ic_widget_heart,
        colors.primary,
        if (favorite) "Quitar de favoritas" else "Añadir a favoritas",
    )
    tint(R.id.widget_settings, colors.primary)
    icon(
        R.id.widget_shuffle,
        R.drawable.ic_widget_shuffle,
        if (content.shuffleEnabled) colors.primary else colors.secondary,
        if (content.shuffleEnabled) "Desactivar aleatorio" else "Activar aleatorio",
    )
    tint(R.id.widget_previous, colors.primary)
    icon(
        R.id.widget_play,
        if (content.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        colors.primary,
        if (content.isPlaying) "Pausar" else "Reproducir",
    )
    tint(R.id.widget_next, colors.primary)
    when (content.repeatMode) {
        RepeatMode.OFF -> icon(R.id.widget_repeat, R.drawable.ic_widget_repeat_off, colors.secondary, "Sin repetición")
        RepeatMode.ALL -> icon(R.id.widget_repeat, R.drawable.ic_widget_repeat, colors.primary, "Repetir todo")
        RepeatMode.ONE -> icon(R.id.widget_repeat, R.drawable.ic_widget_repeat_one, colors.primary, "Repetir una")
    }

    if (interactive) setActions(context, views)
    return views
}

private fun setActions(context: Context, views: RemoteViews) {
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    fun open(id: Int, activity: Class<*>) = views.setOnClickPendingIntent(
        id,
        PendingIntent.getActivity(context, 0, Intent(context, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags),
    )
    open(R.id.widget_root, MainActivity::class.java)
    open(R.id.widget_settings, WidgetSettingsActivity::class.java)
    mapOf(
        R.id.widget_favorite to PlaybackWidgetProvider.ACTION_FAVORITE,
        R.id.widget_shuffle to PlaybackWidgetProvider.ACTION_SHUFFLE,
        R.id.widget_previous to PlaybackWidgetProvider.ACTION_PREVIOUS,
        R.id.widget_play to PlaybackWidgetProvider.ACTION_PLAY_PAUSE,
        R.id.widget_next to PlaybackWidgetProvider.ACTION_NEXT,
        R.id.widget_repeat to PlaybackWidgetProvider.ACTION_REPEAT,
    ).forEach { (id, action) ->
        // Foreground, so that the system does not hold the touch back behind other broadcasts.
        val intent = Intent(context, PlaybackWidgetProvider::class.java).setAction(action)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        views.setOnClickPendingIntent(id, PendingIntent.getBroadcast(context, 0, intent, flags))
    }
}

private fun coverColor(cover: Bitmap): Int? {
    val small = cover.scale(32, 32)
    return dominantColor(IntArray(32 * 32).also { small.getPixels(it, 0, 32, 0, 0, 32, 32) })
}

private fun roundedCover(context: Context, cover: Bitmap): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (WIDGET_COVER_DP * density).toInt()
    val square = cropArtworkToSquare(cover).scale(size, size)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    return createBitmap(size, size).also {
        val radius = COVER_RADIUS_DP * density
        Canvas(it).drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), radius, radius, paint)
    }
}

private fun logo(context: Context, color: Int): Bitmap? {
    val drawable = context.getDrawable(R.drawable.widget_logo)?.mutate() ?: return null
    drawable.setTint(color)
    drawable.setBounds(0, 0, drawable.intrinsicWidth, drawable.intrinsicHeight)
    return createBitmap(drawable.intrinsicWidth, drawable.intrinsicHeight).also { drawable.draw(Canvas(it)) }
}
