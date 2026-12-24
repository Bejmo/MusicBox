package com.musicbox.app.artwork

import android.content.Context
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.download.NetworkMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Stores the covers of the whole library little by little, new songs included, so that lists do not wait for them. */
internal class ArtworkPrefetcher(
    private val context: Context,
    private val tracks: Flow<List<MusicTrack>>,
    private val network: NetworkMonitor,
    private val scope: CoroutineScope,
) {
    // Not tried again until the app restarts: the video may no longer have a cover.
    private val failed = mutableSetOf<String>()

    fun start() {
        scope.launch {
            tracks.map { list -> list.mapNotNull(ArtworkLoader::remoteUrl).distinct() }
                .distinctUntilChanged()
                .collectLatest { urls ->
                    // One at a time, leaving the connection to the covers on screen and to downloads.
                    for (url in urls) {
                        if (url in failed || ArtworkLoader.isStored(context, url)) continue
                        network.awaitOnline()
                        if (!ArtworkLoader.saveToDisk(context, url) && network.isOnline()) failed += url
                    }
                }
        }
    }
}
