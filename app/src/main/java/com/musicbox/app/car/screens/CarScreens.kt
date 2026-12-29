package com.musicbox.app.car.screens

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.media.model.MediaPlaybackTemplate
import androidx.car.app.model.Action
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Tab
import androidx.car.app.model.TabContents
import androidx.car.app.model.TabTemplate
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.musicbox.app.AppContainer
import com.musicbox.app.R
import com.musicbox.app.car.CarEntry
import com.musicbox.app.car.CarNode
import com.musicbox.app.data.PlaybackSource
import com.musicbox.app.lyrics.LyricsContent
import com.musicbox.app.player.PlaybackQueue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Queue, library, playlists and favorites, one per tab. It opens on the library. */
internal class HomeScreen(carContext: CarContext, private val container: AppContainer) : Screen(carContext) {
    private val list = CarList(this, container)
    private var active: CarNode = CarNode.LIBRARY

    init {
        list.open(active)
    }

    fun show(node: CarNode) {
        active = node
        list.open(node)
    }

    override fun onGetTemplate(): Template {
        val tabs = TabTemplate.Builder(
            object : TabTemplate.TabCallback {
                override fun onTabSelected(tabContentId: String) {
                    val node = CarNode.parse(tabContentId) ?: return
                    show(node)
                    if (node == CarNode.Playlists) openCurrentPlaylist()
                }
            },
        ).setHeaderAction(Action.APP_ICON)
        TABS.forEach { tab ->
            tabs.addTab(Tab.Builder().setContentId(tab.node.id).setTitle(tab.title).setIcon(list.icon(tab.icon)).build())
        }
        val content = list.template(
            emptyMessage = TABS.first { it.node == active }.emptyMessage,
            top = when (active) {
                CarNode.LIBRARY -> searchRow(CarNode.LIBRARY, "Buscar")
                CarNode.FAVORITES -> searchRow(CarNode.FAVORITES, "Buscar en favoritas")
                else -> null
            },
        ).build()
        return tabs.setTabContents(TabContents.Builder(content).build()).setActiveTabContentId(active.id).build()
    }

    /** Goes straight to the playlist of the current song. Going back shows them all. */
    private fun openCurrentPlaylist() {
        val current = PlaybackQueue.current(container.player.state.value) ?: return
        if (current.sourceType != PlaybackSource.PLAYLIST) return
        lifecycleScope.launch {
            val playlist = container.repository.playlists.first().firstOrNull { it.id == current.sourcePlaylistId } ?: return@launch
            // Another tab may have been touched meanwhile.
            if (active != CarNode.Playlists || screenManager.top !== this@HomeScreen) return@launch
            val node = CarNode.Songs(PlaybackSource.PLAYLIST, playlist.id)
            screenManager.push(SongsScreen(carContext, container, node, playlist.name))
        }
    }

    private fun searchRow(source: CarNode.Songs, title: String) = Row.Builder()
        .setTitle(title)
        .setImage(list.icon(R.drawable.ic_car_search), Row.IMAGE_TYPE_ICON)
        .setBrowsable(true)
        .setOnClickListener { screenManager.push(SearchScreen(carContext, container, source, title)) }
        .build()

    private class HomeTab(val node: CarNode, val title: String, val icon: Int, val emptyMessage: String)

    private companion object {
        val TABS = listOf(
            HomeTab(CarNode.Queue, "Cola", R.drawable.ic_car_queue, "No hay canciones en la cola"),
            HomeTab(CarNode.LIBRARY, "Biblioteca", R.drawable.ic_music_notification, "No hay canciones"),
            HomeTab(CarNode.Playlists, "Playlists", R.drawable.ic_car_playlists, "No hay playlists"),
            HomeTab(CarNode.FAVORITES, "Favoritas", R.drawable.ic_widget_heart, "No hay canciones favoritas"),
        )
    }
}

/** The songs of a playlist. */
internal class SongsScreen(
    carContext: CarContext,
    private val container: AppContainer,
    private val node: CarNode.Songs,
    private val title: String,
) : Screen(carContext) {
    private val list = CarList(this, container).also { it.open(node) }

    override fun onGetTemplate(): Template = list.template("No hay canciones en esta playlist")
        .setHeader(
            Header.Builder()
                .setStartHeaderAction(Action.BACK)
                .setTitle(title)
                .addEndHeaderAction(
                    Action.Builder().setIcon(list.icon(R.drawable.ic_car_search)).setOnClickListener(::search).build(),
                )
                .build(),
        )
        .build()

    private fun search() = screenManager.push(SearchScreen(carContext, container, node, "Buscar en $title"))
}

