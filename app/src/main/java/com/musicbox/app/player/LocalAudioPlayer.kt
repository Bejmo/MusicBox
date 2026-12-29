package com.musicbox.app.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.musicbox.app.artwork.NotificationArtworkLoader
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.download.AudioStreams
import com.musicbox.app.download.StreamFailedException
import com.musicbox.app.youtube.VideoUnavailableException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

/**
 * The app's single audio player: [PlayerDecks] plus queue, shuffle, repeat, sleep timer and persistence.
 * Queue and shuffle rules live in [PlaybackQueue], [ShuffleCycle] and [SourceOrder];
 * this class applies their results to the engine and publishes [state]. Main thread only.
 */
@OptIn(UnstableApi::class)
class LocalAudioPlayer(
    context: Context,
    private val repository: MusicLibraryRepository,
    streams: AudioStreams,
    private val transitions: TransitionSettings,
) : Player.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val decks = PlayerDecks(context.applicationContext, streams, scope, this)

    /** The one with the current song: another one after each transition. */
    private val player: ExoPlayer get() = decks.player
    private val edges = AudioEdgesReader(scope)
    private val mutableState = MutableStateFlow(PlaybackState())
    val state = mutableState.asStateFlow()
    private val mutablePosition = MutableStateFlow(0L)

    /** Position in the current track, apart from [state] so that only the progress bars follow it. */
    val position = mutablePosition.asStateFlow()

    private val mutableFailures = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Why a song could not be played, to tell the user. */
    val failures = mutableFailures.asSharedFlow()

    private val audioFocus = AudioFocusController(context.applicationContext) { player }
    private val sessionStore = PlaybackSessionStore(context.applicationContext, repository)
    private val serviceConnection = PlaybackServiceConnection(context.applicationContext)
    private val artwork = NotificationArtworkLoader(context.applicationContext)
    private val shuffle = ShuffleCycle()

    private val restorationComplete = CompletableDeferred<Unit>()
    private var startTrackJob: Job? = null
    private var artworkJob: Job? = null
    private var advancing = false

    /** Songs in a row that YouTube does not offer. */
    private var skippedInRow = 0

    /** The second item of the player, which follows the current one without a gap. */
    private var preload: Preload? = null
    private var preloadJob: Job? = null

    /** True while the track in [state] is not in the player yet. */
    private var loadPending = false

    init {
        scope.launch {
            try {
                restoreSession()
            } catch (error: Exception) {
                Log.e(TAG, "Could not restore saved playback state", error)
            } finally {
                restorationComplete.complete(Unit)
                startPositionPersistence()
                startPositionUpdates()
                startFollowingLibrary()
                startPreloading()
            }
        }
    }

    internal fun mediaSessionPlayer(): ExoPlayer = player

    /** Tells when [mediaSessionPlayer] is another one. */
    internal fun followSessionPlayer(follower: (Player) -> Unit) = decks.follow(follower)

    /** Waits until the saved session is loaded. Commands that arrive with the process, like the widget's, need it. */
    suspend fun awaitRestored() = restorationComplete.await()

    /** Starts the media session, which otherwise waits for the first song to play. */
    suspend fun connectSession() = serviceConnection.ensureReady()

    // --- Playback commands ---

    fun playNow(track: MusicTrack, sourceType: String = PlaybackSource.LIBRARY, sourcePlaylistId: String? = null) {
        // Before the state changes, so that what is decided from it already has the new order.
        if (mutableState.value.shuffleEnabled) shuffle.startSource(sourceType, sourcePlaylistId)
        playCurrent(PlaybackQueue.play(mutableState.value, QueuedTrack(track, sourceType, sourcePlaylistId)))
        if (mutableState.value.shuffleEnabled) {
            scope.launch {
                val sourceTracks = repository.sourceTracks(sourceType, sourcePlaylistId)
                shuffle.ensure(sourceType, sourcePlaylistId, sourceTracks, setOf(track.id))
                persist()
            }
        }
    }

    fun togglePlayback() {
        if (player.isPlaying || mutableState.value.isLoading) {
            player.pause()
            audioFocus.abandon()
        } else if (player.currentMediaItem != null) {
            scope.launch {
                serviceConnection.ensureReady()
                if (player.currentMediaItem == null || !audioFocus.request()) return@launch
                // After a failure it has to load again.
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }
    }

    /** Pauses and releases the engine, keeping the song and its position for the next time play is pressed. */
    fun stop() {
        player.pause()
        audioFocus.abandon()
        decks.settle()
        player.stop()
        persist()
    }

    fun seekTo(positionMs: Long) {
        val current = mutableState.value
        val duration = player.duration.takeIf { it > 0L } ?: current.track?.durationMs ?: 0L
        val target = positionMs.coerceIn(0L, duration.coerceAtLeast(0L))
        player.seekTo(target)
        mutablePosition.value = target
        persist(positionMs = target)
    }

    /** One jump of a held previous or next button; never leaves the current song. */
    fun seekBy(offsetMs: Long) {
        val track = mutableState.value.track ?: return
        // Until the new song loads, the player still reports the old one.
        if (loadPending) return
        val duration = player.duration.takeIf { it > 0L } ?: track.durationMs
        if (duration > 0L) seekTo(seekStepTarget(player.currentPosition, offsetMs, duration))
    }

    fun skipToNext() {
        advance(fromNaturalEnd = false)
    }

    /** Always goes to the previous song, however far into the current one. */
    fun skipToPrevious() {
        val current = mutableState.value
        // The current track was deleted: the cursor already rests on the one before it.
        if (current.track == null) {
            if (PlaybackQueue.current(current) != null) playCurrent(current)
            return
        }
        PlaybackQueue.back(current)?.let {
            playCurrent(it)
            return
        }
        val first = PlaybackQueue.current(current)
        if (first == null || current.shuffleEnabled) {
            seekTo(0L)
            return
        }
        scope.launch {
            val source = repository.sourceTracks(first.sourceType, first.sourcePlaylistId)
            val latest = mutableState.value
            if (PlaybackQueue.current(latest)?.entryId != first.entryId) return@launch
            val previous = SourceOrder.previous(source, first.track.id, latest.repeatMode == RepeatMode.ALL)
            if (previous == null || previous.id == first.track.id) {
                seekTo(0L)
            } else {
                playCurrent(PlaybackQueue.prepend(latest, QueuedTrack(previous, first.sourceType, first.sourcePlaylistId)))
            }
        }
    }

    fun cycleRepeatMode() {
        val current = mutableState.value
        mutableState.value = current.copy(repeatMode = current.repeatMode.next())
        persist()
    }

    fun toggleShuffle() {
        val current = mutableState.value
        val enabled = !current.shuffleEnabled
        mutableState.value = current.copy(shuffleEnabled = enabled)
        if (!enabled) {
            shuffle.reset()
            persist()
            return
        }
        scope.launch {
            val after = PlaybackQueue.afterSource(mutableState.value)
            val type = after?.sourceType ?: PlaybackSource.LIBRARY
            val sourceTracks = repository.sourceTracks(type, after?.sourcePlaylistId)
            ensureShuffleCycle(mutableState.value, sourceTracks, type, after?.sourcePlaylistId)
            persist()
        }
    }

    fun setSleepTimer(mode: SleepTimerMode, deadlineMs: Long? = null) {
        if (mode == SleepTimerMode.OFF) {
            cancelSleepTimer()
            return
        }
        if (mode in setOf(SleepTimerMode.AFTER_DURATION, SleepTimerMode.AT_TIME) && deadlineMs == null) return
        mutableState.value = mutableState.value.copy(sleepTimerMode = mode, sleepTimerDeadlineMs = deadlineMs)
        persist()
    }

    fun cancelSleepTimer() {
        mutableState.value = mutableState.value.copy(sleepTimerMode = SleepTimerMode.OFF, sleepTimerDeadlineMs = null)
        persist()
    }

    // --- Queue ---

    fun playNext(track: MusicTrack, sourceType: String, sourcePlaylistId: String? = null) {
        val item = QueuedTrack(track, sourceType, sourcePlaylistId)
        editQueue { PlaybackQueue.playNext(it, item) }
    }

    fun enqueue(track: MusicTrack, sourceType: String, sourcePlaylistId: String? = null) {
        val item = QueuedTrack(track, sourceType, sourcePlaylistId)
        editQueue { PlaybackQueue.enqueue(it, item) }
    }

    /** Plays a pending entry; the others stay pending. */
    fun playQueueItem(entryId: String) {
        playCurrent(PlaybackQueue.select(mutableState.value, entryId) ?: return)
    }

    /** Jumps to one of the tracks that follow the queue, skipping those before it. The queue stays. */
    fun playUpcoming(shown: UpcomingTracks, index: Int) {
        shown.thread.getOrNull(index)?.let { entry ->
            playCurrent(PlaybackQueue.goTo(mutableState.value, entry.entryId) ?: return)
            return
        }
        val trackId = shown.source.getOrNull(index - shown.thread.size)?.id ?: return
        scope.launch {
            val source = repository.sourceTracks(shown.sourceType, shown.sourcePlaylistId)
            val track = source.firstOrNull { it.id == trackId } ?: return@launch
            val current = mutableState.value
            val item = QueuedTrack(track, shown.sourceType, shown.sourcePlaylistId)
            val anchorId = PlaybackQueue.afterSource(current)?.track?.id
            playCurrent(commit(NextStep.FromSource(item, anchorId, source), current) ?: return@launch)
        }
    }

    fun removeFromQueue(entryId: String) = editQueue { PlaybackQueue.remove(it, entryId) }

    fun moveInQueue(entryId: String, offset: Int) = editQueue { PlaybackQueue.move(it, entryId, offset) }

    fun clearQueue() = editQueue { PlaybackQueue.clear(it) }

    /** Undoes a removal from the pending queue. Tracks deleted meanwhile stay out. */
    fun restoreToQueue(before: List<QueuedTrack>, entryIds: Set<String>) {
        scope.launch {
            val existing = before.filter { it.entryId in entryIds && repository.findTrack(it.track.id) != null }
                .mapTo(HashSet()) { it.entryId }
            editQueue { PlaybackQueue.putBack(it, before, existing) }
        }
    }

    /** Applies a change to the pending tracks, waiting for the saved queue to be loaded. */
    private fun editQueue(change: (PlaybackState) -> PlaybackState?) {
        if (!restorationComplete.isCompleted) {
            scope.launch {
                restorationComplete.await()
                editQueue(change)
            }
            return
        }
        mutableState.value = change(mutableState.value) ?: return
        persist(includeQueue = true)
    }

    /** Removes deleted tracks from thread and queue, stopping playback if one of them is playing. */
    fun forgetTracks(trackIds: Set<String>) {
        val current = mutableState.value
        val currentTrackDeleted = current.track?.id in trackIds
        if (!currentTrackDeleted && (current.thread + current.queue + listOfNotNull(current.sourceAnchor)).none { it.track.id in trackIds }) return
        if (currentTrackDeleted) {
            player.pause()
            audioFocus.abandon()
            decks.settle()
            player.clearMediaItems()
            preload = null
        }
        val remaining = PlaybackQueue.forget(current, trackIds)
        if (currentTrackDeleted) mutablePosition.value = 0L
        mutableState.value = if (currentTrackDeleted) remaining.copy(track = null, isPlaying = false) else remaining
        persist(includeQueue = true)
    }

    /**
     * Playlist synchronization and removal delete tracks that are still in the thread, and metadata
     * edits leave the state holding old copies.
     */
    private fun startFollowingLibrary() {
        scope.launch {
            var known = emptySet<String>()
            repository.tracks.collect { tracks ->
                val ids = tracks.mapTo(HashSet()) { it.id }
                forgetTracks(known - ids)
                known = ids
                refreshTracks(tracks)
                refreshPreload()
            }
        }
        scope.launch { repository.allPlaylistLinks.collect { refreshPreload() } }
    }

    private fun refreshTracks(tracks: List<MusicTrack>) {
        val current = mutableState.value
        val refreshed = PlaybackQueue.refresh(current, tracks.associateBy { it.id })
        if (refreshed === current) return
        mutableState.value = refreshed
        val old = current.track ?: return
        val track = refreshed.track ?: return
        val notificationChanged = old.title != track.title || old.artist != track.artist ||
            old.album != track.album || old.year != track.year || old.artworkUri != track.artworkUri
        if (!notificationChanged || player.currentMediaItem?.mediaId != track.id) return
        // From where it was loaded, even if it has just been downloaded, so playback goes on while the metadata changes.
        val item = mediaItemFor(track, artwork.cached(track), artwork.uriFor(track)).buildUpon()
            .setUri(player.currentMediaItem?.localConfiguration?.uri)
            .build()
        player.replaceMediaItem(player.currentMediaItemIndex, item)
        loadNotificationArtwork(track)
    }

    // --- Automatic advance ---

    private fun advance(fromNaturalEnd: Boolean) {
        if (advancing) return
        advancing = true
        scope.launch {
            try {
                val step = planStep(fromNaturalEnd) ?: return@launch
                val current = mutableState.value
                when (step) {
                    NextStep.Replay -> {
                        player.seekTo(0L)
                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        player.play()
                        mutablePosition.value = 0L
                        mutableState.value = current.copy(isPlaying = true)
                        persist(positionMs = 0L)
                    }
                    NextStep.SleepStop -> stopForSleepTimer()
                    NextStep.End -> {
                        // Its playlist was deleted while it played: it goes away with it.
                        current.track?.id?.takeIf(repository::isOrphan)?.let {
                            forgetTracks(setOf(it))
                            return@launch
                        }
                        player.pause()
                        audioFocus.abandon()
                        player.seekTo(0L)
                        mutablePosition.value = 0L
                        mutableState.value = mutableState.value.copy(isPlaying = false)
                        persist(positionMs = 0L)
                    }
                    else -> playCurrent(commit(step, current) ?: return@launch)
                }
            } finally {
                advancing = false
            }
        }
    }

    /** Decides what follows the current track. Null if something else started while loading the source. */
    private suspend fun planStep(naturalEnd: Boolean): NextStep? {
        val current = mutableState.value
        val source = if (PlaybackQueue.next(current) == null) {
            val after = PlaybackQueue.afterSource(current)
            repository.sourceTracks(after?.sourceType ?: PlaybackSource.LIBRARY, after?.sourcePlaylistId)
        } else {
            emptyList()
        }
        val latest = mutableState.value
        if (latest.thread != current.thread || latest.threadCursor != current.threadCursor) return null
        if (latest.sourceAnchor != current.sourceAnchor) return null
        return NextStep.decide(latest, naturalEnd, source, shuffle)
    }

    /** The state once [step] is taken, counting a shuffle pick as played. */
    private fun commit(step: NextStep, current: PlaybackState): PlaybackState? = when (step) {
        is NextStep.Queued -> PlaybackQueue.next(current)
        is NextStep.FromSource -> {
            if (current.shuffleEnabled) {
                ensureShuffleCycle(current, step.source, step.item.sourceType, step.item.sourcePlaylistId)
                shuffle.advanceTo(step.item.track.id, step.source, step.anchorId, current.repeatMode == RepeatMode.ALL)
            }
            PlaybackQueue.play(current, step.item)
        }
        NextStep.Replay -> current
        NextStep.SleepStop, NextStep.End -> null
    }

    // --- Gapless preload ---

    private data class Preload(val step: NextStep, val track: MusicTrack, val inputs: PlanInputs)

    /** The parts of the state that decide what follows the current track. */
    private data class PlanInputs(
        val thread: List<QueuedTrack>,
        val threadCursor: Int,
        val queue: List<QueuedTrack>,
        val sourceAnchor: QueuedTrack?,
        val repeatMode: RepeatMode,
        val shuffleEnabled: Boolean,
        val sleepTimerMode: SleepTimerMode,
    )

    private fun PlaybackState.planInputs() =
        PlanInputs(thread, threadCursor, queue, sourceAnchor, repeatMode, shuffleEnabled, sleepTimerMode)

    private fun startPreloading() {
        scope.launch {
            state.map { it.planInputs() }.distinctUntilChanged().collect { inputs ->
                // Removed at once: an outdated item must not start while the new one is decided.
                if (preload?.inputs != inputs) dropPreload()
                refreshPreload()
            }
        }
    }

    /** Decides again what follows and makes the player's second item match it. */
    private fun refreshPreload() {
        preloadJob?.cancel()
        preloadJob = scope.launch {
            val step = planStep(naturalEnd = true) ?: return@launch
            val current = mutableState.value
            val playing = current.track ?: return@launch
            // An ended player is left to [advance]; load() and STATE_READY come back here.
            if (loadPending || player.playbackState == Player.STATE_ENDED) return@launch
            if (player.currentMediaItem?.mediaId != playing.id) return@launch
            val track = when (step) {
                is NextStep.Queued -> step.item.track
                is NextStep.FromSource -> step.item.track
                NextStep.Replay -> playing
                NextStep.SleepStop, NextStep.End -> null
            }?.takeIf { it.playsFromYouTube || File(it.filePath).exists() }
            if (track == null) {
                dropPreload()
                return@launch
            }
            val unchanged = preload?.track == track
            if (!unchanged) dropPreload()
            preload = Preload(step, track, current.planInputs())
            if (!unchanged) player.addMediaItem(mediaItemFor(track, artwork.cached(track), artwork.uriFor(track)))
            val data = artwork.load(track) ?: return@launch
            if (preload?.track != track || player.mediaItemCount < 2) return@launch
            player.replaceMediaItem(1, player.getMediaItemAt(1).withArtwork(data))
        }
    }

    private fun dropPreload() {
        preload = null
        decks.discardPrepared()
        if (player.mediaItemCount > 1) player.removeMediaItems(1, player.mediaItemCount)
    }

    /** The player moved on to the preloaded item by itself: catch the state up with it. */
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
        if (player.currentMediaItemIndex == 0) return
        val planned = preload ?: return
        preload = null
        decks.discardPrepared()
        player.removeMediaItems(0, player.currentMediaItemIndex)
        followPlayer(planned.step)
    }

    /** Catches the state up with the player, which already has the song of [step]. */
    private fun followPlayer(step: NextStep) {
        val next = commit(step, mutableState.value) ?: return
        val track = PlaybackQueue.current(next)?.track ?: return
        shuffle.markPlayed(track.id)
        mutablePosition.value = 0L
        mutableState.value = next.copy(track = track, isPlaying = player.playWhenReady)
        persist(positionMs = 0L, includeQueue = true)
        loadNotificationArtwork(track)
        // Repeating one track leaves the inputs as they were, so ask again explicitly.
        refreshPreload()
    }

    // --- Transitions ---

    /** Loads the next song in the other deck near the end of the current one, and starts it over it when it is time. */
    private fun updateTransition() {
        if (!player.isPlaying || decks.isFading || loadPending || advancing) return
        val current = mutableState.value
        val mode = transitions.mode.value
        val planned = preload
        val track = current.track
        if (
            mode == TransitionMode.NONE || planned == null || track == null || player.currentMediaItem?.mediaId != track.id ||
            !SongTransition.suits(planned.step, track, planned.track, current.shuffleEnabled)
        ) {
            decks.discardPrepared()
            return
        }
        val mix = mode == TransitionMode.MIX
        if (mix) edges.keep(track, planned.track)
        val durationMs = player.duration.takeIf { it > 0L } ?: return
        val overlap = SongTransition.overlap(
            transitions.seconds.value,
            durationMs,
            planned.track.durationMs,
            if (mix) edges.of(track) else null,
        ) ?: return
        val position = player.currentPosition
        val leftMs = overlap.last - position
        if (position < overlap.first - PREPARE_AHEAD_MS || leftMs < SongTransition.SHORTEST_MS) return
        if (!decks.hasPrepared(planned.track, mode)) {
            val startMs = if (mix) edges.of(planned.track)?.startMs ?: 0L else 0L
            val item = mediaItemFor(planned.track, artwork.cached(planned.track), artwork.uriFor(planned.track))
            decks.prepare(planned.track, mode, item, startMs)
        } else if (position >= overlap.first && decks.isReady()) {
            startTransition(planned.step, leftMs)
        }
    }

    private fun startTransition(step: NextStep, lengthMs: Long) {
        // The song that ends must not go on with the next one too.
        preload = null
        if (player.mediaItemCount > 1) player.removeMediaItems(1, player.mediaItemCount)
        decks.crossfade(lengthMs)
        followPlayer(step)
        // It was ready before anyone listened to it.
        skippedInRow = 0
        learnDuration()
    }

    private fun stopForSleepTimer() {
        player.pause()
        audioFocus.abandon()
        val position = player.currentPosition.coerceAtLeast(0L)
        mutablePosition.value = position
        mutableState.value = mutableState.value.copy(
            isPlaying = false,
            sleepTimerMode = SleepTimerMode.OFF,
            sleepTimerDeadlineMs = null,
        )
        persist(positionMs = position)
    }

    private fun ensureShuffleCycle(state: PlaybackState, sourceTracks: List<MusicTrack>, type: String, playlistId: String?) {
        shuffle.ensure(type, playlistId, sourceTracks, ShuffleCycle.consumedIds(state, sourceTracks, type, playlistId))
    }

    /** Previous and next tracks, so their covers can be loaded and shown before they are needed. */
    suspend fun trackNeighbors(): TrackNeighbors? {
        val current = mutableState.value
        val currentTrack = current.track ?: return null
        val entry = PlaybackQueue.current(current) ?: return null
        val repeatAll = current.repeatMode == RepeatMode.ALL

        val previousTrack = current.thread.getOrNull(current.threadCursor - 1)?.track
            ?: if (current.shuffleEnabled) {
                null
            } else {
                val source = repository.sourceTracks(entry.sourceType, entry.sourcePlaylistId)
                SourceOrder.previous(source, currentTrack.id, repeatAll)?.takeIf { it.id != currentTrack.id }
            }

        // The same decision as the next button, so a shuffle pick matches what will play.
        val nextTrack = when (val step = planStep(naturalEnd = false)) {
            is NextStep.Queued -> step.item.track
            is NextStep.FromSource -> step.item.track.takeIf { it.id != currentTrack.id }
            else -> null
        }

        return TrackNeighbors(entry.entryId, previousTrack, nextTrack)
    }

    /** What follows the pending tracks, to list it. Null without a track. */
    suspend fun upcomingTracks(): UpcomingTracks? {
        val current = mutableState.value
        if (current.track == null) return null
        val after = PlaybackQueue.afterSource(current)
        val source = repository.sourceTracks(after?.sourceType ?: PlaybackSource.LIBRARY, after?.sourcePlaylistId)
        return UpcomingTracks.of(current, source, shuffle)
    }

    // --- Engine ---

    /** Publishes [next] and starts the thread entry under its cursor. */
    private fun playCurrent(next: PlaybackState) {
        val track = PlaybackQueue.current(next)?.track ?: return
        shuffle.markPlayed(track.id)
        mutablePosition.value = 0L
        // Before publishing the state: the old track must not move on while the new one loads.
        loadPending = true
        dropPreload()
        mutableState.value = next.copy(track = track, isPlaying = true, isLoading = track.playsFromYouTube)
        startTrackJob?.cancel()
        startTrackJob = scope.launch {
            serviceConnection.ensureReady()
            if (mutableState.value.track?.id != track.id) return@launch
            if (!audioFocus.request()) {
                loadPending = false
                player.pause()
                mutableState.value = mutableState.value.copy(isPlaying = false, isLoading = false)
                persist()
                return@launch
            }
            if (transitions.mode.value != TransitionMode.NONE && player.isPlaying) {
                decks.replace(SKIP_FADE_MS) { load(track) }
            } else {
                decks.settle()
                load(track)
            }
            player.playWhenReady = true
            loadNotificationArtwork(track)
        }
        persist(positionMs = 0L, includeQueue = true)
    }

    private fun load(track: MusicTrack, startPositionMs: Long = 0L) {
        player.setMediaItem(mediaItemFor(track, artwork.cached(track), artwork.uriFor(track)))
        if (startPositionMs > 0L) player.seekTo(startPositionMs)
        player.prepare()
        preload = null
        loadPending = false
        refreshPreload()
    }

    private fun loadNotificationArtwork(track: MusicTrack) {
        artworkJob?.cancel()
        if (artwork.uriFor(track) == null) return
        artworkJob = scope.launch {
            val data = artwork.load(track) ?: return@launch
            val currentItem = player.currentMediaItem ?: return@launch
            if (currentItem.mediaId != track.id || mutableState.value.track?.id != track.id) return@launch
            player.replaceMediaItem(player.currentMediaItemIndex, currentItem.withArtwork(data))
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        mutableState.value = mutableState.value.copy(isPlaying = isPlaying)
        persist()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        decks.onPlayWhenReadyChanged(playWhenReady)
        audioFocus.onPlayWhenReadyChanged(playWhenReady)
        updateLoading()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) advance(fromNaturalEnd = true)
        if (playbackState == Player.STATE_READY) {
            skippedInRow = 0
            learnDuration()
            if (preload == null) refreshPreload()
        }
        updateLoading()
    }

    /** Only for the songs of YouTube: those of the library load at once, and showing it would be a flicker. */
    private fun updateLoading() {
        if (loadPending) return
        val current = mutableState.value
        val loading = current.track?.playsFromYouTube == true && player.playWhenReady && player.playbackState == Player.STATE_BUFFERING
        if (loading != current.isLoading) mutableState.value = current.copy(isLoading = loading)
    }

    /** YouTube does not always tell how long a song is before it is played. */
    private fun learnDuration() {
        val track = mutableState.value.track ?: return
        if (!track.isStreamed || track.durationMs > 0L || player.duration <= 0L) return
        if (player.currentMediaItem?.mediaId != track.id) return
        mutableState.value = PlaybackQueue.refresh(mutableState.value, mapOf(track.id to track.copy(durationMs = player.duration)))
    }

    override fun onPlayerError(error: PlaybackException) {
        Log.e(TAG, "Playback failed", error)
        val failure = generateSequence<Throwable>(error) { it.cause }.filterIsInstance<StreamFailedException>().firstOrNull()
        val current = mutableState.value
        // It was the next song: it is told when its turn comes, which is now.
        if (failure != null && failure.videoId != current.track?.id) {
            advance(fromNaturalEnd = true)
            return
        }
        mutableState.value = current.copy(isPlaying = false, isLoading = false)
        mutableFailures.tryEmit(failure?.message ?: "No se ha podido reproducir la canción")
        // One that YouTube does not offer must not stop its playlist. Anything else would also fail with the next one.
        if (failure?.cause is VideoUnavailableException && skippedInRow++ < MAX_SKIPPED) {
            advance(fromNaturalEnd = false)
        } else {
            audioFocus.abandon()
        }
    }

    // --- Persistence ---

    private suspend fun restoreSession() {
        val (restored, positionMs) = sessionStore.restore(shuffle)
        mutableState.value = restored
        mutablePosition.value = positionMs
        // Rewrites the rows so their positions match the restored cursor.
        persist(positionMs = positionMs, includeQueue = true)
        val track = restored.track ?: return
        if (!track.playsFromYouTube && !File(track.filePath).exists()) return
        load(track, positionMs)
        player.playWhenReady = false
        loadNotificationArtwork(track)
    }

    fun checkpointPlaybackState() {
        if (!restorationComplete.isCompleted) return
        persist(includeQueue = true)
    }

    private fun persist(positionMs: Long = player.currentPosition, includeQueue: Boolean = false) {
        val snapshot = mutableState.value
        scope.launch {
            sessionStore.save(snapshot, positionMs, shuffle, includeQueue)
            val latest = mutableState.value
            repository.pruneReleasedTracks(latest.queue.mapTo(HashSet()) { it.track.id } + setOfNotNull(latest.track?.id))
        }
    }

    private fun startPositionPersistence() {
        scope.launch {
            while (true) {
                delay(1_000)
                persist()
            }
        }
    }

    /** Publishes the position, fires time-based sleep timers and starts the transitions. */
    private fun startPositionUpdates() {
        scope.launch {
            while (true) {
                delay(250L)
                val current = mutableState.value
                val deadline = current.sleepTimerDeadlineMs
                if (deadline != null && System.currentTimeMillis() >= deadline) {
                    stopForSleepTimer()
                    continue
                }
                updateTransition()
                mutablePosition.value = if (mutableState.value.track == null) 0L else player.currentPosition.coerceAtLeast(0L)
            }
        }
    }

    private companion object {
        const val TAG = "LocalAudioPlayer"
        const val MAX_SKIPPED = 5

        /** Enough to have the next song ready, also from YouTube. */
        const val PREPARE_AHEAD_MS = 10_000L
        const val SKIP_FADE_MS = 400L
    }
}
