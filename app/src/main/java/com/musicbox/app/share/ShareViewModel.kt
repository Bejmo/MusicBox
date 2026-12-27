package com.musicbox.app.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.musicbox.app.AppContainer
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.data.playlistSummaries
import com.musicbox.app.spotify.SpotifyPlaylistReader
import com.musicbox.app.youtube.YouTubeOEmbed
import com.musicbox.app.youtube.YouTubePreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** Where the shared song goes besides the library. */
internal sealed interface ShareTarget {
    data object Library : ShareTarget
    data class Playlist(val id: String) : ShareTarget
    data object NewPlaylist : ShareTarget
}

internal data class ShareState(
    val link: SharedLink?,
    /** What YouTube or Spotify say of the link, or what came with it while that is not known. */
    val title: String,
    val author: String = "",
    val coverId: String? = null,
    val loading: Boolean = false,
    /** Synchronizes the whole playlist and not only the song. */
    val wholePlaylist: Boolean = false,
    /** The song, when it is already in the library. */
    val saved: MusicTrack? = null,
    val target: ShareTarget = ShareTarget.Library,
    val newPlaylistName: String = "",
    val working: Boolean = false,
    /** Told to the user when it is over, and closes the sheet. */
    val outcome: String? = null,
) {
    val canConfirm: Boolean
        get() = link != null && !working && when {
            wholePlaylist -> true
            target == ShareTarget.NewPlaylist -> newPlaylistName.isNotBlank()
            // It is already where it would go.
            else -> saved == null || target != ShareTarget.Library
        }
}

internal class ShareViewModel(private val container: AppContainer, text: String, subject: String) : ViewModel() {
    private val repository = container.repository
    private val youTube = YouTubeOEmbed()
    private val spotify = SpotifyPlaylistReader()
    private val mutableState = MutableStateFlow(initialState(SharedLink.parse(text), subject))
    val state = mutableState.asStateFlow()

    val playlists = repository.playlists.map { all -> all.filter { it.sourcePlaylistId == null } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())
    val summaries = combine(repository.tracks, repository.allPlaylistLinks, ::playlistSummaries)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyMap<String, PlaylistSummary>())

    init {
        val link = state.value.link
        link?.videoId?.let { id ->
            viewModelScope.launch { repository.getTrack(id)?.let { track -> mutableState.update { it.copy(saved = track) } } }
        }
        if (link != null) loadPreview()
    }

    fun chooseWholePlaylist(whole: Boolean) {
        if (whole == state.value.wholePlaylist) return
        mutableState.update { it.copy(wholePlaylist = whole, title = "", author = "", coverId = it.link?.videoId) }
        loadPreview()
    }

    fun choose(target: ShareTarget) = mutableState.update { it.copy(target = target) }

    fun nameNewPlaylist(name: String) = mutableState.update { it.copy(newPlaylistName = name) }

    fun confirm() {
        val current = state.value
        if (!current.canConfirm) return
        mutableState.update { it.copy(working = true) }
        viewModelScope.launch {
            val outcome = if (current.wholePlaylist) download(current.link?.playlistUrl, null) else saveSong(current)
            mutableState.update { it.copy(outcome = outcome) }
        }
    }

    private suspend fun saveSong(current: ShareState): String {
        val playlist = when (val target = current.target) {
            ShareTarget.Library -> null
            is ShareTarget.Playlist -> repository.playlists.first().firstOrNull { it.id == target.id }
            ShareTarget.NewPlaylist ->
                repository.savePlaylist(MusicPlaylist(id = "local:${UUID.randomUUID()}", name = current.newPlaylistName.trim()))
        }
        // It may have been downloaded while the sheet was open.
        val saved = current.link?.videoId?.let { repository.getTrack(it) } ?: return download(current.link?.videoUrl, playlist)
        if (playlist == null) return "Ya está en la biblioteca"
        repository.addTracksToPlaylist(playlist.id, listOf(saved))
        return "Añadida a ${playlist.name}"
    }

    private fun download(url: String?, playlist: MusicPlaylist?): String {
        val added = container.downloads.enqueue(url.orEmpty(), targetPlaylistId = playlist?.id)
        return when {
            !added -> "Ya está en la cola de descargas"
            container.downloads.state.value.queue.pausedByUser -> "Añadida a la cola de descargas, que está en pausa"
            playlist != null -> "Descargando para ${playlist.name}"
            else -> "Descargando en MusicBox"
        }
    }

    private fun loadPreview() {
        val asked = state.value
        val url = (if (asked.wholePlaylist) asked.link?.playlistUrl else asked.link?.videoUrl) ?: return
        mutableState.update { it.copy(loading = true) }
        viewModelScope.launch {
            // Without a connection the sheet still works, with less to show.
            val preview: YouTubePreview? = try {
                asked.link?.spotifyPlaylistId?.let { YouTubePreview(spotify.title(it), "", null) } ?: youTube.preview(url)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            mutableState.update {
                when {
                    it.wholePlaylist != asked.wholePlaylist -> it
                    preview == null -> it.copy(loading = false)
                    else -> it.copy(loading = false, title = preview.title, author = preview.author, coverId = preview.coverId ?: it.coverId)
                }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, text: String, subject: String) =
            viewModelFactory { initializer { ShareViewModel(container, text, subject) } }

        private fun initialState(link: SharedLink?, subject: String) =
            ShareState(link, title = subject, coverId = link?.videoId, wholePlaylist = link != null && link.videoId == null)
    }
}
