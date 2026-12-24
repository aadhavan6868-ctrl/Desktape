package com.example.audio

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates cozy, royalty-free procedural lo-fi Rhodes chord progressions as real local WAV files
 * so playback works immediately on launch with zero ads, zero network dependency, and full EQ/seek support.
 */
object DemoTrackGenerator {

    private const val SAMPLE_RATE = 22050
    private const val CHANNELS = 1
    private const val BITS_PER_SAMPLE = 16

    data class DemoBlueprint(
        val id: String,
        val fileName: String,
        val durationSec: Int,
        val bpm: Double,
        val chordsHz: List<List<Double>>,
        val melodyNotesHz: List<Double>,
        val warmth: Double
    )

    val blueprints = listOf(
        DemoBlueprint(
            id = "demo_midnight_tea",
            fileName = "midnight_tea.wav",
            durationSec = 28,
            bpm = 74.0,
            chordsHz = listOf(
                listOf(174.61, 220.00, 261.63, 329.63), // Fmaj7
                listOf(164.81, 196.00, 246.94, 293.66), // Em7
                listOf(146.83, 174.61, 220.00, 261.63), // Dm7
                listOf(130.81, 164.81, 196.00, 246.94)  // Cmaj7
            ),
            melodyNotesHz = listOf(523.25, 493.88, 440.00, 392.00, 329.63, 392.00, 440.00, 349.23),
            warmth = 0.82
        ),
        DemoBlueprint(
            id = "demo_rainy_window",
            fileName = "rainy_window.wav",
            durationSec = 28,
            bpm = 68.0,
            chordsHz = listOf(
                listOf(196.00, 246.94, 293.66, 369.99), // Gmaj7
                listOf(164.81, 196.00, 246.94, 329.63), // Em9
                listOf(130.81, 164.81, 196.00, 246.94), // Cmaj7
                listOf(146.83, 185.00, 220.00, 261.63)  // D7
            ),
            melodyNotesHz = listOf(587.33, 523.25, 493.88, 392.00, 440.00, 493.88, 369.99, 392.00),
            warmth = 0.90
        ),
        DemoBlueprint(
            id = "demo_golden_meadow",
            fileName = "golden_meadow.wav",
            durationSec = 26,
            bpm = 84.0,
            chordsHz = listOf(
                listOf(220.00, 261.63, 329.63, 392.00), // Am7
                listOf(174.61, 220.00, 261.63, 329.63), // Fmaj7
                listOf(130.81, 164.81, 196.00, 246.94), // Cmaj7
                listOf(196.00, 246.94, 293.66, 349.23)  // G7
            ),
            melodyNotesHz = listOf(659.25, 587.33, 523.25, 440.00, 523.25, 587.33, 493.88, 523.25),
            warmth = 0.72
        ),
        DemoBlueprint(
            id = "demo_vinyl_desk",
            fileName = "vinyl_desk.wav",
            durationSec = 30,
            bpm = 72.0,
            chordsHz = listOf(
                listOf(155.56, 196.00, 233.08, 293.66), // Ebmaj7
                listOf(130.81, 155.56, 196.00, 233.08), // Cm7
                listOf(174.61, 207.65, 261.63, 311.13), // Fm7
                listOf(116.54, 146.83, 174.61, 207.65)  // Bb7
            ),
            melodyNotesHz = listOf(466.16, 392.00, 415.30, 523.25, 466.16, 349.23, 392.00, 311.13),
            warmth = 0.88
        ),
        DemoBlueprint(
            id = "demo_paper_clouds",
            fileName = "paper_clouds.wav",
            durationSec = 26,
            bpm = 80.0,
            chordsHz = listOf(
                listOf(146.83, 185.00, 220.00, 277.18), // Dmaj7
                listOf(123.47, 146.83, 185.00, 220.00), // Bm7
                listOf(196.00, 246.94, 293.66, 369.99), // Gmaj7
                listOf(164.81, 207.65, 246.94, 293.66)  // E7/A mood
            ),
            melodyNotesHz = listOf(554.37, 493.88, 440.00, 369.99, 440.00, 493.88, 554.37, 440.00),
            warmth = 0.78
        )
    )

