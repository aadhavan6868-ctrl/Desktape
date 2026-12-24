package com.example

import com.example.audio.BiquadFilter
import com.example.audio.PinkNoiseFilter
import com.example.audio.ProceduralRainGenerator
import com.example.data.AmbienceState
import com.example.data.RainPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class RainGeneratorTest {

    @Test
    fun `pink noise filter outputs finite non-silent bounded samples`() {
        val rand = Random(7)
        val pink = PinkNoiseFilter()
        var energy = 0.0
        repeat(4000) {
            val s = pink.nextSample(rand.nextDouble() * 2.0 - 1.0)
            assertTrue("Expected finite pink noise sample", s.isFinite())
            assertTrue("Pink noise sample too loud: $s", abs(s) < 2.0)
            energy += s * s
        }
        val rms = sqrt(energy / 4000.0)
        assertTrue("Expected audible pink noise RMS > 0.05, got $rms", rms > 0.05)
    }

    @Test
    fun `biquad lowpass attenuates high frequencies relative to low frequencies`() {
        val sr = 22050.0
        val lowFilter = BiquadFilter(sr).apply { configure(BiquadFilter.Type.LOWPASS, 600.0) }
        val highFilter = BiquadFilter(sr).apply { configure(BiquadFilter.Type.LOWPASS, 600.0) }

        var lowEnergy = 0.0
        var highEnergy = 0.0
        for (n in 0 until 2000) {
            val lowOut = lowFilter.process(sin(2.0 * PI * 200.0 * n / sr))
            val highOut = highFilter.process(sin(2.0 * PI * 5000.0 * n / sr))
            if (n >= 400) {
                lowEnergy += lowOut * lowOut
                highEnergy += highOut * highOut
            }
        }
        assertTrue("Expected 200Hz energy ($lowEnergy) >> 5kHz energy ($highEnergy)", lowEnergy > highEnergy * 10.0)
    }

    @Test
    fun `procedural rain generator respects zero volume and clamps loud settings`() {
        val gen = ProceduralRainGenerator(sampleRate = 22050, seed = 99L)
        repeat(100) {
            assertEquals(0.0, gen.nextSample(volume = 0f, toneHz = 1600f, droplets = 0.5f), 0.0)
        }
        var maxAbs = 0.0
        var sumSq = 0.0
        val count = 4410
        repeat(count) {
            val s = gen.nextSample(volume = 1f, toneHz = 3200f, droplets = 1f)
            assertTrue(s.isFinite())
            assertTrue("Expected soft-limited sample <= 0.92, got $s", abs(s) <= 0.9201)
            maxAbs = maxOf(maxAbs, abs(s))
            sumSq += s * s
        }
        assertTrue("Expected audible rain output", sqrt(sumSq / count) > 0.01)
        assertTrue("Expected non-zero peak", maxAbs > 0.05)
    }

    @Test
    fun `higher tone filter cutoff lets more high-frequency rain energy through`() {
        val darkGen = ProceduralRainGenerator(sampleRate = 22050, seed = 55L)
        val brightGen = ProceduralRainGenerator(sampleRate = 22050, seed = 55L)
        var darkRms = 0.0
        var brightRms = 0.0
        val n = 6000
        repeat(n) {
            val d = darkGen.nextSample(0.75f, toneHz = 500f, droplets = 0f)
            val b = brightGen.nextSample(0.75f, toneHz = 3500f, droplets = 0f)
            darkRms += d * d
            brightRms += b * b
        }
        assertTrue("Expected bright rain ($brightRms) > dark muffled rain ($darkRms)", brightRms > darkRms)
    }

    @Test
    fun `ambience state flags reflect standalone rain activation`() {
        val off = AmbienceState()
        assertFalse(off.isRainActive)
        assertFalse(off.isAnyActive)

        val rainOnly = off.copy(rain = RainPreset.STEADY.defaultIntensity)
        assertTrue(rainOnly.isRainActive)
        assertTrue(rainOnly.isAnyActive)
    }
}
