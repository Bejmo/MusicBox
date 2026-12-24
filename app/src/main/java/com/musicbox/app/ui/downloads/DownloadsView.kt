package com.musicbox.app.ui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.download.DownloadQueueItem
import com.musicbox.app.download.DownloadState
import com.musicbox.app.download.formatRemainingTime
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface

@Composable
internal fun DownloadsView(
    state: DownloadState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRetryFailed: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Text(
            if (state.isDownloading) "Descargas · ${state.pendingCount} pendientes" else "Descargas",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
        )
        state.remainingMs?.let {
            Text(
                "Tiempo restante aproximado: ${formatRemainingTime(it)}",
                color = Color.LightGray,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
        }
        Button(onClick = onDownload, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            MusicBoxIcon(MusicBoxIcon.Downloads, tint = Color.White, size = 20.dp)
            Spacer(Modifier.size(8.dp))
            Text("Descargar de YouTube")
        }
        val retryable = state.retryableCount
        if (state.isDownloading) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("Cancelar descarga")
            }
        } else if (retryable > 0) {
            OutlinedButton(onClick = onRetryFailed, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("Reintentar fallidas ($retryable)")
            }
        }
        if (state.items.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(if (state.isDownloading) "Preparando la lista…" else "No hay canciones pendientes", style = MaterialTheme.typography.titleLarge)
                if (state.message.isNotBlank()) Text(state.message, color = Color.LightGray, modifier = Modifier.padding(top = 12.dp))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.items, key = { it.id }) { DownloadCard(it) }
            }
            if (state.message.isNotBlank()) Text(state.message, color = Color.LightGray, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            if (state.isDownloading) {
                Text("Las canciones completadas desaparecen de esta lista automáticamente.",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            }
        }
    }
}

@Composable
private fun DownloadCard(item: DownloadQueueItem) {
    Surface(color = AppSurface, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.artist.isNotBlank()) Text(item.artist, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val text = when {
                    item.unavailable -> "No disponible · ${item.error}"
                    item.error != null -> "Error · ${item.error}"
                    else -> item.status
                }
                Text(text, color = if (item.canRetry) MaterialTheme.colorScheme.error else Color.LightGray,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                item.progress?.let { Text("${(it * 100).toInt()}%", style = MaterialTheme.typography.bodySmall) }
            }
            val progress = item.progress
            if (item.error != null) return@Column
            if (progress == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), color = AppAccent)
            } else {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), color = AppAccent)
            }
        }
    }
}
