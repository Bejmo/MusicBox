package com.musicbox.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.musicbox.app.MusicBoxApplication
import com.musicbox.app.ui.theme.MusicBoxTheme
import kotlinx.coroutines.flow.map

/** Colors and options of the widget, over the wallpaper. Opened by the launcher and by the widget's gear. */
class WidgetSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MusicBoxApplication).container
        val settings = container.widgetSettings
        val player = container.player
        val contents = player.state.map { it.widgetContent() }
        val initialContent = player.state.value.widgetContent()
        val savedAppearance = settings.appearance.value
        setContent {
            val content by contents.collectAsState(initialContent)
            MusicBoxTheme {
                WidgetSettingsScreen(content, savedAppearance) {
                    settings.setAppearance(it)
                    // Without this answer the launcher drops the widget being added.
                    val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                    setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    finish()
                }
            }
        }
    }
}
