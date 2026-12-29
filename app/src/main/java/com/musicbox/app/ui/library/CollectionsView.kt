package com.musicbox.app.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.SearchIndex
import com.musicbox.app.data.TrackCollection
import com.musicbox.app.data.TrackCollections
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.EmptyState
import com.musicbox.app.ui.components.FastScroller
import com.musicbox.app.ui.components.SearchState
import com.musicbox.app.ui.components.SearchTopBar
import com.musicbox.app.ui.components.songCount

/** The artists or the albums of the library. */
@Composable
internal fun CollectionsView(
    kind: CollectionKind,
    tracks: List<MusicTrack>,
    screenActive: Boolean,
    onSettings: () -> Unit,
    tabs: @Composable () -> Unit,
    onOpen: (TrackCollection) -> Unit,
    footer: @Composable () -> Unit,
) {
    val search = remember { SearchState() }
    val collections = remember(kind, tracks) { TrackCollections.all(kind, tracks) }
    val query = search.query.trim()
    val index = remember(collections) { SearchIndex(collections) { listOf(it.name) } }
    val visible = remember(index, query) { index.find(query) }
    val listState = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        SearchTopBar("Biblioteca", search, if (kind == CollectionKind.ARTIST) "Buscar artista" else "Buscar álbum", screenActive, tabs = tabs, onSettings = onSettings)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (visible.isEmpty()) {
                EmptyState(if (tracks.isEmpty()) "Tus canciones descargadas aparecerán aquí" else "No hay coincidencias")
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 4.dp, bottom = 8.dp)) {
                    items(visible, key = { it.name.lowercase() }) { collection ->
                        CoverRow(
                            title = collection.name,
                            subtitle = subtitle(collection),
                            onClick = { onOpen(collection) },
                            cover = { Artwork(collection.tracks.firstOrNull { it.artworkUri != null } ?: collection.tracks.first(), 60) },
                        )
                    }
                }
                FastScroller(listState, Modifier.align(Alignment.CenterEnd))
            }
        }
        footer()
    }
}

private fun subtitle(collection: TrackCollection): String {
    val count = songCount(collection.tracks.size)
    if (collection.kind == CollectionKind.ARTIST) return count
    val artist = collection.tracks.map { it.artist }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
    return listOfNotNull(if (artist.size > 1) "Varios artistas" else artist.firstOrNull(), count).joinToString(" · ")
}
