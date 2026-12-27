package com.musicbox.app.ui.library

import android.content.Context
import androidx.core.content.edit
import com.musicbox.app.ui.navigation.LibraryTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The tab the library opens with, kept with the player preferences. */
class LibrarySettings(context: Context) {
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private val mutableDefaultTab = MutableStateFlow(
        LibraryTab.entries.firstOrNull { it.name == preferences.getString(TAB_KEY, null) } ?: LibraryTab.SONGS,
    )
    val defaultTab = mutableDefaultTab.asStateFlow()

    fun setDefaultTab(tab: LibraryTab) {
        preferences.edit { putString(TAB_KEY, tab.name) }
        mutableDefaultTab.value = tab
    }

    private companion object {
        const val TAB_KEY = "library_default_tab"
    }
}
