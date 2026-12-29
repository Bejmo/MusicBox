package com.musicbox.app.player

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How a song gives way to the next one, kept with the player preferences. */
class TransitionSettings(context: Context) {
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private val mutableMode = MutableStateFlow(
        TransitionMode.entries.firstOrNull { it.name == preferences.getString(MODE_KEY, null) } ?: TransitionMode.NONE,
    )
    val mode = mutableMode.asStateFlow()
    private val mutableSeconds = MutableStateFlow(preferences.getInt(SECONDS_KEY, DEFAULT_SECONDS).coerceIn(SECONDS))
    val seconds = mutableSeconds.asStateFlow()

    fun setMode(mode: TransitionMode) {
        preferences.edit { putString(MODE_KEY, mode.name) }
        mutableMode.value = mode
    }

    fun setSeconds(seconds: Int) {
        val allowed = seconds.coerceIn(SECONDS)
        preferences.edit { putInt(SECONDS_KEY, allowed) }
        mutableSeconds.value = allowed
    }

    companion object {
        val SECONDS = 1..12
        private const val DEFAULT_SECONDS = 5
        private const val MODE_KEY = "transition_mode"
        private const val SECONDS_KEY = "transition_seconds"
    }
}
