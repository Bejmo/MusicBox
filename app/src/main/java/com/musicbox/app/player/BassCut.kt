package com.musicbox.app.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/** Takes the bass out of 16-bit audio. With the bass at 1 the audio stays as it was. */
internal class BassFilter(sampleRate: Int, private val channels: Int, private var bass: Float) {
    private val smoothing = 1f - exp(-2.0 * PI * CUTOFF_HZ / sampleRate).toFloat()
    private val bassStep = 1f / (sampleRate * RAMP_SECONDS)

    // Two filters in a row, for a clearer cut.
    private val firstLow = FloatArray(channels)
    private val secondLow = FloatArray(channels)

    /** Filters whole frames from [input] to [output], moving little by little to [target] so that it does not click. */
    fun process(input: ByteBuffer, output: ByteBuffer, target: Float) {
        while (input.hasRemaining()) {
            bass = if (abs(target - bass) <= bassStep) target else if (target > bass) bass + bassStep else bass - bassStep
            val cut = 1f - bass
            for (channel in 0 until channels) {
                val sample = input.short
                firstLow[channel] += smoothing * (sample - firstLow[channel])
                val once = sample - cut * firstLow[channel]
                secondLow[channel] += smoothing * (once - secondLow[channel])
                val twice = once - cut * secondLow[channel]
                output.putShort(if (cut == 0f) sample else twice.roundToInt().coerceIn(-32_768, 32_767).toShort())
            }
        }
    }

    private companion object {
        const val CUTOFF_HZ = 180.0
        const val RAMP_SECONDS = 0.05f
    }
}

/** Puts a [BassFilter] in a player. [bass] can be changed from any thread, and is heard after what is already buffered. */
@UnstableApi
internal class BassCutProcessor : BaseAudioProcessor() {
    @Volatile
    var bass = 1f
    private var filter: BassFilter? = null

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val output = replaceOutputBuffer(inputBuffer.remaining())
        filter?.process(inputBuffer, output, bass)
        output.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        filter = BassFilter(inputAudioFormat.sampleRate, inputAudioFormat.channelCount, bass)
    }

    override fun onReset() {
        filter = null
    }
}