    suspend fun ensureDemoFiles(context: Context): Map<String, File> = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "demo_tracks").apply { mkdirs() }
        val result = mutableMapOf<String, File>()
        for (bp in blueprints) {
            val file = File(dir, bp.fileName)
            if (!file.exists() || file.length() < 10_000L) {
                synthesizeWav(bp, file)
            }
            result[bp.id] = file
        }
        result
    }

    private fun synthesizeWav(bp: DemoBlueprint, outFile: File) {
        val totalSamples = SAMPLE_RATE * bp.durationSec
        val dataBytes = totalSamples * 2
        val beatSec = 60.0 / bp.bpm
        val chordSec = beatSec * 4.0
        val rand = Random(bp.id.hashCode())
        var prevLp = 0.0

        BufferedOutputStream(FileOutputStream(outFile)).use { out ->
            // Write standard 44-byte PCM WAV header
            out.write("RIFF".toByteArray())
            writeIntLE(out, 36 + dataBytes)
            out.write("WAVEfmt ".toByteArray())
            writeIntLE(out, 16)
            writeShortLE(out, 1) // PCM
            writeShortLE(out, CHANNELS)
            writeIntLE(out, SAMPLE_RATE)
            writeIntLE(out, SAMPLE_RATE * CHANNELS * (BITS_PER_SAMPLE / 8))
            writeShortLE(out, CHANNELS * (BITS_PER_SAMPLE / 8))
            writeShortLE(out, BITS_PER_SAMPLE)
            out.write("data".toByteArray())
            writeIntLE(out, dataBytes)

            val buffer = ByteArray(4096)
            var bufIdx = 0

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / SAMPLE_RATE
                val chordIndex = ((t / chordSec).toInt()) % bp.chordsHz.size
                val chordT = t % chordSec
                val chord = bp.chordsHz[chordIndex]

                // Gentle Rhodes attack/decay envelope
                val chordAttack = (chordT / 0.08).coerceAtMost(1.0)
                val chordDecay = exp(-chordT * 0.68)
                val env = chordAttack * chordDecay

                // Subtle tape wobble
                val wobble = 1.0 + 0.0018 * sin(2.0 * PI * 0.45 * t)

                var sample = 0.0
                for (noteHz in chord) {
                    val f = noteHz * wobble
                    sample += 0.20 * sin(2.0 * PI * f * t)
                    sample += 0.06 * sin(2.0 * PI * f * 2.0 * t) * exp(-chordT * 1.9)
                }

                // Warm sub-bass root note
                val bassHz = chord.first() * 0.5
                sample += 0.24 * sin(2.0 * PI * bassHz * t) * (0.65 + 0.35 * exp(-chordT * 1.2))

                // Soft music-box / electric piano melody notes
                val melStepSec = beatSec * 1.0
                val melIdx = (t / melStepSec).toInt()
                val melT = t % melStepSec
                if (melIdx % 2 == 0 || melIdx % 7 == 0) {
                    val melFreq = bp.melodyNotesHz[melIdx % bp.melodyNotesHz.size]
                    val melEnv = (melT / 0.025).coerceAtMost(1.0) * exp(-melT * 2.8)
                    sample += 0.14 * sin(2.0 * PI * melFreq * wobble * t) * melEnv
                    sample += 0.035 * sin(2.0 * PI * melFreq * 2.0 * t) * melEnv * exp(-melT * 4.5)
                }

                // Soft dusty kick on beats 1 & 3, gentle brush snare on 2 & 4
                val beatT = t % beatSec
                val beatInBar = ((t / beatSec).toInt()) % 4
                if (beatInBar == 0 || beatInBar == 2) {
                    val kickEnv = exp(-beatT * 22.0)
                    val kickFreq = 58.0 + 62.0 * exp(-beatT * 28.0)
                    sample += 0.18 * sin(2.0 * PI * kickFreq * beatT) * kickEnv
                } else {
                    val brushEnv = exp(-beatT * 26.0)
                    sample += (rand.nextDouble() - 0.5) * 0.06 * brushEnv
                }

                // Gentle vinyl room dust
                sample += (rand.nextDouble() - 0.5) * 0.008
                if (rand.nextDouble() < 0.00025) {
                    sample += (rand.nextDouble() - 0.5) * 0.12
                }

                // Simple one-pole low-pass warmth filter
                val alpha = 1.0 - (bp.warmth * 0.62)
                prevLp += alpha * (sample - prevLp)

                // Smooth fade in/out at loop boundaries
                val fadeIn = (t / 0.45).coerceAtMost(1.0)
                val fadeOut = ((bp.durationSec - t) / 0.75).coerceAtMost(1.0)
                val outSample = (prevLp * fadeIn * fadeOut * 0.72).coerceIn(-0.95, 0.95)

                val pcm = (outSample * 32767.0).toInt().toShort()
                buffer[bufIdx++] = (pcm.toInt() and 0xFF).toByte()
                buffer[bufIdx++] = ((pcm.toInt() shr 8) and 0xFF).toByte()
                if (bufIdx >= buffer.size) {
                    out.write(buffer, 0, bufIdx)
                    bufIdx = 0
                }
            }
            if (bufIdx > 0) {
                out.write(buffer, 0, bufIdx)
            }
        }
    }

    private fun writeIntLE(out: BufferedOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
        out.write((value shr 16) and 0xFF)
        out.write((value shr 24) and 0xFF)
    }

    private fun writeShortLE(out: BufferedOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }
}
