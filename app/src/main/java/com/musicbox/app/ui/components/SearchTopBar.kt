package com.musicbox.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.musicbox.app.ui.theme.AppSurface

/** The search of one list. */
internal class SearchState {
    var visible by mutableStateOf(false)
        private set
    var query by mutableStateOf("")

    fun open() {
        visible = true
    }

    fun close() {
        visible = false
        query = ""
    }
}

/**
 * Title with the search and the menu of a list. While searching, the text field takes the place of the title.
 *
 * @param active whether the screen is in front, so that Back closes its search.
 * @param tabs go below, or in place of the title where height is short.
 * @param onBack shows the back button.
 * @param onSettings shows the settings button, in the corner.
 * @param menu options of the "more" button, hidden when null. They call what they are given to close it.
 */
@Composable
internal fun SearchTopBar(
    title: String,
    search: SearchState,
    searchHint: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    titleAlpha: () -> Float = { 1f },
    tabs: (@Composable () -> Unit)? = null,
    canSearch: Boolean = true,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    menu: (@Composable (close: () -> Unit) -> Unit)? = null,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(search.visible) {
        if (search.visible) {
            withFrameNanos { }
            focusRequester.requestFocus()
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }
    BackHandler(enabled = active && search.visible) { search.close() }
    val tabsAsTitle = tabs != null && isLowAndWide()
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (search.visible) {
            SearchField(
                search.query,
                onQuery = { search.query = it },
                hint = searchHint,
                onClear = search::close,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 4.dp).focusRequester(focusRequester),
                clearLabel = "Cerrar búsqueda",
            )
            return@Row
        }
        if (onBack != null) BarButton(MusicBoxIcon.Back, "Volver", onClick = onBack)
        if (tabsAsTitle) Box(Modifier.weight(1f)) { tabs() } else Text(
            title,
            style = if (onBack == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).graphicsLayer { alpha = titleAlpha() },
        )
        if (canSearch) BarButton(MusicBoxIcon.Search, "Buscar", onClick = search::open)
        if (menu != null) {
            var expanded by remember { mutableStateOf(false) }
            Box {
                BarButton(MusicBoxIcon.More, "Más opciones", onClick = { expanded = true })
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { menu { expanded = false } }
            }
        }
        if (onSettings != null) BarButton(MusicBoxIcon.Settings, "Ajustes", onSettings)
    }
    if (tabs != null && !tabsAsTitle) tabs()
}

/** Rounded field to type a search. */
@Composable
internal fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    hint: String,
    /** Hides the button when null. */
    onClear: (() -> Unit)?,
    modifier: Modifier = Modifier,
    clearLabel: String = "Borrar búsqueda",
) {
    val keyboard = LocalSoftwareKeyboardController.current
    TextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier,
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { MusicBoxIcon(MusicBoxIcon.Search, tint = Color.LightGray, size = 22.dp) },
        trailingIcon = if (onClear == null) null else ({ BarButton(MusicBoxIcon.Close, clearLabel, size = 20.dp, onClick = onClear) }),
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = AppSurface,
            unfocusedContainerColor = AppSurface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
    )
}

/** Plain icon button for bars and headers. */
@Composable
internal fun BarButton(
    icon: MusicBoxIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    size: Dp = 24.dp,
    enabled: Boolean = true,
    active: Boolean = false,
) {
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        MusicBoxIcon(icon, tint = if (enabled) tint else tint.copy(alpha = 0.3f), size = size, active = active)
    }
}