/** Searches the songs of [source] only; in the library, playlists too, and YouTube when it has nothing. */
internal class SearchScreen(
    carContext: CarContext,
    private val container: AppContainer,
    private val source: CarNode.Songs,
    private val hint: String,
) : Screen(carContext) {
    private val list = CarList(this, container)
    private val maxRows = carContext.getCarService(ConstraintManager::class.java)
        .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
    private var results: List<CarEntry> = emptyList()
    private var query = ""
    private var searching: Job? = null
    private var searchingYouTube = false

    private fun search(text: String) {
        if (text == query) return
        query = text
        searching?.cancel()
        searching = lifecycleScope.launch {
            results = container.playRequests.search(text, source).take(maxRows)
            searchingYouTube = results.isEmpty() && source == CarNode.LIBRARY && text.isNotBlank()
            invalidate()
            if (!searchingYouTube) return@launch
            // Waits for the user to stop typing.
            delay(TYPING_PAUSE_MS)
            results = container.playRequests.searchOutside(text).take(maxRows)
            searchingYouTube = false
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val empty = when {
            searchingYouTube -> "Buscando en YouTube…"
            query.isNotBlank() -> "Sin resultados"
            source == CarNode.LIBRARY -> "Busca una canción, un artista o una playlist"
            else -> "Busca una canción o un artista"
        }
        val rows = ItemList.Builder().setNoItemsMessage(empty)
        results.forEach { rows.addItem(list.row(it)) }
        return SearchTemplate.Builder(
            object : SearchTemplate.SearchCallback {
                override fun onSearchTextChanged(searchText: String) = search(searchText)

                override fun onSearchSubmitted(searchText: String) = search(searchText)
            },
        ).setHeaderAction(Action.BACK).setSearchHint(hint).setItemList(rows.build()).build()
    }

    private companion object {
        const val TYPING_PAUSE_MS = 600L
    }
}

/** What is playing. Android Auto fills it in from the media session, which has the lyrics when they are on. */
internal class PlayerScreen(carContext: CarContext, private val container: AppContainer) : Screen(carContext) {
    private val lyricsVisible = container.lyricsSettings.carLyricsVisible

    init {
        lifecycleScope.launch { lyricsVisible.drop(1).collect { invalidate() } }
        // Only while this screen is in view: the small player of the car keeps the title and the artist.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { showLyrics() } }
    }

    private suspend fun showLyrics() {
        try {
            carLyrics(carContext.applicationContext, container).collect { container.carPlayer.lyrics = it }
        } finally {
            container.carPlayer.lyrics = null
        }
    }

    override fun onGetTemplate(): Template {
        val lyricsIcon = if (lyricsVisible.value) R.drawable.ic_car_lyrics_on else R.drawable.ic_car_lyrics
        return MediaPlaybackTemplate.Builder()
            .setHeader(
                Header.Builder()
                    .setStartHeaderAction(Action.BACK)
                    .setTitle("MusicBox")
                    .addEndHeaderAction(button(lyricsIcon, ::toggleLyrics))
                    .addEndHeaderAction(button(R.drawable.ic_car_queue, ::showQueue))
                    .build(),
            )
            .build()
    }

    private fun button(icon: Int, onClick: () -> Unit) = Action.Builder()
        .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, icon)).build())
        .setOnClickListener(onClick)
        .build()

    private fun toggleLyrics() {
        val visible = !lyricsVisible.value
        container.lyricsSettings.setCarLyricsVisible(visible)
        val track = container.player.state.value.track ?: return
        if (!visible) return
        lifecycleScope.launch {
            if (container.lyrics.observe(track.id).first().content !is LyricsContent.Synced) {
                CarToast.makeText(carContext, "Esta canción no tiene letra", CarToast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showQueue() {
        val home = screenManager.screenStack.filterIsInstance<HomeScreen>().firstOrNull() ?: return
        home.show(CarNode.Queue)
        screenManager.popToRoot()
    }
}
