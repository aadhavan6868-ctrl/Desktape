package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.data.AmbienceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural Web-Audio-style ambient soundscape mixer running on Android AudioTrack.
 * Layers Rain, Vinyl Crackle, Forest Wind, and Cafe Hum softly underneath any playing song.
 */
class AmbienceEngine(private val scope: CoroutineScope) {

    @Volatile
    private var state = AmbienceState()
    private var renderJob: Job? = null
    private val trackMutex = Mutex()

    private val sampleRate = 22050
    private val chunkFrames = 1024

    fun updateState(newState: AmbienceState) {
        state = newState
        if (newState.isAnyActive) {
            startIfNeeded()
        } else {
            stop()
        }
    }

    fun release() {
        stop()
    }

    private fun startIfNeeded() {
        if (renderJob?.isActive == true) return
        renderJob = scope.launch(Dispatchers.Default) {
            trackMutex.withLock {
                if (!isActive || !state.isAnyActive) return@launch
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(chunkFrames * 2)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val pcm = ShortArray(chunkFrames)
            val rand = Random(42)

            // Filter & generator states
            val rainGenerator = ProceduralRainGenerator(sampleRate = sampleRate, seed = 1337L)
            var windLp = 0.0
            var windLp2 = 0.0
            var cafeLp = 0.0
            var cafeLp2 = 0.0
            var crackleDecay = 0.0
            var crackleSign = 1.0
            var sampleIdx = 0L

            try {
                track.play()
                while (isActive && state.isAnyActive) {
                    val s = state
                    for (i in pcm.indices) {
                        val t = sampleIdx.toDouble() / sampleRate
                        val white = rand.nextDouble() * 2.0 - 1.0
                        var out = 0.0

                        // 1. Standalone Rain: Paul Kellet pink noise + HP/LP biquad filters + droplet patter
                        if (s.isRainActive) {
                            out += rainGenerator.nextSample(
                                volume = s.rain,
                                toneHz = s.rainToneHz,
                                droplets = s.rainDroplets
                            )
                        }

                        // 2. Vinyl Crackle: subtle warm dust hiss + organic pops
                        if (s.vinylCrackle > 0.01f) {
                            if (rand.nextDouble() < 0.0018) {
                                crackleDecay = 0.35 + rand.nextDouble() * 0.65
                                crackleSign = if (rand.nextBoolean()) 1.0 else -1.0
                            } else {
                                crackleDecay *= 0.88
                            }
                            val pop = crackleSign * crackleDecay * (0.6 + rand.nextDouble() * 0.4)
                            out += (white * 0.035 + pop * 0.42) * s.vinylCrackle * 0.38
                        }

                        // 3. Forest Wind: slowly undulating low-passed breeze
                        if (s.forestWind > 0.01f) {
                            val gust = 0.55 + 0.45 * sin(2.0 * PI * 0.11 * t) *
                                (0.7 + 0.3 * sin(2.0 * PI * 0.043 * t))
                            windLp += 0.035 * (white - windLp)
                            windLp2 += 0.045 * (windLp - windLp2)
                            out += windLp2 * 4.2 * gust * s.forestWind * 0.46
                        }

                        // 4. Cafe Hum: warm cozy low-mid room murmur
                        if (s.cafeHum > 0.01f) {
                            val murmur = 0.72 + 0.28 * sin(2.0 * PI * 0.27 * t)
                            cafeLp += 0.07 * (white - cafeLp)
                            cafeLp2 += 0.05 * (cafeLp - cafeLp2)
                            val roomTone = 0.08 * sin(2.0 * PI * 112.0 * t)
                            out += (cafeLp2 * 3.1 * murmur + roomTone) * s.cafeHum * 0.36
                        }

                        pcm[i] = (out.coerceIn(-0.92, 0.92) * 32767.0).toInt().toShort()
                        sampleIdx++
                    }
                    track.write(pcm, 0, pcm.size)
                }
            } finally {
                runCatching {
                    track.stop()
                    track.release()
                }
            }
            }
        }
    }

    private fun stop() {
        renderJob?.cancel()
        renderJob = null
    }
}
