package com.musicbox.app.player

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import com.musicbox.app.data.MusicTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Finds the silence at both ends of the songs that are about to be mixed. Main thread only. */
internal class AudioEdgesReader(private val scope: CoroutineScope) {
    /** Null while it is being read, or if it could not be. */
    private val known = HashMap<String, AudioEdges?>()

    /** Forgets the songs other than these two, and reads the ones that are missing in the background. */
    fun keep(current: MusicTrack, next: MusicTrack) {
        val tracks = listOf(current, next).filterNot { it.playsFromYouTube }
        known.keys.retainAll(tracks.mapTo(HashSet()) { it.filePath })
        tracks.map { it.filePath }.filterNot(known::containsKey).forEach { path ->
            known[path] = null
            scope.launch {
                val edges = withContext(Dispatchers.IO) {
                    runCatching { readAudioEdges(path) }.onFailure { Log.w(TAG, "Could not read the silences of a song", it) }.getOrNull()
                }
                if (path in known) known[path] = edges
            }
        }
    }

    fun of(track: MusicTrack): AudioEdges? = known[track.filePath]

    private companion object {
        const val TAG = "AudioEdgesReader"
    }
}

/** The longest silence that is looked for at each end. */
private const val SEARCHED_US = 20_000_000L

/** About -45 dB. */
private const val SILENCE_LEVEL = 184.0

/** Kept before the first sound, so as not to clip its attack. */
private const val MARGIN_MS = 50L
private const val WAIT_US = 10_000L
private const val MAX_IDLE_ROUNDS = 300

/** Decodes only the start and the end of the song. */
private fun readAudioEdges(path: String): AudioEdges? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(path)
        val index = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: return null
        extractor.selectTrack(index)
        val format = extractor.getTrackFormat(index)
        val durationUs = format.getLong(MediaFormat.KEY_DURATION)
        val decoder = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME))).also { codec = it }
        decoder.configure(format, null, null, 0)
        decoder.start()

        var startUs = 0L
        decode(extractor, decoder) { timeUs, loud ->
            if (loud) startUs = timeUs
            !loud && timeUs < SEARCHED_US
        }

        decoder.flush()
        val fromUs = (durationUs - SEARCHED_US).coerceAtLeast(0L)
        extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        // Without an index it goes back to the start, and would decode the whole song.
        if (extractor.sampleTime < fromUs - SEARCHED_US) return AudioEdges(startMs(startUs), durationUs / 1_000)
        var endUs = fromUs
        decode(extractor, decoder) { timeUs, loud ->
            if (loud) endUs = timeUs
            true
        }
        // The time is that of the start of the last piece with sound.
        return AudioEdges(startMs(startUs), minOf(endUs / 1_000 + MARGIN_MS, durationUs / 1_000))
    } finally {
        codec?.release()
        extractor.release()
    }
}

private fun startMs(startUs: Long) = (startUs / 1_000 - MARGIN_MS).coerceAtLeast(0L)

/** Decodes from where [extractor] is until the end or until [onPiece] returns false. */
private fun decode(extractor: MediaExtractor, decoder: MediaCodec, onPiece: (timeUs: Long, loud: Boolean) -> Boolean) {
    val info = MediaCodec.BufferInfo()
    var inputEnded = false
    var idleRounds = 0
    while (idleRounds < MAX_IDLE_ROUNDS) {
        if (!inputEnded) {
            val input = decoder.dequeueInputBuffer(0L)
            if (input >= 0) {
                val size = extractor.readSampleData(checkNotNull(decoder.getInputBuffer(input)), 0)
                inputEnded = size < 0
                if (inputEnded) {
                    decoder.queueInputBuffer(input, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                } else {
                    decoder.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                    extractor.advance()
                }
            }
        }
        val output = decoder.dequeueOutputBuffer(info, WAIT_US)
        if (output < 0) {
            idleRounds++
            continue
        }
        idleRounds = 0
        val format = decoder.getOutputFormat(output)
        check(!format.containsKey(MediaFormat.KEY_PCM_ENCODING) || format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_16BIT)
        val goOn = info.size == 0 || onPiece(info.presentationTimeUs, isLoud(checkNotNull(decoder.getOutputBuffer(output)), info))
        val ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
        decoder.releaseOutputBuffer(output, false)
        if (ended || !goOn) return
    }
    error("The decoder does not answer")
}

private fun isLoud(buffer: ByteBuffer, info: MediaCodec.BufferInfo): Boolean {
    buffer.position(info.offset).limit(info.offset + info.size)
    val samples = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
    val count = samples.remaining()
    if (count == 0) return false
    var sum = 0.0
    while (samples.hasRemaining()) samples.get().let { sum += it.toDouble() * it }
    return sqrt(sum / count) > SILENCE_LEVEL
}
