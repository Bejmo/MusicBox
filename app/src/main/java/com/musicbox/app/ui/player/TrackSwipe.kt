package com.musicbox.app.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.player.TrackNeighbors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Longest wait for a skip to change the track when it is not known what follows. */
private const val SKIP_WAIT_MS = 300L

/** The same once the neighbour is already in place: only a skip that fails goes back. */
private const val NEIGHBOR_WAIT_MS = 1_000L

/** The threshold is in widths: the default one would end the slide with a visible jump. */
private val SLIDE_SPRING = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.0005f)

private data class Slide(val track: MusicTrack, val entryId: String, val slot: Int)

/**
 * Tracks side by side in a strip, one per slot. [scroll], in widths, is the only thing that moves,
 * so a drag, its release and the slide to the new track are one continuous movement.
 * Without [slideOnChange], a track that changes without a swipe is replaced where it is.
 */
@Stable
private class TrackStrip(first: Slide, private val slideOnChange: Boolean, private val scope: CoroutineScope) {
    val scroll = Animatable(first.slot.toFloat())
    var current by mutableStateOf(first)
        private set
    var outgoing by mutableStateOf<Slide?>(null)
        private set
    var width = 1f
    private var dragging = false
    private var dragStart = 0f
    private var releaseVelocity: Float? = null
    private var slideJob: Job? = null
    private var slideTarget = first.slot
    private var waitJob: Job? = null

    fun startDrag() {
        waitJob?.cancel()
        slideJob?.cancel()
        releaseVelocity = null
        dragging = true
        // Already out of sight: its place is for the neighbour.
        outgoing?.let { if (abs(it.slot - scroll.value) >= 1f) outgoing = null }
        dragStart = scroll.value
    }

    fun dragBy(delta: Float) {
        scope.launch { scroll.snapTo(scroll.value - delta / width) }
    }

    /** Pixels the finger has moved the strip; negative is to the left. */
    fun dragOffset(): Float = (dragStart - scroll.value) * width

    /**
     * Ends a drag at [velocity] pixels per second. A skip slides on to the neighbour at once, without
     * waiting for the player to change the track.
     */
    fun release(velocity: Float, skip: Skip?, neighbors: TrackNeighbors?) {
        dragging = false
        releaseVelocity = -velocity / width
        val known = neighbors?.takeIf { it.entryId == current.entryId }
        val neighbor = if (skip == Skip.NEXT) known?.next else known?.previous
        // Nothing on that side: the queue ends here.
        if (skip == null || (known != null && neighbor == null)) return settle()
        if (neighbor != null) slideTo(current.slot + if (skip == Skip.NEXT) 1 else -1)
        waitJob = scope.launch {
            delay(if (neighbor != null) NEIGHBOR_WAIT_MS else SKIP_WAIT_MS)
            releaseVelocity = null
            settle()
        }
    }

    fun show(track: MusicTrack, entryId: String, backward: Boolean) {
        if (entryId == current.entryId) {
            current = current.copy(track = track)
            return
        }
        // Still waiting after a release: the change comes from that swipe.
        val swiped = dragging || waitJob?.isActive == true
        if (!slideOnChange && !swiped) {
            current = Slide(track, entryId, current.slot)
            return
        }
        outgoing = current
        current = Slide(track, entryId, current.slot + if (backward) -1 else 1)
        if (!dragging) settle()
    }

    /** What is in the strip: the current track and one at each side, ready to be dragged into view. */
    fun slides(neighbors: TrackNeighbors?): List<Slide> {
        val known = neighbors?.takeIf { it.entryId == current.entryId }
        val sides = listOfNotNull(
            known?.previous?.let { Slide(it, "", current.slot - 1) },
            known?.next?.let { Slide(it, "", current.slot + 1) },
        )
        // While a track is still leaving, it keeps its place.
        return listOfNotNull(outgoing) + sides.filter { it.slot != outgoing?.slot } + current
    }

    private fun settle() {
        waitJob?.cancel()
        slideTo(current.slot)
    }

    private fun slideTo(slot: Int) {
        // Already on its way there: starting again would hold it for a frame.
        if (slideJob?.isActive == true && slideTarget == slot) return
        slideJob?.cancel()
        slideTarget = slot
        val velocity = releaseVelocity ?: scroll.velocity
        releaseVelocity = null
        slideJob = scope.launch {
            scroll.animateTo(slot.toFloat(), SLIDE_SPRING, velocity)
            outgoing = null
        }
    }
}

/**
 * Shows [content] for the current track. It follows horizontal swipes, which bring the previous or
 * next one of [neighbors] into view and skip to it, and slides sideways whenever the track changes
 * or, without [slideOnChange], only when a swipe changes it.
 * It draws outside its bounds: clip it where something is next to it.
 */
@Composable
internal fun SwipeableTrack(
    playback: PlaybackState,
    neighbors: TrackNeighbors?,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    slideOnChange: Boolean = true,
    content: @Composable (MusicTrack) -> Unit,
) {
    val track = playback.track ?: return
    val entryId = playback.thread.getOrNull(playback.threadCursor)?.entryId ?: track.id
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    val scope = rememberCoroutineScope()
    val strip = remember { TrackStrip(Slide(track, entryId, slot = 0), slideOnChange, scope) }
    val currentActions by rememberUpdatedState(actions)
    LaunchedEffect(entryId, track) {
        val backward = isBackwardChange(playback.thread.map { it.entryId }, playback.threadCursor, strip.current.entryId)
        strip.show(track, entryId, backward)
    }
    Box(
        modifier.onSizeChanged { strip.width = it.width.coerceAtLeast(1).toFloat() }.draggable(
            state = rememberDraggableState(strip::dragBy),
            orientation = Orientation.Horizontal,
            onDragStarted = { strip.startDrag() },
            onDragStopped = { velocity ->
                val skip = swipeSkip(strip.dragOffset(), velocity, threshold)
                strip.release(velocity, skip, neighbors)
                when (skip) {
                    Skip.NEXT -> currentActions.next()
                    Skip.PREVIOUS -> currentActions.previous()
                    null -> Unit
                }
            },
        ),
        contentAlignment = Alignment.Center,
    ) {
        strip.slides(neighbors).forEach { slide ->
            // A neighbour keeps its key when it becomes the current track, so its cover is not built again.
            key(slide.slot, slide.track.id) {
                // Read in the layer, so a moving strip neither recomposes nor lays out again.
                Box(
                    Modifier.fillMaxWidth().graphicsLayer { translationX = (slide.slot - strip.scroll.value) * size.width }
                        .then(if (slide.slot == strip.current.slot) Modifier else Modifier.clearAndSetSemantics {}),
                    contentAlignment = Alignment.Center,
                ) { content(slide.track) }
            }
        }
    }
}
