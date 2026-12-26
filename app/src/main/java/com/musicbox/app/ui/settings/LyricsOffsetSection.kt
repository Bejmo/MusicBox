package com.musicbox.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.lyrics.formatSeconds
import com.musicbox.app.ui.lyrics.offsetLabel
import com.musicbox.app.ui.lyrics.parseSeconds

private const val STEP_MS = 100L

/** How much ahead or behind the lyrics of every song go, written or changed step by step. */
@Composable
internal fun LyricsOffsetSection(offsetMs: Long, onOffset: (Long) -> Unit, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf(formatSeconds(offsetMs)) }
    // Changed with the buttons. What is being written is left alone.
    LaunchedEffect(offsetMs) { if (parseSeconds(text) != offsetMs) text = formatSeconds(offsetMs) }
    Column(modifier.fillMaxWidth()) {
        Text("Desfase de la letra", style = MaterialTheme.typography.titleMedium)
        Text(
            "Un número positivo adelanta la letra y uno negativo la retrasa. Las canciones que ajustes desde su letra conservan su propio desfase.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.LightGray,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onOffset(offsetMs - STEP_MS) }) { Text("−0,1 s") }
            OutlinedTextField(
                value = text,
                onValueChange = { written ->
                    text = written.take(7)
                    parseSeconds(text)?.let(onOffset)
                },
                label = { Text("Segundos") },
                singleLine = true,
                textStyle = TextStyle(textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.width(120.dp).onFocusChanged { if (!it.isFocused) text = formatSeconds(offsetMs) },
            )
            TextButton(onClick = { onOffset(offsetMs + STEP_MS) }) { Text("+0,1 s") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(offsetLabel(offsetMs), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { onOffset(0L) }, enabled = offsetMs != 0L) { Text("Volver a 0") }
        }
    }
}
