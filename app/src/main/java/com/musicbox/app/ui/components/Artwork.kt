package com.musicbox.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.musicbox.app.artwork.ArtworkLoader
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.ui.theme.AppAccent

/** Decode size used for covers shown bigger than [LARGE_ARTWORK_MIN_DP]. */
internal const val LARGE_ARTWORK_DECODE_DP = 640

/** Decode size used for the covers of lists and the mini player: the biggest they are shown at. */
internal const val SMALL_ARTWORK_DECODE_DP = 52
private const val LARGE_ARTWORK_MIN_DP = 100

/** The cover in memory at [decodeDp] or, failing that, at the other size. */
internal fun cachedArtwork(track: MusicTrack, decodeDp: Int): Bitmap? {
    val otherDp = if (decodeDp == LARGE_ARTWORK_DECODE_DP) SMALL_ARTWORK_DECODE_DP else LARGE_ARTWORK_DECODE_DP
    return ArtworkLoader.cached(ArtworkLoader.cacheKey(track, decodeDp))
        ?: ArtworkLoader.cached(ArtworkLoader.cacheKey(track, otherDp))
}

@Composable
internal fun Artwork(track: MusicTrack, sizeDp: Int, corner: Dp = if (sizeDp > LARGE_ARTWORK_MIN_DP) 28.dp else 12.dp) {
    val context = LocalContext.current
    val large = sizeDp > LARGE_ARTWORK_MIN_DP
    val decodeDp = if (large) LARGE_ARTWORK_DECODE_DP else SMALL_ARTWORK_DECODE_DP
    val cacheKey = ArtworkLoader.cacheKey(track, decodeDp)
    val artwork by produceState(cachedArtwork(track, decodeDp), cacheKey) {
        // A new key (edited cover) keeps the old image only until the new one is read.
        cachedArtwork(track, decodeDp)?.let { value = it }
        val loaded = ArtworkLoader.load(context, track, decodeDp)
        value = loaded ?: cachedArtwork(track, decodeDp)
        if (loaded == null) ArtworkLoader.retry(context, track, decodeDp)?.let { value = it }
    }
    val artworkImage = remember(artwork) { artwork?.asImageBitmap() }
    Surface(
        modifier = Modifier.size(sizeDp.dp),
        color = Color(0xFF34343A),
        shape = RoundedCornerShape(corner),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (artworkImage != null) {
                Image(
                    bitmap = artworkImage,
                    contentDescription = "Carátula de ${track.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text("♫", style = if (large) MaterialTheme.typography.displayLarge else MaterialTheme.typography.headlineMedium, color = AppAccent)
            }
        }
    }
}
