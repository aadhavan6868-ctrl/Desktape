package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Paul Kellet's refined 7-stage pink noise generator (-3 dB/octave rolloff).
 * Native DSP equivalent of populating a Web Audio API AudioBuffer with pink noise.
 */
class PinkNoiseFilter {
    private var b0 = 0.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var b3 = 0.0
    private var b4 = 0.0
    private var b5 = 0.0
    private var b6 = 0.0

    fun nextSample(white: Double): Double {
        b0 = 0.99886 * b0 + white * 0.0555179
        b1 = 0.99332 * b1 + white * 0.0750759
        b2 = 0.96900 * b2 + white * 0.1538520
        b3 = 0.86650 * b3 + white * 0.3104856
        b4 = 0.55000 * b4 + white * 0.5329522
        b5 = -0.7616 * b5 - white * 0.0168980
        val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362
        b6 = white * 0.115926
        return pink * 0.11
    }

    fun reset() {
        b0 = 0.0; b1 = 0.0; b2 = 0.0; b3 = 0.0; b4 = 0.0; b5 = 0.0; b6 = 0.0
    }
}

/**
 * RBJ Audio EQ Cookbook biquad filter (matching Web Audio API BiquadFilterNode math).
 */
class BiquadFilter(private val sampleRate: Double) {
    enum class Type { LOWPASS, HIGHPASS, BANDPASS }

    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    private var lastType: Type? = null
    private var lastFreq = -1.0
    private var lastQ = -1.0

    fun configure(type: Type, frequencyHz: Double, q: Double = 0.7071) {
        val clampedFreq = frequencyHz.coerceIn(40.0, sampleRate * 0.44)
        val clampedQ = q.coerceIn(0.1, 12.0)
        if (lastType == type && kotlin.math.abs(clampedFreq - lastFreq) < 0.5 && kotlin.math.abs(clampedQ - lastQ) < 0.005) {
            return
        }
        lastType = type
        lastFreq = clampedFreq
        lastQ = clampedQ

        val omega = 2.0 * PI * clampedFreq / sampleRate
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2.0 * clampedQ)
        val a0: Double

        when (type) {
            Type.LOWPASS -> {
                val oneMinusCos = 1.0 - cosW
                b0 = oneMinusCos / 2.0
                b1 = oneMinusCos
                b2 = oneMinusCos / 2.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW
                a2 = 1.0 - alpha
            }

            Type.HIGHPASS -> {
                val onePlusCos = 1.0 + cosW
                b0 = onePlusCos / 2.0
                b1 = -onePlusCos
                b2 = onePlusCos / 2.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW
                a2 = 1.0 - alpha
            }

            Type.BANDPASS -> {
                b0 = alpha
                b1 = 0.0
                b2 = -alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW
                a2 = 1.0 - alpha
            }
        }

        val invA0 = 1.0 / a0
        b0 *= invA0
        b1 *= invA0
        b2 *= invA0
        a1 *= invA0
        a2 *= invA0
    }

    fun process(sample: Double): Double {
        val out = b0 * sample + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        val safeOut = if (out.isFinite()) out else 0.0
        x2 = x1
        x1 = sample
        y2 = y1
        y1 = safeOut
        return safeOut
    }

    fun reset() {
        x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0
    }
}

/**
 * Standalone procedural rain synthesizer combining:
 * 1) Paul Kellet pink noise -> High-Pass (180 Hz) -> Low-Pass (user tone cutoff) for warm steady rain.
 * 2) Soft slow swell modulation (LFO) mimicking natural rainfall ebb and flow.
 * 3) Band-pass filtered droplet patter layer (2800 Hz, Q = 1.1) scaled by droplet density.
 */
class ProceduralRainGenerator(
    private val sampleRate: Int = 22050,
    seed: Long = 1337L
) {
    private val rand = Random(seed)
    private val pink = PinkNoiseFilter()
    private val bodyHighPass = BiquadFilter(sampleRate.toDouble())
    private val bodyLowPass = BiquadFilter(sampleRate.toDouble())
    private val dropletBandPass = BiquadFilter(sampleRate.toDouble())

    private var dropletEnv = 0.0
    private var sampleIndex = 0L

    init {
        bodyHighPass.configure(BiquadFilter.Type.HIGHPASS, 180.0, 0.7071)
        bodyLowPass.configure(BiquadFilter.Type.LOWPASS, 1600.0, 0.78)
        dropletBandPass.configure(BiquadFilter.Type.BANDPASS, 2800.0, 1.1)
    }

    fun nextSample(volume: Float, toneHz: Float, droplets: Float): Double {
        val vol = volume.coerceIn(0f, 1f).toDouble()
        if (vol <= 0.005) return 0.0

        val tone = toneHz.coerceIn(450f, 4000f).toDouble()
        val dropDensity = droplets.coerceIn(0f, 1f).toDouble()

        bodyLowPass.configure(BiquadFilter.Type.LOWPASS, tone, 0.78)

        val t = sampleIndex.toDouble() / sampleRate.toDouble()
        sampleIndex++

        val white = rand.nextDouble() * 2.0 - 1.0
        val pinkSample = pink.nextSample(white)

        // Slow natural rainfall breathing/swell LFO
        val swell = 0.84 + 0.16 * (
            0.65 * sin(2.0 * PI * 0.085 * t) +
                0.35 * sin(2.0 * PI * 0.031 * t)
            )

        // Primary rainfall body: pink noise -> HPF (180Hz) -> LPF (user toneHz)
        val filteredBody = bodyLowPass.process(bodyHighPass.process(pinkSample)) * 1.65 * swell

        // Window/roof droplet patter layer: sparse decaying impulses -> BPF (2800Hz)
        val triggerProb = 0.00025 + dropDensity * 0.0022
        if (rand.nextDouble() < triggerProb) {
            val strength = 0.35 + rand.nextDouble() * 0.65
            dropletEnv = (dropletEnv + strength).coerceAtMost(1.25)
        } else {
            dropletEnv *= 0.992
        }
        val dropletBurst = dropletBandPass.process(white * dropletEnv) * (0.28 + dropDensity * 0.55)

        val mixed = (filteredBody + dropletBurst) * vol * 0.52
        return mixed.coerceIn(-0.92, 0.92)
    }

    fun reset() {
        pink.reset()
        bodyHighPass.reset()
        bodyLowPass.reset()
        dropletBandPass.reset()
        dropletEnv = 0.0
        sampleIndex = 0L
    }
}
