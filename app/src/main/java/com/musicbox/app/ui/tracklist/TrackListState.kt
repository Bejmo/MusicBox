package com.musicbox.app.ui.tracklist

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.musicbox.app.ui.components.SearchState

/** Search, sort, selection and reorder mode of one track list. */
internal class TrackListState(initialSort: TrackSort, initialGroup: TrackGroup = TrackGroup.NONE) {
    val search = SearchState()
    val query: String get() = search.query
    var sort by mutableStateOf(initialSort)
        private set
    var group by mutableStateOf(initialGroup)
        private set
    var selectionMode by mutableStateOf(false)
        private set
    var reorderMode by mutableStateOf(false)
    /** Only the songs that are not in the library are shown. */
    var onlyMissing by mutableStateOf(false)
    val selectedIds = mutableStateListOf<String>()
    /** Result of the last bulk action, shown above the list. */
    var actionMessage by mutableStateOf("")

    /** Manual order only makes sense on the unfiltered original list. */
    val canDragRows: Boolean
        get() = sort == TrackSort.ORIGINAL && group == TrackGroup.NONE && query.isBlank()

    /** How the list is organized, in words. */
    val orderLabel: String get() = if (group == TrackGroup.NONE) sort.label else "Por ${group.label.lowercase()}"

    fun sortBy(option: TrackSort) {
        sort = option
        if (option != TrackSort.ORIGINAL) group = TrackGroup.NONE
    }

    fun groupBy(option: TrackGroup) {
        group = option
        if (option != TrackGroup.NONE) sort = TrackSort.ORIGINAL
    }

    /** Enters selection mode, adding [trackId] if given. */
    fun select(trackId: String? = null) {
        reorderMode = false
        onlyMissing = false
        selectionMode = true
        if (trackId != null && trackId !in selectedIds) selectedIds.add(trackId)
    }

    /** Leaving the last track unselected also leaves selection mode. */
    fun toggle(trackId: String) {
        if (trackId in selectedIds) {
            selectedIds.remove(trackId)
            if (selectedIds.isEmpty()) selectionMode = false
        } else {
            selectedIds.add(trackId)
        }
    }

    fun selectAll(trackIds: List<String>) {
        selectedIds.addAll(trackIds.filterNot { it in selectedIds })
    }

    fun unselect(trackIds: Set<String>) {
        selectedIds.removeAll(trackIds)
        if (selectedIds.isEmpty()) selectionMode = false
    }

    fun clearSelection() {
        selectedIds.clear()
        selectionMode = false
    }

    /** Returns true if reorder mode was entered. */
    fun toggleReorderMode(): Boolean {
        actionMessage = ""
        if (reorderMode) {
            reorderMode = false
            return false
        }
        clearSelection()
        sort = TrackSort.ORIGINAL
        group = TrackGroup.NONE
        search.close()
        onlyMissing = false
        reorderMode = true
        return true
    }
}

@Composable
internal fun rememberTrackListState(initialSort: TrackSort): TrackListState =
    rememberSaveable(saver = OrganizationSaver) { TrackListState(initialSort) }

/** Only sort and group last while other screens are open. */
private val OrganizationSaver = listSaver<TrackListState, String>(
    save = { listOf(it.sort.name, it.group.name) },
    restore = { (sort, group) -> TrackListState(TrackSort.valueOf(sort), TrackGroup.valueOf(group)) },
)
