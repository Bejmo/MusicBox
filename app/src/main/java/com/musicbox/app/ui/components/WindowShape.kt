package com.musicbox.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

/** A phone on its side: wide, but without height for what goes one thing under another. */
@Composable
internal fun isLowAndWide(): Boolean {
    val size = LocalWindowInfo.current.containerSize
    return size.width > size.height && with(LocalDensity.current) { size.height.toDp() } < 480.dp
}
