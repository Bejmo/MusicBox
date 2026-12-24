package com.musicbox.app.widget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** A color in the terms of the sliders. Kept apart from its ARGB value, which forgets the hue of a gray. */
private data class SliderColor(val hue: Float, val saturation: Float, val brightness: Float, val opacity: Float) {
    fun toArgb(): Int = android.graphics.Color.HSVToColor(
        (opacity * 255).roundToInt(),
        floatArrayOf(hue, saturation, brightness),
    )

    /** Moving a color slider on a transparent or black color has to show something. */
    fun visible() = if (opacity == 0f) copy(opacity = 1f) else this

    fun withHue(hue: Float) = copy(
        hue = hue,
        saturation = if (saturation == 0f) 1f else saturation,
        brightness = if (brightness == 0f) 0.5f else brightness,
    ).visible()

    companion object {
        fun of(color: Int): SliderColor {
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }
            return SliderColor(hsv[0], hsv[1], hsv[2], (color ushr 24) / 255f)
        }
    }
}

private fun hex(color: Int) = "%08X".format(color)

/** Picks any color, transparent included, with sliders or by its hexadecimal code. */
@Composable
internal fun ColorDialog(title: String, initial: Int, onAccept: (Int) -> Unit, onDismiss: () -> Unit) {
    var color by remember { mutableStateOf(SliderColor.of(initial)) }
    var code by remember { mutableStateOf(hex(initial)) }
    fun change(changed: SliderColor) {
        color = changed
        code = hex(changed.toArgb())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorSwatch(color.toArgb())
                    OutlinedTextField(
                        value = code,
                        onValueChange = { text ->
                            code = text
                            parseHexColor(text)?.let { color = SliderColor.of(it) }
                        },
                        label = { Text("Código (AARRGGBB)") },
                        isError = parseHexColor(code) == null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp),
                    )
                }
                Channel("Opacidad", color.opacity) { change(color.copy(opacity = it)) }
                Channel("Tono", color.hue / 360f) { change(color.withHue(it * 360f)) }
                Channel("Saturación", color.saturation) { change(color.copy(saturation = it).visible()) }
                Channel("Brillo", color.brightness) { change(color.copy(brightness = it).visible()) }
                TextButton(onClick = { change(color.copy(opacity = 0f)) }) { Text("Transparente") }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAccept(color.toArgb()) }, enabled = parseHexColor(code) != null) { Text("Aceptar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun Channel(label: String, value: Float, onChange: (Float) -> Unit) {
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
    Slider(value = value, onValueChange = onChange, modifier = Modifier.semantics { contentDescription = label })
}

/** A color over a checkerboard, which shows how transparent it is. */
@Composable
internal fun ColorSwatch(color: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(8.dp)
    Canvas(modifier.size(48.dp).clip(shape).border(1.dp, Color.Gray, shape)) {
        val cell = size.width / 4
        repeat(16) { index ->
            val row = index / 4
            val column = index % 4
            drawRect(if ((row + column) % 2 == 0) Color.White else Color.Gray, Offset(column * cell, row * cell), Size(cell, cell))
        }
        drawRect(Color(color))
    }
}
