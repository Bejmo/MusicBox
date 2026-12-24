package com.musicbox.app.ui.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.lyrics.LyricLine
import com.musicbox.app.lyrics.LyricsContent
import com.musicbox.app.lyrics.LyricsState
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.TransportButton
import com.musicbox.app.ui.player.rememberCoverColor
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs

private const val OFFSET_STEP_MS = 500L
private const val RESUME_FOLLOWING_MS = 3_000L
private val DimmedLine = Color.White.copy(alpha = 0.35f)

/** Whole lyrics over the rest of the app, with the line that sounds highlighted in the middle. */
@Composable
internal fun LyricsScreen(
    track: MusicTrack,
    lyrics: LyricsState,
    position: StateFlow<Long>,
    isPlaying: Boolean,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    actions: LyricsActions,
) {
    val coverColor = rememberCoverColor(track)
    val synced = lyrics.content as? LyricsContent.Synced
    var adjusting by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize()
            .drawBehind { drawRect(Brush.verticalGradient(listOf(coverColor.value, AppBackground))) }
            // Keeps touches from reaching the player underneath.
            .pointerInput(Unit) {},
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (synced != null) TextButton(onClick = { adjusting = !adjusting }) { Text("Desfase") }
            TransportButton(MusicBoxIcon.Close, "Cerrar la letra", actions.close)
        }
        if (synced != null && adjusting) OffsetControls(lyrics.offsetMs, actions)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            key(track.id) {
                when (val content = lyrics.content) {
                    is LyricsContent.Synced -> SyncedLyrics(content.lines, lyrics.offsetMs, position, onSeek)
                    is LyricsContent.Plain -> PlainLyrics(content.text)
                    LyricsContent.Searching -> Message("Buscando la letra…")
                    LyricsContent.Instrumental -> Message("Esta canción es instrumental")
                    LyricsContent.NotFound -> Message("No se ha encontrado la letra de esta canción", actions.retry)
                    LyricsContent.Unavailable -> Message("La letra aún no se ha podido buscar. Hace falta conexión a internet.", actions.retry)
                }
            }
        }
        Box(
            Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp).size(64.dp).clip(CircleShape)
                .background(AppAccent).clickable(onClick = onToggle)
                .semantics { contentDescription = if (isPlaying) "Pausar" else "Reproducir"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            MusicBoxIcon(if (isPlaying) MusicBoxIcon.Pause else MusicBoxIcon.Play, size = 30.dp)
        }
    }
}

@Composable
private fun SyncedLyrics(lines: List<LyricLine>, offsetMs: Long, position: StateFlow<Long>, onSeek: (Long) -> Unit) {
    val current by rememberCurrentLine(lines, offsetMs, position)
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    var following by remember { mutableStateOf(true) }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(dragged) {
        if (dragged) {
            following = false
        } else if (!following) {
            delay(RESUME_FOLLOWING_MS)
            following = true
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight
        LaunchedEffect(current, following, height) {
            if (!following) return@LaunchedEffect
            listState.center(current.coerceAtLeast(0), animate = placed)
            placed = true
        }
        // Half a screen of padding lets the first and last lines reach the middle.
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(vertical = height / 2)) {
            itemsIndexed(lines) { index, line ->
                val color by animateColorAsState(if (index == current) Color.White else DimmedLine, tween(250), label = "lyric-line")
                Text(
                    line.text.ifEmpty { GAP_TEXT },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = color,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(onClickLabel = "Ir a este verso") {
                            following = true
                            onSeek((line.timeMs - offsetMs).coerceAtLeast(0L))
                        }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                )
            }
        }
    }
}

/** Offsets are measured from the end of the top padding, which is the middle of the screen. */
private suspend fun LazyListState.center(index: Int, animate: Boolean) {
    fun distance(): Float? = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.let { it.offset + it.size / 2f }
    if (distance() == null) if (animate) animateScrollToItem(index) else scrollToItem(index)
    val distance = distance() ?: return
    if (animate) animateScrollBy(distance, tween(450)) else scrollBy(distance)
}

@Composable
private fun PlainLyrics(text: String) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("Letra sin sincronizar", style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, modifier = Modifier.padding(bottom = 16.dp))
        Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Message(text: String, onRetry: (() -> Unit)? = null) {
    Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Color.LightGray, textAlign = TextAlign.Center)
        if (onRetry != null) TextButton(onClick = onRetry, Modifier.padding(top = 8.dp)) { Text("Reintentar") }
    }
}

@Composable
private fun OffsetControls(offsetMs: Long, actions: LyricsActions) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(offsetLabel(offsetMs), style = MaterialTheme.typography.bodyMedium, color = Color.LightGray)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { actions.shift(-OFFSET_STEP_MS) }) { Text("−0,5 s") }
            TextButton(onClick = actions.resetOffset, enabled = offsetMs != 0L) { Text("Restablecer") }
            TextButton(onClick = { actions.shift(OFFSET_STEP_MS) }) { Text("+0,5 s") }
        }
    }
}

private fun offsetLabel(offsetMs: Long): String {
    val seconds = String.format(Locale.forLanguageTag("es"), "%.1f", abs(offsetMs) / 1_000f)
    return when {
        offsetMs > 0L -> "Letra adelantada $seconds s"
        offsetMs < 0L -> "Letra retrasada $seconds s"
        else -> "Letra sin desfase"
    }
}
