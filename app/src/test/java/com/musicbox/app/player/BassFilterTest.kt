package com.musicbox.app.player

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class BassFilterTest {
    private fun tone(hertz: Int) = ShortArray(RATE) { (10_000 * sin(2 * PI * hertz * it / RATE)).toInt().toShort() }

    private fun filter(samples: ShortArray, from: Float, target: Float): ShortArray {
        val input = ByteBuffer.allocate(samples.size * 2).apply { asShortBuffer().put(samples) }
        val output = ByteBuffer.allocate(samples.size * 2)
        BassFilter(RATE, channels = 1, bass = from).process(input, output, target)
        output.flip()
        return ShortArray(samples.size).also { output.asShortBuffer().get(it) }
    }

    /** Of the second half, once the filter has settled. */
    private fun level(samples: ShortArray) = sqrt(samples.drop(RATE / 2).sumOf { it.toDouble() * it } / (RATE / 2))

    @Test
    fun `with all the bass the audio does not change`() {
        assertArrayEquals(tone(60), filter(tone(60), from = 1f, target = 1f))
    }

    @Test
    fun `without bass only the low sounds go away`() {
        assertTrue(level(filter(tone(60), 0f, 0f)) < 0.15 * level(tone(60)))
        assertTrue(level(filter(tone(2_000), 0f, 0f)) > 0.95 * level(tone(2_000)))
    }

    @Test
    fun `the change has no jumps`() {
        val samples = tone(60)
        val steepest = samples.toList().zipWithNext { a, b -> kotlin.math.abs(b - a) }.max()
        val changed = filter(samples, from = 1f, target = 0f).toList().zipWithNext { a, b -> kotlin.math.abs(b - a) }.max()
        assertTrue("$changed > $steepest", changed < steepest * 2)
    }

    private companion object {
        const val RATE = 44_100
    }
}
