package com.musicbox.app.widget

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How the widget looks, shared by every copy of it and kept with the player preferences. */
class WidgetSettings(context: Context) {
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private val mutableAppearance = MutableStateFlow(
        WidgetAppearance().let {
            WidgetAppearance(
                background = preferences.getInt(BACKGROUND_KEY, it.background),
                primary = preferences.getInt(PRIMARY_KEY, it.primary),
                secondary = preferences.getInt(SECONDARY_KEY, it.secondary),
                hideCover = preferences.getBoolean(HIDE_COVER_KEY, it.hideCover),
                coverColors = preferences.getBoolean(COVER_COLORS_KEY, it.coverColors),
            )
        },
    )
    val appearance = mutableAppearance.asStateFlow()

    fun setAppearance(appearance: WidgetAppearance) {
        preferences.edit {
            putInt(BACKGROUND_KEY, appearance.background)
            putInt(PRIMARY_KEY, appearance.primary)
            putInt(SECONDARY_KEY, appearance.secondary)
            putBoolean(HIDE_COVER_KEY, appearance.hideCover)
            putBoolean(COVER_COLORS_KEY, appearance.coverColors)
        }
        mutableAppearance.value = appearance
    }

    private companion object {
        const val BACKGROUND_KEY = "widget_background"
        const val PRIMARY_KEY = "widget_primary"
        const val SECONDARY_KEY = "widget_secondary"
        const val HIDE_COVER_KEY = "widget_hide_cover"
        const val COVER_COLORS_KEY = "widget_cover_colors"
    }
}
