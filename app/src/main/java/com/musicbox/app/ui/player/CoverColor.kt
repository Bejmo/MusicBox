package com.musicbox.app.ui.player

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.scale
import com.musicbox.app.artwork.ArtworkLoader
import com.musicbox.app.artwork.darkenForText
import com.musicbox.app.artwork.dominantColor
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.ui.components.LARGE_ARTWORK_DECODE_DP
import com.musicbox.app.ui.components.cachedArtwork
import com.musicbox.app.ui.theme.AppBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SAMPLE_SIZE = 32
private val coverColors = LruCache<String, Color>(128)

/** Darkened dominant color of the cover, fading from the previous one when the track changes. */
@Composable
internal fun rememberCoverColor(track: MusicTrack): State<Color> {
    val context = LocalContext.current
    val key = ArtworkLoader.cacheKey(track, LARGE_ARTWORK_DECODE_DP)
    val target by produceState(coverColors.get(key) ?: AppBackground, key) {
        value = coverColors.get(key) ?: run {
            val bitmap = cachedArtwork(track, LARGE_ARTWORK_DECODE_DP)
                ?: ArtworkLoader.load(context, track, LARGE_ARTWORK_DECODE_DP)
                ?: run {
                    value = AppBackground
                    ArtworkLoader.retry(context, track, LARGE_ARTWORK_DECODE_DP)
                }
            val color = bitmap?.let { withContext(Dispatchers.Default) { colorOf(it) } }
            color?.also { coverColors.put(key, it) } ?: AppBackground
        }
    }
    return animateColorAsState(target, tween(450), label = "cover-color")
}

private fun colorOf(bitmap: Bitmap): Color? {
    val sample = bitmap.scale(SAMPLE_SIZE, SAMPLE_SIZE)
    val pixels = IntArray(SAMPLE_SIZE * SAMPLE_SIZE)
    sample.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
    if (sample !== bitmap) sample.recycle()
    return dominantColor(pixels)?.let { Color(darkenForText(it)) }
}
