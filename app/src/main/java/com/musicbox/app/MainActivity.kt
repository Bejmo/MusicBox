package com.musicbox.app

import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.core.view.WindowCompat
import com.musicbox.app.ui.MusicBoxApp
import com.musicbox.app.ui.MusicBoxViewModel
import com.musicbox.app.ui.theme.AppBackground
import com.musicbox.app.ui.theme.MusicBoxTheme

class MainActivity : ComponentActivity() {
    private val container get() = (application as MusicBoxApplication).container
    private val viewModel: MusicBoxViewModel by viewModels { MusicBoxViewModel.factory(container) }

    override fun onStop() {
        container.player.checkpointPlaybackState()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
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
}
