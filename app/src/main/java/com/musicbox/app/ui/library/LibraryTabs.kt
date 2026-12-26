package com.musicbox.app.ui.library

import androidx.compose.runtime.Composable
import com.musicbox.app.ui.components.PillTabs
import com.musicbox.app.ui.navigation.LibraryTab

@Composable
internal fun LibraryTabs(selected: LibraryTab, onSelect: (LibraryTab) -> Unit) =
    PillTabs(LibraryTab.entries, selected, LibraryTab::label, onSelect)
