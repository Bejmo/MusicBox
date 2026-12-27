package com.musicbox.app

import android.app.SearchManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.musicbox.app.ui.MusicBoxApp
import com.musicbox.app.ui.MusicBoxViewModel
import com.musicbox.app.ui.theme.AppBackground
import com.musicbox.app.ui.theme.MusicBoxTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val container get() = (application as MusicBoxApplication).container
    private val viewModel: MusicBoxViewModel by viewModels { MusicBoxViewModel.factory(container) }

    override fun onStart() {
        super.onStart()
        viewModel.resumeInterruptedDownloads()
        viewModel.checkUpdatesDaily()
        viewModel.backUpIfDue()
    }

    override fun onStop() {
        container.player.checkpointPlaybackState()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) playSearched(intent)
        // Dark whatever the theme of the system, or its icons would turn black over the app.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            MusicBoxTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = AppBackground) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        MusicBoxApp(viewModel)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        playSearched(intent)
    }

    /** "Play this on MusicBox", said to the phone's assistant. */
    private fun playSearched(intent: Intent) {
        if (intent.action != MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) return
        lifecycleScope.launch { container.playRequests.playSearch(intent.getStringExtra(SearchManager.QUERY).orEmpty()) }
    }
}
