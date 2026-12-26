package com.musicbox.app.ui.search

import com.musicbox.app.youtube.YouTubeKind
import com.musicbox.app.youtube.YouTubeResult
import com.musicbox.app.youtube.YouTubeSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class YouTubeSearchState(
    val query: String = "",
    val kind: YouTubeKind = YouTubeKind.SONGS,
    val results: List<YouTubeResult> = emptyList(),
    /** Asks for more results; null when there are none left. */
    val continuation: String? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
)

/** The search on YouTube that is on screen. */
internal class YouTubeSearcher(private val youTube: YouTubeSearch, private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(YouTubeSearchState())
    val state = mutableState.asStateFlow()
    private var job: Job? = null

    /** Waits for the user to stop typing. The results of the same search are kept. */
    fun search(text: String, kind: YouTubeKind) {
        val query = text.trim()
        val before = state.value
        if (query == before.query && kind == before.kind) return
        job?.cancel()
        mutableState.value = YouTubeSearchState(query, kind, loading = query.isNotEmpty())
        if (query.isNotEmpty()) load(if (query == before.query) 0L else TYPING_PAUSE_MS)
    }

    /** Reads the next page, or tries again what failed. */
    fun loadMore() {
        val current = state.value
        if (current.loading || current.query.isEmpty() || (current.results.isNotEmpty() && current.continuation == null)) return
        mutableState.update { it.copy(loading = true, failed = false) }
        load(waitMs = 0L)
    }

    private fun load(waitMs: Long) {
        val asked = state.value
        job = scope.launch {
            delay(waitMs)
            try {
                val page = asked.continuation?.let { youTube.next(it, asked.kind) } ?: youTube.search(asked.query, asked.kind)
                mutableState.value = asked.copy(
                    results = (asked.results + page.items).distinctBy { it.id },
                    continuation = page.continuation,
                    loading = false,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableState.value = asked.copy(loading = false, failed = true)
            }
        }
    }

    private companion object {
        const val TYPING_PAUSE_MS = 600L
    }
}
