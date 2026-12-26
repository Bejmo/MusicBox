package com.musicbox.app.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import com.musicbox.app.download.AudioStreams
import java.io.InterruptedIOException

private const val STREAM_SCHEME = "youtube"

/** Where the player reads a song that is not in the library. */
internal fun streamUri(videoId: String): Uri = Uri.fromParts(STREAM_SCHEME, videoId, null)

/** Reads the songs of [streamUri] for ExoPlayer. */
@UnstableApi
internal class StreamDataSource(private val streams: AudioStreams) : BaseDataSource(true) {
    private var reader: AudioStreams.Reader? = null
    private var uri: Uri? = null
    private var remaining = C.LENGTH_UNSET.toLong()

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        uri = dataSpec.uri
        remaining = dataSpec.length
        reader = streams.open(dataSpec.uri.schemeSpecificPart, dataSpec.position)
        transferStarted(dataSpec)
        // How long it is cannot be told until it is complete.
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val wanted = if (remaining > 0L) minOf(length.toLong(), remaining).toInt() else length
        val count = try {
            checkNotNull(reader).read(buffer, offset, wanted)
        } catch (_: InterruptedException) {
            // How the player stops a load.
            throw InterruptedIOException()
        }
        if (count < 0) return C.RESULT_END_OF_INPUT
        if (remaining > 0L) remaining -= count
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        val opened = reader ?: return
        reader = null
        opened.close()
        transferEnded()
    }
}
