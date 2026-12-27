package com.musicbox.app.download

/**
 * POSTPONED requests are set aside until the user goes on with them. FAILED ones are finished: they stay only to show
 * and retry what could not be downloaded.
 */
enum class RequestStatus { WAITING, RUNNING, POSTPONED, FAILED }

/** A video or playlist to download, with the tracks it still has to fetch. */
data class DownloadRequest(
    /** YouTube ID of the playlist or video, or source ID of a Spotify playlist, so the same one is never queued twice. */
    val id: String,
    val sourceUrl: String,
    val isPlaylist: Boolean,
    /** Empty until it is read. */
    val title: String = "",
    /** Video whose thumbnail stands for the request. */
    val coverId: String? = null,
    /** Asked from the screen of the playlist, which then shows the outcome. */
    val inPlace: Boolean = false,
    val allMetadata: Boolean = false,
    /** Local playlists that get the song once it is saved. */
    val targetPlaylistIds: Set<String> = emptySet(),
    /** Tracks not to download even if they are missing. */
    val skippedIds: Set<String> = emptySet(),
    val status: RequestStatus = RequestStatus.WAITING,
    /** Pending and failed tracks; the downloaded ones leave. */
    val tracks: List<DownloadQueueItem> = emptyList(),
    /** Tracks it had to fetch, the downloaded ones included. */
    val totalCount: Int = tracks.size,
    /** Whether [tracks] comes from the current content of the playlist. */
    val listed: Boolean = false,
    /** Its content could not be read ahead; it is tried again when its turn comes. */
    val unreadable: Boolean = false,
    /** Slow step in progress; empty while the listing is only being checked. */
    val work: String = "",
    /** Failure of the whole request, not of one track. */
    val error: String? = null,
) {
    val pendingTracks: List<DownloadQueueItem> get() = tracks.filter { it.error == null }
    val failedTracks: List<DownloadQueueItem> get() = tracks.filter { it.error != null }
    val isActive: Boolean get() = status == RequestStatus.WAITING || status == RequestStatus.RUNNING
    val retryableCount: Int
        get() = if (status != RequestStatus.FAILED) 0 else tracks.count { it.canRetry }.coerceAtLeast(if (error != null) 1 else 0)
}

