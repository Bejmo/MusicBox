package com.musicbox.app.widget

import android.graphics.Bitmap
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.musicbox.app.artwork.ArtworkLoader

private enum class ColorChoice(val label: String) {
    Background("Color de fondo"),
    Primary("Color primario"),
    Secondary("Color secundario"),
}

private fun WidgetAppearance.color(choice: ColorChoice) = when (choice) {
    ColorChoice.Background -> background
    ColorChoice.Primary -> primary
    ColorChoice.Secondary -> secondary
}

private fun WidgetAppearance.withColor(choice: ColorChoice, color: Int) = when (choice) {
    ColorChoice.Background -> copy(background = color)
    ColorChoice.Primary -> copy(primary = color)
    ColorChoice.Secondary -> copy(secondary = color)
}

@Composable
internal fun WidgetSettingsScreen(content: WidgetContent, saved: WidgetAppearance, onAccept: (WidgetAppearance) -> Unit) {
    var appearance by remember { mutableStateOf(saved) }
    var editing by remember { mutableStateOf<ColorChoice?>(null) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
        Box(Modifier.fillMaxWidth().weight(1f).padding(16.dp), contentAlignment = Alignment.Center) {
            WidgetPreview(content, appearance)
        }
        Column(
            Modifier.fillMaxWidth()
                .background(Color(0xE6111112), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(20.dp),
        ) {
            Text(
                "Para cambiar el tamaño del widget, mantenlo pulsado en la pantalla de inicio.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.LightGray,
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                ColorChoice.entries.forEach { choice ->
                    Column(
                        Modifier.weight(1f).clickable(role = Role.Button) { editing = choice },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            choice.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.LightGray,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        ColorSwatch(appearance.color(choice))
                    }
                }
            }
            Option("Ocultar siempre la carátula", appearance.hideCover) { appearance = appearance.copy(hideCover = it) }
            Option("Ajustar los colores a la carátula", appearance.coverColors) { appearance = appearance.copy(coverColors = it) }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                OutlinedButton(onClick = { appearance = WidgetAppearance() }) { Text("Reiniciar", color = Color.White) }
                Spacer(Modifier.weight(1f))
                Button(onClick = { onAccept(appearance) }) { Text("Aceptar") }
            }
        }
    }

    editing?.let { choice ->
        ColorDialog(
            title = choice.label,
            initial = appearance.color(choice),
            onAccept = {
                appearance = appearance.withColor(choice, it)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

/** The widget itself, drawn by the same code as on the home screen. */
@Composable
private fun WidgetPreview(content: WidgetContent, appearance: WidgetAppearance) {
    val context = LocalContext.current
    val cover by produceState<Bitmap?>(null, content.track) {
        value = content.track?.let { ArtworkLoader.load(context, it, WIDGET_COVER_DP) }
    }
    AndroidView(
        factory = { FrameLayout(it) },
        update = { frame ->
            frame.removeAllViews()
            frame.addView(playbackWidgetViews(context, content, appearance, cover, interactive = false).apply(context, frame))
        },
        modifier = Modifier.fillMaxWidth().height(265.dp),
    )
}

@Composable
private fun Option(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Color.White, modifier = Modifier.padding(start = 12.dp))
    }
}
