package com.musicbox.app.ui.library

import androidx.compose.runtime.Composable
import com.musicbox.app.data.CollectionKind
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.data.TrackCollection
import com.musicbox.app.ui.navigation.LibraryTab

/** The library with its tabs: [songs], playlists, artists and albums. */
@Composable
internal fun LibraryView(
    tab: LibraryTab,
    onTab: (LibraryTab) -> Unit,
    tracks: List<MusicTrack>,
    playlists: List<MusicPlaylist>,
    summaries: Map<String, PlaylistSummary>,
    favoritesCount: Int,
    screenActive: Boolean,
    playlistsActions: PlaylistsActions,
    onOpenCollection: (TrackCollection) -> Unit,
    onSettings: () -> Unit,
    footer: @Composable () -> Unit,
    songs: @Composable (tabs: @Composable () -> Unit) -> Unit,
) {
    val tabs: @Composable () -> Unit = { LibraryTabs(tab, onTab) }
    when (tab) {
        LibraryTab.SONGS -> songs(tabs)
        LibraryTab.PLAYLISTS -> PlaylistsView(playlists, summaries, favoritesCount, screenActive, playlistsActions, onSettings, tabs, footer)
        LibraryTab.ARTISTS -> CollectionsView(CollectionKind.ARTIST, tracks, screenActive, onSettings, tabs, onOpenCollection, footer)
        LibraryTab.ALBUMS -> CollectionsView(CollectionKind.ALBUM, tracks, screenActive, onSettings, tabs, onOpenCollection, footer)
    }
}