/** The requests and the rules to change them. Immutable and free of Android. */
data class DownloadQueue(
    val requests: List<DownloadRequest> = emptyList(),
    /** The user stopped the whole queue: only the user makes it go on. */
    val pausedByUser: Boolean = false,
) {
    val running: DownloadRequest? get() = requests.firstOrNull { it.status == RequestStatus.RUNNING }
    val waiting: List<DownloadRequest> get() = requests.filter { it.status == RequestStatus.WAITING }
    val postponed: List<DownloadRequest> get() = requests.filter { it.status == RequestStatus.POSTPONED }
    val failed: List<DownloadRequest> get() = requests.filter { it.status == RequestStatus.FAILED }
    val active: List<DownloadRequest> get() = requests.filter { it.isActive }

    /** Songs left to download. One that is in several playlists counts once. */
    val pendingCount: Int get() = active.flatMapTo(HashSet()) { request -> request.pendingTracks.map { it.id } }.size
    val retryableCount: Int get() = requests.sumOf { it.retryableCount }

    operator fun get(id: String): DownloadRequest? = requests.firstOrNull { it.id == id }

    /** Null if it is already waiting or running and would add nothing. */
    fun add(request: DownloadRequest): DownloadQueue? {
        val current = get(request.id)?.takeIf { it.isActive }
        return when {
            current == null -> putLast(request)
            current.status == RequestStatus.WAITING && request.allMetadata && !current.allMetadata ->
                update(request.id) { it.copy(allMetadata = true, inPlace = request.inPlace) }
            // Shared again for another playlist.
            !current.targetPlaylistIds.containsAll(request.targetPlaylistIds) ->
                update(request.id) { it.copy(targetPlaylistIds = it.targetPlaylistIds + request.targetPlaylistIds) }
            else -> null
        }
    }

    /** Without anything else to download there is no pause to respect. */
    private fun putLast(request: DownloadRequest) = copy(
        requests = requests.filterNot { it.id == request.id } + request,
        pausedByUser = pausedByUser && active.isNotEmpty(),
    )

    fun remove(id: String) = copy(requests = requests.filterNot { it.id == id })

    fun update(id: String, transform: (DownloadRequest) -> DownloadRequest) =
        copy(requests = requests.map { if (it.id == id) transform(it) else it })

    /** Moves a waiting request [steps] places among the waiting ones; negative is up. */
    fun move(id: String, steps: Int): DownloadQueue {
        val order = waiting.toMutableList()
        val from = order.indexOfFirst { it.id == id }
        if (from < 0) return this
        val moved = order.removeAt(from)
        order.add((from + steps).coerceIn(0, order.size), moved)
        return copy(requests = listOfNotNull(running) + order + postponed + failed)
    }

    fun start(id: String) = update(id) { it.copy(status = RequestStatus.RUNNING, work = "", error = null) }

    /** Sets what a request has to download, keeping in sight the skipped tracks that failed before. */
    fun setTracks(id: String, title: String, coverId: String?, missing: List<DownloadQueueItem>) = update(id) { request ->
        val missingIds = missing.mapTo(HashSet()) { it.id }
        val kept = request.failedTracks.filter { it.id in request.skippedIds && it.id !in missingIds }
        val tracks = kept + missing
        request.copy(title = title, coverId = coverId, tracks = tracks, totalCount = tracks.size, listed = true)
    }

    /** A song was saved: neither the running request nor the waiting ones have to download it. */
    fun trackDownloaded(trackId: String) = copy(
        requests = requests.mapNotNull { request ->
            when {
                request.tracks.none { it.id == trackId } || request.status == RequestStatus.FAILED -> request
                request.status == RequestStatus.RUNNING -> request.copy(tracks = request.tracks.filterNot { it.id == trackId })
                !request.isPlaylist -> null
                else -> request.copy(tracks = request.tracks.filterNot { it.id == trackId }, totalCount = request.totalCount - 1)
            }
        },
    )

    /** Ends the running request [id]: it leaves unless something failed. */
    fun finish(id: String): DownloadQueue {
        val request = get(id)?.takeIf { it.status == RequestStatus.RUNNING } ?: return this
        if (request.error == null && request.failedTracks.isEmpty()) return remove(id)
        return update(id) { it.copy(status = RequestStatus.FAILED, tracks = it.failedTracks, work = "") }
    }

    /** Stops the running request and forgets the waiting ones. What was postponed or had failed stays. */
    fun cancelAll(): DownloadQueue {
        val stopped = running?.let { finish(it.id) } ?: this
        return stopped.copy(requests = stopped.postponed + stopped.failed)
    }

    /** Puts the running request back at the front of the waiting ones. */
    fun pause(): DownloadQueue {
        val request = running ?: return this
        return copy(requests = listOf(request.stopped(RequestStatus.WAITING)) + waiting + postponed + failed)
    }

    /** Sets a waiting or running request aside; the others go on. */
    fun postpone(id: String) = update(id) { if (it.isActive) it.stopped(RequestStatus.POSTPONED) else it }

    /** Puts a postponed request at the end of the waiting ones. */
    fun goOn(id: String): DownloadQueue {
        val request = get(id)?.takeIf { it.status == RequestStatus.POSTPONED } ?: return this
        return putLast(request.copy(status = RequestStatus.WAITING, inPlace = false))
    }

    private fun DownloadRequest.stopped(status: RequestStatus) = copy(
        status = status,
        work = "",
        tracks = tracks.map {
            if (it.error == null) it.copy(status = DownloadQueueItem.WAITING_STATUS, progress = null) else it
        },
    )

    /** Queues again the failed requests, leaving out the tracks YouTube does not offer. */
    fun retryFailed() = copy(
        requests = requests.map { request ->
            if (request.retryableCount == 0) return@map request
            request.copy(
                status = RequestStatus.WAITING,
                inPlace = false,
                error = null,
                skippedIds = request.skippedIds + request.tracks.filter { it.unavailable }.map { it.id },
                tracks = request.tracks.map { if (it.canRetry) DownloadQueueItem(it.id, it.title, it.artist) else it },
                totalCount = request.tracks.size,
                listed = request.error == null,
            )
        },
    )
}
