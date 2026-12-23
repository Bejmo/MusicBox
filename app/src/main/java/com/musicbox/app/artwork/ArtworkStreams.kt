package com.musicbox.app.artwork

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.net.URL

/** Opens cover art from the network, a file or a content provider. */
internal fun openArtworkStream(context: Context, uri: Uri): InputStream? = when (uri.scheme) {
    "http", "https" -> URL(uri.toString()).openConnection().apply {
        connectTimeout = 5_000
        readTimeout = 5_000
    }.getInputStream()
    "file" -> File(uri.path.orEmpty()).inputStream()
    else -> context.contentResolver.openInputStream(uri)
}
