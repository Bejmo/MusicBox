package com.musicbox.app.ui.lyrics

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.musicbox.app.lyrics.findLyrics
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.theme.AppAccent

/** Text searched in [lines] and which of the lines that contain it is selected. */
@Stable
internal class LyricsSearchState(private val lines: List<String>) {
    var active by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set
    private var selected by mutableIntStateOf(0)

    /** Indexes of the lines that contain the text. */
    val matches by derivedStateOf { if (active) lines.indices.filter { lines[it].findLyrics(query).isNotEmpty() } else emptyList() }
    val currentLine: Int? get() = matches.getOrNull(selected)
    val position: String get() = if (matches.isEmpty()) "0" else "${selected + 1} de ${matches.size}"

    fun open() {
        active = true
    }

    fun close() {
        active = false
        search("")
    }

    fun search(text: String) {
        query = text
        selected = 0
    }

    /** Goes round when it passes the last or the first match. */
    fun move(steps: Int) {
        if (matches.isNotEmpty()) selected = (selected + steps).mod(matches.size)
    }
}

@Composable
internal fun LyricsSearchBar(search: LyricsSearchState) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = search.query,
            onValueChange = search::search,
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            placeholder = { Text("Buscar en la letra", maxLines = 1) },
            suffix = { if (search.query.isNotBlank()) Text(search.position, color = Color.LightGray) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        )
        val found = search.matches.isNotEmpty()
        SearchButton(MusicBoxIcon.MoveUp, "Resultado anterior", found) { search.move(-1) }
        SearchButton(MusicBoxIcon.MoveDown, "Resultado siguiente", found) { search.move(1) }
        SearchButton(MusicBoxIcon.Close, "Cerrar la búsqueda", onClick = search::close)
    }
}

@Composable
private fun SearchButton(icon: MusicBoxIcon, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick, Modifier.semantics { contentDescription = label }, enabled) {
        MusicBoxIcon(icon, tint = if (enabled) Color.White else Color.Gray)
    }
}

/** [text] with the places where [query] appears marked. */
internal fun highlightLyrics(text: String, query: String): AnnotatedString = buildAnnotatedString {
    append(text)
    text.findLyrics(query).forEach { addStyle(SpanStyle(color = Color.White, background = AppAccent.copy(alpha = 0.6f)), it.first, it.last + 1) }
}
