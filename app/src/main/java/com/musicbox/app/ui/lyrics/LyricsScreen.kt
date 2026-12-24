package com.musicbox.app.ui.lyrics

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import com.musicbox.app.ui.player.drawCoverGradient
import com.musicbox.app.ui.player.rememberCoverColor
import com.musicbox.app.ui.theme.AppAccent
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
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
    // The navigation bar or the keyboard, whichever is taller. Read only while drawing, as it moves with the keyboard.
    val safeDrawing = WindowInsets.safeDrawing
    val synced = lyrics.content as? LyricsContent.Synced
    var adjusting by remember { mutableStateOf(false) }
    val lines = remember(lyrics.content) {
        when (val content = lyrics.content) {
            is LyricsContent.Synced -> content.lines.map { it.text }
            is LyricsContent.Plain -> content.text.lines()
            else -> emptyList()
        }
    }
    val search = remember(track.id, lines) { LyricsSearchState(lines) }
    // Goes before the one that closes the lyrics.
    BackHandler(enabled = search.active) { search.close() }
    Column(
        Modifier.fillMaxSize()
            .drawBehind { drawCoverGradient(coverColor.value, statusBar.toFloat(), safeDrawing.getBottom(this).toFloat()) }
            // Keeps touches from reaching the player underneath.
            .pointerInput(Unit) {},
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (synced != null) TextButton(onClick = { adjusting = !adjusting }) { Text("Desfase") }
        }
        if (synced != null && adjusting) OffsetControls(lyrics.offsetMs, actions)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            key(track.id) {
                when (val content = lyrics.content) {
                    is LyricsContent.Synced -> SyncedLyrics(content.lines, lyrics.offsetMs, position, search, onSeek)
                    is LyricsContent.Plain -> PlainLyrics(lines, search)
                    LyricsContent.Searching -> Message("Buscando la letra…")
                    LyricsContent.Instrumental -> Message("Esta canción es instrumental")
                    LyricsContent.NotFound -> Message("No se ha encontrado la letra de esta canción", actions.retry)
                    LyricsContent.Unavailable -> Message("La letra aún no se ha podido buscar. Hace falta conexión a internet.", actions.retry)
                }
            }
        }
        if (search.active) LyricsSearchBar(search)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (lines.isNotEmpty()) {
                TransportButton(MusicBoxIcon.Search, "Buscar en la letra", { if (search.active) search.close() else search.open() })
            } else {
                // As wide as the button, to keep the play button in the middle.
                Spacer(Modifier.size(58.dp))
            }
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(AppAccent).clickable(onClick = onToggle)
                    .semantics { contentDescription = if (isPlaying) "Pausar" else "Reproducir"; role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                MusicBoxIcon(if (isPlaying) MusicBoxIcon.Pause else MusicBoxIcon.Play, size = 30.dp)
            }
            TransportButton(MusicBoxIcon.Close, "Cerrar la letra", actions.close)
        }
    }
}

@Composable
private fun SyncedLyrics(
    lines: List<LyricLine>,
    offsetMs: Long,
    position: StateFlow<Long>,
    search: LyricsSearchState,
    onSeek: (Long) -> Unit,
) {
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
        val found = search.currentLine
        LaunchedEffect(found, height) { if (found != null) listState.center(found, animate = true) }
        LaunchedEffect(current, following, height, search.active) {
            if (!following || search.active) return@LaunchedEffect
            listState.center(current.coerceAtLeast(0), animate = placed)
            placed = true
        }
        // Half a screen of padding lets the first and last lines reach the middle.
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(vertical = height / 2)) {
            itemsIndexed(lines) { index, line ->
                val color by animateColorAsState(if (index == current) Color.White else DimmedLine, tween(250), label = "lyric-line")
                Text(
                    highlightLyrics(line.text.ifEmpty { GAP_TEXT }, search.query),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = color,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(onClickLabel = "Ir a este verso") {
                            following = true
                            search.close()
                            onSeek((line.timeMs - offsetMs).coerceAtLeast(0L))
                        }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                )
            }
        }
    }
}

/** Brings the line to the middle of the screen. */
private suspend fun LazyListState.center(index: Int, animate: Boolean) {
    fun distance(): Float? = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        ?.let { it.offset + it.size / 2f - (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f }
    if (distance() == null) if (animate) animateScrollToItem(index) else scrollToItem(index)
    val distance = distance() ?: return
    if (animate) animateScrollBy(distance, tween(450)) else scrollBy(distance)
}

@Composable
private fun PlainLyrics(lines: List<String>, search: LyricsSearchState) {
    val listState = rememberLazyListState()
    val found = search.currentLine
    // The notice is the first item of the list.
    LaunchedEffect(found) { if (found != null) listState.center(found + 1, animate = true) }
    LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)) {
        item {
            Text("Letra sin sincronizar", style = MaterialTheme.typography.bodyMedium, color = Color.LightGray, modifier = Modifier.padding(bottom = 16.dp))
        }
        items(lines) { Text(highlightLyrics(it, search.query), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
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
