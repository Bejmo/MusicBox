package com.musicbox.app.car

import android.os.Bundle
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.player.RepeatMode

/** Buttons next to play, previous and next on the car screen. */
@UnstableApi
internal object CarButtons {
    const val SHUFFLE = "com.musicbox.app.action.SHUFFLE"
    const val REPEAT = "com.musicbox.app.action.REPEAT"
    const val FAVORITE = "com.musicbox.app.action.FAVORITE"

    val COMMANDS = listOf(SHUFFLE, REPEAT, FAVORITE).map { SessionCommand(it, Bundle.EMPTY) }

    fun forState(state: PlaybackState): List<CommandButton> = listOf(
        if (state.shuffleEnabled) {
            button(SHUFFLE, CommandButton.ICON_SHUFFLE_ON, "Desactivar aleatorio")
        } else {
            button(SHUFFLE, CommandButton.ICON_SHUFFLE_OFF, "Activar aleatorio")
        },
        if (state.track?.isFavorite == true) {
            button(FAVORITE, CommandButton.ICON_HEART_FILLED, "Quitar de favoritas")
        } else {
            button(FAVORITE, CommandButton.ICON_HEART_UNFILLED, "Añadir a favoritas")
        },
        when (state.repeatMode) {
            RepeatMode.OFF -> button(REPEAT, CommandButton.ICON_REPEAT_OFF, "Sin repetición")
            RepeatMode.ALL -> button(REPEAT, CommandButton.ICON_REPEAT_ALL, "Repetir todo")
            RepeatMode.ONE -> button(REPEAT, CommandButton.ICON_REPEAT_ONE, "Repetir una")
        },
    )

    private fun button(action: String, icon: Int, name: String) = CommandButton.Builder(icon)
        .setDisplayName(name)
        .setSessionCommand(SessionCommand(action, Bundle.EMPTY))
        .setSlots(CommandButton.SLOT_OVERFLOW)
        .build()
}
