package com.musicbox.app.share

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.musicbox.app.MusicBoxApplication
import com.musicbox.app.ui.theme.MusicBoxTheme

/** Receives what is shared from YouTube and asks where to save it, over the app that shares it. */
class ShareActivity : ComponentActivity() {
    private val viewModel: ShareViewModel by viewModels {
        ShareViewModel.factory(
            (application as MusicBoxApplication).container,
            text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty(),
            subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(),
        )
    }

    /** Only for the progress of the download, which goes on without it. */
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsState()
            val playlists by viewModel.playlists.collectAsState()
            val summaries by viewModel.summaries.collectAsState()
            LaunchedEffect(state.outcome) { state.outcome?.let(::close) }
            MusicBoxTheme {
                if (state.outcome == null) {
                    ShareSheet(
                        state = state,
                        playlists = playlists,
                        summaries = summaries,
                        onWholePlaylist = viewModel::chooseWholePlaylist,
                        onTarget = viewModel::choose,
                        onNewPlaylistName = viewModel::nameNewPlaylist,
                        onConfirm = viewModel::confirm,
                        onDismiss = ::finish,
                    )
                }
            }
        }
    }

    private fun close(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        val canNotify = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (canNotify) finish() else askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
