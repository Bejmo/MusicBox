package com.musicbox.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.musicbox.app.player.SEEK_STEP_MS
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.TransportButton

/** Previous song; held, goes back through the current one. */
@Composable
internal fun PreviousButton(actions: PlayerActions, iconSize: Dp = 28.dp) {
    TransportButton(
        icon = MusicBoxIcon.Previous,
        label = "Canción anterior",
        onClick = actions.previous,
        iconSize = iconSize,
        holdLabel = "Retroceder 5 segundos",
        onHold = { actions.seekBy(-SEEK_STEP_MS) },
    )
}

/** Next song; held, goes forward through the current one. */
@Composable
internal fun NextButton(actions: PlayerActions, iconSize: Dp = 28.dp) {
    TransportButton(
        icon = MusicBoxIcon.Next,
        label = "Siguiente canción",
        onClick = actions.next,
        iconSize = iconSize,
        holdLabel = "Avanzar 5 segundos",
        onHold = { actions.seekBy(SEEK_STEP_MS) },
    )
}
