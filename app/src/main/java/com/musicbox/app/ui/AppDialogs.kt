package com.musicbox.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.musicbox.app.download.DownloadState
import com.musicbox.app.player.SleepTimerMode
import com.musicbox.app.ui.dialogs.CreatePlaylistDialog
import com.musicbox.app.ui.dialogs.DeletePlaylistDialog
import com.musicbox.app.ui.dialogs.DeleteTracksDialog
import com.musicbox.app.ui.dialogs.PlaylistCoverDialog
import com.musicbox.app.ui.dialogs.RefreshMetadataDialog
import com.musicbox.app.ui.dialogs.RenamePlaylistDialog
import com.musicbox.app.ui.dialogs.RestoreBackupDialog
import com.musicbox.app.ui.dialogs.TrackMetadataDialog
import com.musicbox.app.ui.dialogs.UnlinkPlaylistDialog
import com.musicbox.app.ui.downloads.DownloadDialog
import com.musicbox.app.ui.player.SleepTimerDialog
import com.musicbox.app.ui.tracklist.AddTracksDialog

/** Renders the dialog requested through [MusicBoxViewModel.showDialog]. */
@Composable
internal fun AppDialogs(
    viewModel: MusicBoxViewModel,
    state: MusicBoxUiState,
    sleepTimerMode: SleepTimerMode,
    downloads: DownloadState,
    onImportPlaylist: () -> Unit,
) {
    val dismiss = viewModel::dismissDialog
    when (val dialog = state.navigation.dialog) {
        null -> Unit
        is AppDialog.Download -> {
            // The download runs with or without the permission; it only decides if the progress is shown.
            val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            DownloadDialog(
                dialog.initialUrl,
                downloads,
                onDownload = {
                    if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    viewModel.download(it)
                },
                onDismiss = dismiss,
            )
        }
        AppDialog.SleepTimer -> SleepTimerDialog(
            activeMode = sleepTimerMode,
            onDismiss = dismiss,
            onSetTimer = { mode, deadline -> viewModel.player.setSleepTimer(mode, deadline); dismiss() },
            onCancelTimer = { viewModel.player.cancelSleepTimer(); dismiss() },
        )
        is AppDialog.CreatePlaylist -> CreatePlaylistDialog(
            onCreate = { viewModel.createPlaylist(it, dialog.tracks) },
            // Not when it is made to put some songs in it.
            onImport = if (dialog.tracks.isNotEmpty()) null else ({ dismiss(); onImportPlaylist() }),
            onDismiss = dismiss,
        )
        is AppDialog.AddTracks -> {
            val playlist = dialog.playlist
            val existing by remember(playlist.id) { viewModel.playlistTracks(playlist.id) }.collectAsState(initial = emptyList())
            AddTracksDialog(
                playlist = playlist,
                libraryTracks = state.tracks,
                existingTrackIds = existing.map { it.id }.toSet(),
                onDismiss = dismiss,
                onAdd = { viewModel.addToPlaylist(it, playlist.id); dismiss() },
            )
        }
        is AppDialog.RenamePlaylist -> RenamePlaylistDialog(
            dialog.playlist,
            onRename = { viewModel.renamePlaylist(dialog.playlist, it) },
            onDismiss = dismiss,
        )
        is AppDialog.PlaylistCover -> {
            val summaries by viewModel.playlistSummaries.collectAsState()
            PlaylistCoverDialog(
                dialog.playlist,
                summaries[dialog.playlist.id],
                readPicture = viewModel::readPicture,
                onSave = { viewModel.setPlaylistCover(dialog.playlist, it) },
                onRemove = { viewModel.removePlaylistCover(dialog.playlist) },
                onDismiss = dismiss,
            )
        }
        is AppDialog.DeletePlaylist -> DeletePlaylistDialog(
            dialog.playlist,
            onDelete = { viewModel.deletePlaylist(dialog.playlist) },
            onDismiss = dismiss,
        )
        is AppDialog.UnlinkPlaylist -> UnlinkPlaylistDialog(
            dialog.playlist,
            onUnlink = { viewModel.unlinkPlaylist(dialog.playlist) },
            onDismiss = dismiss,
        )
        is AppDialog.RefreshMetadata -> RefreshMetadataDialog(
            dialog.playlist,
            onRefresh = { viewModel.refreshMetadata(dialog.playlist) },
            onDismiss = dismiss,
        )
        AppDialog.RefreshLibraryMetadata -> RefreshMetadataDialog(playlist = null, onRefresh = viewModel::refreshLibraryMetadata, onDismiss = dismiss)
        is AppDialog.DeleteTrack -> DeleteTracksDialog(
            listOf(dialog.track),
            onDelete = { viewModel.deleteTracks(listOf(dialog.track)); dismiss() },
            onDismiss = dismiss,
        )
        is AppDialog.RestoreBackup -> {
            // The download runs with or without the permission; it only decides if the progress is shown.
            val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            RestoreBackupDialog(
                dialog.backup,
                onRestore = {
                    if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    viewModel.restoreBackup(dialog.source, dialog.backup)
                },
                onDismiss = dismiss,
            )
        }
        is AppDialog.EditTrack -> TrackMetadataDialog(dialog.track, onSave = viewModel::saveTrack, onDismiss = dismiss)
    }
}
