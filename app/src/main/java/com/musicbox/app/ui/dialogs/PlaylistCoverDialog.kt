package com.musicbox.app.ui.dialogs

import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.musicbox.app.artwork.SquareCrop
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.ui.library.PlaylistCover
import com.musicbox.app.ui.theme.AppBackground
import com.musicbox.app.ui.theme.DestructiveText
import kotlinx.coroutines.launch

private const val COVER_DP = 160
private val FRAME_MARGIN = 24.dp

/** Shows the cover of a playlist, to take another one from a picture or go back to the one of its songs. */
@Composable
internal fun PlaylistCoverDialog(
    playlist: MusicPlaylist,
    summary: PlaylistSummary?,
    readPicture: suspend (Uri) -> Bitmap?,
    onSave: (Bitmap) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            picture = readPicture(uri)
            failed = picture == null
        }
    }
    picture?.let {
        PictureEditor(it, onSave, onCancel = { picture = null })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Portada de la playlist") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PlaylistCover(playlist, summary, COVER_DP)
                Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Elegir imagen") }
                if (playlist.artworkUri != null) TextButton(onClick = onRemove) { Text("Quitar portada", color = DestructiveText) }
                if (failed) Text("No se ha podido abrir esa imagen", style = MaterialTheme.typography.bodySmall, color = DestructiveText)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}

/** Moves and zooms the picture under a square frame, which is what is kept. */
@Composable
private fun PictureEditor(original: Bitmap, onSave: (Bitmap) -> Unit, onCancel: () -> Unit) {
    var picture by remember(original) { mutableStateOf(original) }
    var crop by remember(original) { mutableStateOf(SquareCrop(original.width, original.height)) }
    val image = remember(picture) { picture.asImageBitmap() }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(AppBackground).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Ajustar portada", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.padding(top = 16.dp))
            Text(
                "Mueve la imagen y pellizca para ampliarla",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.LightGray,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            Canvas(
                Modifier.weight(1f).fillMaxWidth().clipToBounds()
                    .semantics { contentDescription = "Imagen de la portada" }
                    .pointerInput(Unit) {
                        detectTransformGestures { fingers, pan, zoom, _ ->
                            val frame = frameIn(size.toSize())
                            if (frame.width > 0f) crop = crop.gesture(frame.width, fingers.x - frame.left, fingers.y - frame.top, pan.x, pan.y, zoom)
                        }
                    },
            ) {
                val frame = frameIn(size)
                if (frame.width <= 0f) return@Canvas
                val scale = frame.width / crop.side
                withTransform({
                    translate(frame.left - crop.left * scale, frame.top - crop.top * scale)
                    scale(scale, scale, Offset.Zero)
                }) { drawImage(image) }
                clipRect(frame.left, frame.top, frame.right, frame.bottom, ClipOp.Difference) { drawRect(AppBackground.copy(alpha = 0.7f)) }
                drawRect(Color.White, frame.topLeft, frame.size, style = Stroke(2.dp.toPx()))
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel) { Text("Cancelar") }
                TextButton(onClick = {
                    picture = Bitmap.createBitmap(picture, 0, 0, picture.width, picture.height, Matrix().apply { postRotate(90f) }, true)
                    crop = crop.turned()
                }) { Text("Girar") }
                Button(onClick = { onSave(picture.cut(crop)) }) { Text("Guardar") }
            }
        }
    }
}

/** The largest square that fits, with some room around it. */
private fun Density.frameIn(size: Size): Rect {
    val side = (size.minDimension - FRAME_MARGIN.toPx() * 2).coerceAtLeast(0f)
    return Rect(Offset((size.width - side) / 2, (size.height - side) / 2), Size(side, side))
}

private fun Bitmap.cut(crop: SquareCrop): Bitmap {
    val side = crop.side.toInt().coerceIn(1, minOf(width, height))
    return Bitmap.createBitmap(this, crop.left.toInt().coerceIn(0, width - side), crop.top.toInt().coerceIn(0, height - side), side, side)
}
