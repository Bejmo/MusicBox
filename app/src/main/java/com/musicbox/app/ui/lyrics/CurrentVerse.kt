package com.musicbox.app.ui.lyrics

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.musicbox.app.lyrics.LyricLine
import com.musicbox.app.lyrics.indexAt
import kotlinx.coroutines.flow.StateFlow

/** Shown where nobody sings. */
internal const val GAP_TEXT = "♪"

/** Index of the line that sounds, or -1. Readers recompose only when it changes, not with the position. */
@Composable
internal fun rememberCurrentLine(lines: List<LyricLine>, offsetMs: Long, position: StateFlow<Long>): State<Int> {
    val positionMs = position.collectAsState()
    return remember(lines, offsetMs, positionMs) { derivedStateOf { lines.indexAt(positionMs.value + offsetMs) } }
}

/** Only the line that sounds, for the full player. */
@Composable
internal fun CurrentVerse(lines: List<LyricLine>, offsetMs: Long, position: StateFlow<Long>, modifier: Modifier = Modifier) {
    val index by rememberCurrentLine(lines, offsetMs, position)
    val verse = lines.getOrNull(index)?.text.orEmpty().ifEmpty { GAP_TEXT }
    Crossfade(verse, modifier, animationSpec = tween(200), label = "current-verse") { text ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
