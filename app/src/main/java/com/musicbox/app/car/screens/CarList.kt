package com.musicbox.app.car.screens

import androidx.annotation.DrawableRes
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Row
import androidx.car.app.model.RowSection
import androidx.car.app.model.SectionedItemTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import com.musicbox.app.AppContainer
import com.musicbox.app.R
import com.musicbox.app.car.CarArtworkProvider
import com.musicbox.app.car.CarEntry
import com.musicbox.app.car.CarNode
import com.musicbox.app.car.CarPage
import com.musicbox.app.player.PlaybackQueue
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The rows of a node on [screen], kept up to date, and what touching them does. */
internal class CarList(private val screen: Screen, private val container: AppContainer) {
    private val carContext = screen.carContext
    private val maxRows = carContext.getCarService(ConstraintManager::class.java)
        .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
    private var entries: List<CarEntry>? = null
    private var page = 0
    private var following: Job? = null

    init {
        // The button to the player comes and goes with the current song.
        screen.lifecycleScope.launch { hasSong().drop(1).collect { screen.invalidate() } }
    }

    private fun hasSong() = container.player.state.map { it.track != null }.distinctUntilChanged()

    /** Shows [node] from its start and follows its changes. */
    fun open(node: CarNode) {
        entries = null
        page = 0
        following?.cancel()
        following = screen.lifecycleScope.launch {
            changesOf(node).conflate().collect {
                // This list has its own buttons to add songs.
                entries = container.carCatalog.children(node).filterNot { it.node is CarNode.Adding }
                screen.invalidate()
            }
        }
        screen.invalidate()
    }

    private fun changesOf(node: CarNode): Flow<Any?> = if (node == CarNode.Queue) {
        container.player.state.map { PlaybackQueue.current(it) to it.queue }.distinctUntilChanged()
    } else {
        val repository = container.repository
        combine(repository.tracks, repository.playlists, repository.allPlaylistLinks, ::Triple).distinctUntilChanged()
    }

    /** [top] goes before the rows of the first page. The floating button goes back to the player. */
    fun template(emptyMessage: String, top: Row? = null): SectionedItemTemplate.Builder {
        val template = SectionedItemTemplate.Builder()
        if (container.player.state.value.track != null) {
            template.addAction(
                Action.Builder()
                    .setIcon(icon(R.drawable.ic_car_playing))
                    // Floating buttons need a color.
                    .setBackgroundColor(ACCENT)
                    .setOnClickListener { carContext.showPlayer() }
                    .build(),
            )
        }
        val all = entries ?: return template.setLoading(true)
        val shown = CarPage.of(all, page, if (top == null) maxRows else maxRows - 1)
        val section = RowSection.Builder().setNoItemsMessage(emptyMessage)
        if (top != null && !shown.hasPrevious) section.addItem(top)
        if (shown.hasPrevious) section.addItem(pageRow("Anteriores", shown.index - 1))
        shown.items.forEach { section.addItem(row(it)) }
        if (shown.hasNext) section.addItem(pageRow("Siguientes", shown.index + 1))
        return template.addSection(section.build())
    }

    private fun pageRow(title: String, target: Int) = Row.Builder()
        .setTitle(title)
        .setOnClickListener {
            page = target
            screen.invalidate()
        }
        .build()

    fun row(entry: CarEntry): Row {
        val row = Row.Builder().setTitle(entry.title.ifBlank { "Sin título" })
        if (entry.subtitle.isNotBlank()) row.addText(entry.subtitle)
        val cover = entry.songCover
        if (cover != null) {
            row.setImage(CarIcon.Builder(IconCompat.createWithContentUri(CarArtworkProvider.uriFor(cover))).build(), Row.IMAGE_TYPE_LARGE)
        } else {
            row.setImage(icon(R.drawable.ic_car_playlists), Row.IMAGE_TYPE_ICON)
        }
        when (val node = entry.node) {
            is CarNode.Songs -> row.setBrowsable(true)
                .setOnClickListener { screen.screenManager.push(SongsScreen(carContext, container, node, entry.title)) }
            is CarNode.Song -> row.setOnClickListener { play(node) }
                .addAction(button(R.drawable.ic_car_queue_add, "Añadida a la cola: ${entry.title}") { container.playRequests.enqueue(node) })
            is CarNode.Queued -> {
                row.setOnClickListener { play(node) }
                if (container.player.state.value.queue.any { it.entryId == node.entryId }) {
                    row.addAction(
                        button(R.drawable.ic_car_queue_remove, "Quitada de la cola: ${entry.title}") {
                            container.playRequests.removeFromQueue(node)
                        },
                    )
                }
            }
            else -> Unit
        }
        return row.build()
    }

    private fun play(node: CarNode) {
        screen.lifecycleScope.launch {
            container.playRequests.play(node)
            carContext.showPlayer()
        }
    }

    private fun button(@DrawableRes icon: Int, done: String, action: suspend () -> Unit) = Action.Builder()
        .setIcon(icon(icon))
        .setOnClickListener {
            screen.lifecycleScope.launch {
                action()
                CarToast.makeText(carContext, done, CarToast.LENGTH_SHORT).show()
            }
        }
        .build()

    fun icon(@DrawableRes id: Int): CarIcon = CarIcon.Builder(IconCompat.createWithResource(carContext, id)).build()

    private companion object {
        /** The accent of the app, darker so that the white icon can be read. */
        val ACCENT = CarColor.createCustom(0xFF5F58B0.toInt(), 0xFF5F58B0.toInt())
    }
}
