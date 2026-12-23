package com.musicbox.app.artwork

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Copies a picked image into app storage and returns its file URI. */
internal suspend fun saveCustomArtwork(context: Context, trackId: String, source: Uri): String =
    withContext(Dispatchers.IO) {
        val directory = File(context.filesDir, "artwork").apply { mkdirs() }
        val target = File(directory, "$trackId.artwork")
        context.contentResolver.openInputStream(source)?.use { input -> target.outputStream().use(input::copyTo) }
            ?: error("No se pudo leer la imagen")
        Uri.fromFile(target).toString()
    }
