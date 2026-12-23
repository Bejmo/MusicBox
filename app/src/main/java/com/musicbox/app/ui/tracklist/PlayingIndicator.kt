package com.musicbox.app.ui.tracklist

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.theme.AppAccent

/** Height of each bar when paused, and the range and period it moves in while playing. */
private class Bar(val resting: Float, val low: Float, val high: Float, val periodMs: Int)

private val BARS = listOf(Bar(0.45f, 0.25f, 0.9f, 430), Bar(0.75f, 0.35f, 1f, 310), Bar(0.55f, 0.2f, 0.8f, 520))

/** Equalizer drawn over the cover of the current song. It only moves while [isPlaying]. */
@Composable
internal fun PlayingIndicator(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val levels = if (isPlaying) animatedLevels() else remember { BARS.map { mutableFloatStateOf(it.resting) } }
    Box(
        modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .semantics { contentDescription = if (isPlaying) "Reproduciendo" else "En pausa" },
        contentAlignment = Alignment.Center,
    ) {
        // Levels are read while drawing, so the animation does not recompose the row.
        Canvas(Modifier.size(18.dp)) {
            val barWidth = size.width / 5f
            levels.forEachIndexed { index, level ->
                val height = size.height * level.value
                drawRect(AppAccent, Offset(index * barWidth * 2f, size.height - height), Size(barWidth, height))
            }
        }
    }
}

@Composable
private fun animatedLevels(): List<State<Float>> {
    val transition = rememberInfiniteTransition(label = "equalizer")
    return BARS.map { bar ->
        transition.animateFloat(
            initialValue = bar.low,
            targetValue = bar.high,
            animationSpec = infiniteRepeatable(tween(bar.periodMs, easing = LinearEasing), RepeatMode.Reverse),
            label = "equalizer-bar",
        )
    }
}
