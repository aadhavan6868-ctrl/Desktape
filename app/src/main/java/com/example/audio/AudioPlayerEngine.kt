package com.example.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.data.AmbienceState
import com.example.data.EqPreset
import com.example.data.SleepTimerOption
import com.example.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class PlayerRuntimeState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val loopAMs: Long? = null,
    val loopBMs: Long? = null,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepRemainingSec: Int? = null,
    val ambience: AmbienceState = AmbienceState(),
    val eqBypassed: Boolean = false,
    val errorMessage: String? = null
)

class AudioPlayerEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onTrackCompleted: () -> Unit,
    private val onRequestNext: () -> Unit,
    private val onRequestPrev: () -> Unit,
    private val onSaveResume: (String, Long) -> Unit,
    private val onLogListening: (Track, Int) -> Unit
) {
    private val _state = MutableStateFlow(PlayerRuntimeState())
    val state: StateFlow<PlayerRuntimeState> = _state.asStateFlow()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val ambienceEngine = AmbienceEngine(scope)
    private var mediaSession: MediaSession? = null

    private var activePlayer: MediaPlayer? = null
    private var fadingOutPlayer: MediaPlayer? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    private var crossfadeSec = 3
    private var playbackSpeed = 1.0f
    private var eqBandsDb: List<Float> = EqPreset.FLAT.bandsDb
    private var bassBoostStrength = 0
    private var masterFadeGain = 1.0f
    private var duckGain = 1.0f
    private var pausedByAudioFocus = false

    private var progressJob: Job? = null
    private var sleepJob: Job? = null
    private var crossfadeJob: Job? = null
    private var lastSaveAtMs = 0L
    private var accumulatedListenSec = 0
    private var audioFocusRequest: AudioFocusRequest? = null

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && _state.value.isPlaying) {
                pause()
            }
        }
    }

    init {
        setupMediaSession()
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        runCatching {
            ContextCompat.registerReceiver(context, noisyReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    private fun setupMediaSession() {
        mediaSession = MediaSession(context, "DesktapeSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = resume()
                override fun onPause() = pause()
                override fun onSkipToNext() = onRequestNext()
                override fun onSkipToPrevious() = onRequestPrev()
                override fun onSeekTo(pos: Long) = seekTo(pos)
                override fun onStop() = pause()
            })
            isActive = true
        }
    }

    fun applySettings(
        crossfadeSeconds: Int,
        speed: Float,
        bandsDb: List<Float>,
        bassBoostLevel: Int
    ) {
        crossfadeSec = crossfadeSeconds.coerceIn(0, 10)
        playbackSpeed = speed.coerceIn(0.5f, 2.0f)
        eqBandsDb = bandsDb
        bassBoostStrength = bassBoostLevel.coerceIn(0, 1000)

        activePlayer?.let {
            applySpeedToPlayer(it, playbackSpeed)
            applyEqToSession()
        }
    }

    fun updateAmbience(ambience: AmbienceState) {
        _state.value = _state.value.copy(ambience = ambience)
        ambienceEngine.updateState(ambience)
    }

    fun playTrack(
        track: Track,
        startPositionMs: Long = 0L,
        autoStart: Boolean = true,
        resolvedStreamUrl: String? = null,
        authBearerToken: String? = null
    ) {
        flushListeningSeconds()
        val location = resolvedStreamUrl ?: track.playableLocation
        if (location.isNullOrBlank()) {
            _state.value = _state.value.copy(
                currentTrack = track,
                isPlaying = false,
                isBuffering = false,
                errorMessage = "No audio source available. Try downloading or adding a direct URL."
            )
            return
        }

        // Cancel any lingering crossfade before swapping players
        crossfadeJob?.cancel()
        crossfadeJob = null
        progressJob?.cancel()
        progressJob = null

        val oldPlayer = activePlayer
        val shouldCrossfade = autoStart && crossfadeSec > 0 && oldPlayer != null && runCatching { oldPlayer.isPlaying }.getOrDefault(false)
        if (shouldCrossfade) {
            fadingOutPlayer?.let { releasePlayerQuietly(it) }
            fadingOutPlayer = oldPlayer
        } else {
            fadingOutPlayer?.let { releasePlayerQuietly(it) }
            fadingOutPlayer = null
            oldPlayer?.let { releasePlayerQuietly(it) }
        }
        releaseEffects()

        // Preserve active sleep fade-out gain if sleep timer is in final 15s
        if (sleepJob?.isActive != true) {
            masterFadeGain = 1.0f
        }
        duckGain = 1.0f
        pausedByAudioFocus = false

        _state.value = _state.value.copy(
            currentTrack = track,
            isPlaying = false,
            isBuffering = true,
            positionMs = startPositionMs,
            durationMs = track.durationMs,
            loopAMs = null,
            loopBMs = null,
            errorMessage = null
        )

        val mp = MediaPlayer()
        activePlayer = mp
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        mp.setOnPreparedListener { prepared ->
            if (activePlayer !== prepared) {
                releasePlayerQuietly(prepared)
                return@setOnPreparedListener
            }
            val dur = prepared.duration.toLong().coerceAtLeast(track.durationMs)
            val clampedStart = if (dur > 0L) startPositionMs.coerceIn(0L, dur) else startPositionMs.coerceAtLeast(0L)
            if (clampedStart in 1 until dur) {
                runCatching { prepared.seekTo(clampedStart.toInt()) }
            }
            attachEffects(prepared.audioSessionId)

            _state.value = _state.value.copy(
                isBuffering = false,
                durationMs = dur,
                positionMs = clampedStart,
                isPlaying = autoStart
            )
            updateMediaSession(track, dur, clampedStart, autoStart)

            if (autoStart) {
                requestAudioFocus()
                val fadeTarget = fadingOutPlayer
                if (shouldCrossfade && fadeTarget != null) {
                    prepared.setVolume(0f, 0f)
                    prepared.start()
                    applySpeedToPlayer(prepared, playbackSpeed)
                    runCrossfade(fadeTarget, prepared, crossfadeSec)
                } else {
                    val g = effectiveGain()
                    prepared.setVolume(g, g)
                    prepared.start()
                    applySpeedToPlayer(prepared, playbackSpeed)
                }
                startProgressLoop()
            }
        }
        mp.setOnCompletionListener { completed ->
            if (activePlayer !== completed) return@setOnCompletionListener
            if (_state.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK) {
                cancelSleepTimer()
                _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                updateMediaSession(track, _state.value.durationMs, 0L, false)
            } else {
                flushListeningSeconds()
                onTrackCompleted()
            }
        }
        mp.setOnErrorListener { failed, what, extra ->
            if (activePlayer === failed) {
                progressJob?.cancel()
                progressJob = null
                releaseEffects()
                releasePlayerQuietly(failed)
                activePlayer = null
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Couldn't play this audio stream (err $what/$extra). Try another track or download it."
                )
            } else {
                releasePlayerQuietly(failed)
            }
            true
        }

        scope.launch(Dispatchers.IO) {
            runCatching {
                when {
                    location.startsWith("content://") -> mp.setDataSource(context, Uri.parse(location))
                    location.startsWith("file://") -> mp.setDataSource(context, Uri.parse(location))
                    location.startsWith("http://") || location.startsWith("https://") -> {
                        val headers = buildMap {
                            put("User-Agent", "Desktape/1.0 (Android)")
                            if (!authBearerToken.isNullOrBlank()) {
                                put("Authorization", "Bearer $authBearerToken")
                            }
                        }
                        mp.setDataSource(context, Uri.parse(location), headers)
                    }
                    File(location).exists() -> mp.setDataSource(location)
                    else -> mp.setDataSource(location)
                }
                if (activePlayer !== mp) {
                    releasePlayerQuietly(mp)
                    return@runCatching
                }
                mp.prepareAsync()
            }.onFailure { err ->
                if (activePlayer === mp) {
                    releaseEffects()
                    releasePlayerQuietly(mp)
                    activePlayer = null
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = err.message ?: "Unable to open audio stream"
                    )
                } else {
                    releasePlayerQuietly(mp)
                }
            }
        }
    }

    private fun effectiveGain(): Float = (masterFadeGain * duckGain).coerceIn(0f, 1f)

    private fun runCrossfade(outP: MediaPlayer, inP: MediaPlayer, seconds: Int) {
        crossfadeJob?.cancel()
        crossfadeJob = scope.launch(Dispatchers.Main) {
            val steps = (seconds * 10).coerceAtLeast(10)
            val delayMs = (seconds * 1000L) / steps
            for (i in 1..steps) {
                if (activePlayer !== inP) break
                val frac = i.toFloat() / steps.toFloat()
                val g = effectiveGain()
                runCatching { outP.setVolume((1f - frac) * g, (1f - frac) * g) }
                runCatching { inP.setVolume(frac * g, frac * g) }
                delay(delayMs)
            }
            releasePlayerQuietly(outP)
            if (fadingOutPlayer === outP) fadingOutPlayer = null
        }
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else resume()
    }

    fun resume() {
        val mp = activePlayer
        val track = _state.value.currentTrack
        if (mp != null && track != null) {
            requestAudioFocus()
            pausedByAudioFocus = false
            duckGain = 1.0f
            runCatching {
                val g = effectiveGain()
                mp.setVolume(g, g)
                mp.start()
                applySpeedToPlayer(mp, playbackSpeed)
                _state.value = _state.value.copy(isPlaying = true, errorMessage = null)
                updateMediaSession(track, _state.value.durationMs, _state.value.positionMs, true)
                startProgressLoop()
            }.onFailure {
                playTrack(track, _state.value.positionMs, autoStart = true)
            }
        }
    }

    fun stopAndClear() {
        flushListeningSeconds()
        progressJob?.cancel()
        crossfadeJob?.cancel()
        releaseEffects()
        activePlayer?.let { releasePlayerQuietly(it) }
        fadingOutPlayer?.let { releasePlayerQuietly(it) }
        activePlayer = null
        fadingOutPlayer = null
        _state.value = PlayerRuntimeState(ambience = _state.value.ambience)
    }

    fun pause() {
        val mp = activePlayer ?: return
        runCatching { if (mp.isPlaying) mp.pause() }
        val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(_state.value.positionMs)
        _state.value = _state.value.copy(isPlaying = false, positionMs = pos)
        _state.value.currentTrack?.let {
            updateMediaSession(it, _state.value.durationMs, pos, false)
            onSaveResume(it.id, pos)
        }
        flushListeningSeconds()
        progressJob?.cancel()
    }

    fun seekTo(positionMs: Long) {
        val dur = _state.value.durationMs
        val clamped = positionMs.coerceIn(0L, if (dur > 0L) dur else positionMs)
        activePlayer?.let { runCatching { it.seekTo(clamped.toInt()) } }
        _state.value = _state.value.copy(positionMs = clamped)
        _state.value.currentTrack?.let {
            updateMediaSession(it, dur, clamped, _state.value.isPlaying)
            onSaveResume(it.id, clamped)
        }
    }

    fun toggleAbLoopPoint() {
        val st = _state.value
        val dur = st.durationMs
        val now = if (dur > 0L) st.positionMs.coerceIn(0L, dur) else st.positionMs.coerceAtLeast(0L)
        val updated = when {
            st.loopAMs == null -> {
                if (dur > 0L && now >= dur - 500L) st.copy(loopAMs = 0L, loopBMs = null)
                else st.copy(loopAMs = now, loopBMs = null)
            }
            st.loopBMs == null && now > st.loopAMs + 500L -> {
                val clampedB = if (dur > 0L) now.coerceAtMost(dur) else now
                if (clampedB > st.loopAMs) st.copy(loopBMs = clampedB) else st.copy(loopAMs = null, loopBMs = null)
            }
            else -> st.copy(loopAMs = null, loopBMs = null)
        }
        _state.value = updated
    }

    fun clearAbLoop() {
        _state.value = _state.value.copy(loopAMs = null, loopBMs = null)
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepJob?.cancel()
        masterFadeGain = 1.0f
        activePlayer?.let { runCatching { val g = effectiveGain(); it.setVolume(g, g) } }

        val mins = option.minutes
        if (option == SleepTimerOption.OFF || mins == null) {
            _state.value = _state.value.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSec = null)
            return
        }
        if (option == SleepTimerOption.END_OF_TRACK) {
            _state.value = _state.value.copy(sleepTimerOption = option, sleepRemainingSec = null)
            return
        }

        // Drift-safe absolute monotonic target timestamp (immune to Doze/background throttling)
        val targetElapsedMs = SystemClock.elapsedRealtime() + (mins * 60_000L)
        _state.value = _state.value.copy(sleepTimerOption = option, sleepRemainingSec = mins * 60)
        sleepJob = scope.launch(Dispatchers.Main) {
            while (true) {
                val remainingMs = targetElapsedMs - SystemClock.elapsedRealtime()
                if (remainingMs <= 0L) break
                val remainingSec = ((remainingMs + 999L) / 1000L).toInt()
                _state.value = _state.value.copy(sleepRemainingSec = remainingSec)
                // Gentle 15-second fade-out before pausing
                if (remainingMs in 1L..15_000L) {
                    masterFadeGain = (remainingMs.toFloat() / 15_000f).coerceIn(0f, 1f)
                    activePlayer?.let { runCatching { val g = effectiveGain(); it.setVolume(g, g) } }
                }
                delay(minOf(500L, remainingMs))
            }
            pause()
            masterFadeGain = 1.0f
            activePlayer?.let { runCatching { val g = effectiveGain(); it.setVolume(g, g) } }
            _state.value = _state.value.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSec = null)
        }
    }

    fun cancelSleepTimer() = setSleepTimer(SleepTimerOption.OFF)

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            var tick = 0
            while (true) {
                val mp = activePlayer ?: break
                val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                if (!playing) break
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(_state.value.positionMs)
                val dur = runCatching { mp.duration.toLong() }.getOrDefault(_state.value.durationMs)
                _state.value = _state.value.copy(positionMs = pos, durationMs = dur.coerceAtLeast(_state.value.durationMs))

                // Enforce A-B Loop
                val a = _state.value.loopAMs
                val b = _state.value.loopBMs
                if (a != null && b != null && pos >= b) {
                    runCatching { mp.seekTo(a.toInt()) }
                    _state.value = _state.value.copy(positionMs = a)
                }

                tick++
                if (tick % 5 == 0) {
                    accumulatedListenSec += 2
                    val now = System.currentTimeMillis()
                    if (now - lastSaveAtMs > 5000L) {
                        _state.value.currentTrack?.let { onSaveResume(it.id, pos) }
                        lastSaveAtMs = now
                    }
                    if (accumulatedListenSec >= 15) {
                        flushListeningSeconds()
                    }
                }
                delay(400L)
            }
        }
    }

    private fun flushListeningSeconds() {
        val sec = accumulatedListenSec
        accumulatedListenSec = 0
        val track = _state.value.currentTrack
        if (sec > 0 && track != null) {
            onLogListening(track, sec)
        }
    }

    private fun applySpeedToPlayer(mp: MediaPlayer, speed: Float) {
        runCatching {
            val params = mp.playbackParams
            params.speed = speed.coerceIn(0.5f, 2.0f)
            // Tie pitch gently for authentic vinyl/cassette feel
            params.pitch = (0.75f + speed * 0.25f).coerceIn(0.65f, 1.5f)
            if (mp.isPlaying) {
                mp.playbackParams = params
            }
        }
    }

    private fun attachEffects(sessionId: Int) {
        if (sessionId <= 0) {
            _state.value = _state.value.copy(eqBypassed = true)
            return
        }
        val eqResult = runCatching {
            equalizer = Equalizer(0, sessionId).apply { enabled = true }
        }
        val bbResult = runCatching {
            bassBoost = BassBoost(0, sessionId).apply { enabled = true }
        }
        val bypassed = eqResult.isFailure && bbResult.isFailure
        _state.value = _state.value.copy(eqBypassed = bypassed)
        if (!bypassed) {
            applyEqToSession()
        }
    }

    private fun applyEqToSession() {
        runCatching {
            equalizer?.let { eq ->
                val bandCount = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minLevel = range[0].toFloat()
                val maxLevel = range[1].toFloat()
                for (i in 0 until bandCount) {
                    val db = eqBandsDb.getOrElse(i) { eqBandsDb.lastOrNull() ?: 0f }
                    val millibels = (db * 100f).coerceIn(minLevel, maxLevel).toInt().toShort()
                    eq.setBandLevel(i.toShort(), millibels)
                }
            }
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.setStrength(bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
    }

    private fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
    }

    private fun releasePlayerQuietly(mp: MediaPlayer) {
        runCatching {
            if (mp.isPlaying) mp.stop()
            mp.reset()
            mp.release()
        }
    }

    private fun requestAudioFocus() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener { change ->
                    when (change) {
                        AudioManager.AUDIOFOCUS_LOSS -> {
                            pausedByAudioFocus = false
                            if (_state.value.isPlaying) pause()
                        }
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                            if (_state.value.isPlaying) {
                                pausedByAudioFocus = true
                                pause()
                            }
                        }
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                            duckGain = 0.25f
                            activePlayer?.let { runCatching { val g = effectiveGain(); it.setVolume(g, g) } }
                        }
                        AudioManager.AUDIOFOCUS_GAIN -> {
                            duckGain = 1.0f
                            activePlayer?.let { runCatching { val g = effectiveGain(); it.setVolume(g, g) } }
                            if (pausedByAudioFocus && !_state.value.isPlaying) {
                                pausedByAudioFocus = false
                                resume()
                            }
                        }
                    }
                }
                .build()
            audioFocusRequest = req
            audioManager.requestAudioFocus(req)
        }
    }

    private fun updateMediaSession(track: Track, durationMs: Long, positionMs: Long, playing: Boolean) {
        val session = mediaSession ?: return
        runCatching {
            session.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, track.album)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
                    .build()
            )
            val actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or
                PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                PlaybackState.ACTION_SEEK_TO
            val stateCode = if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            session.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(actions)
                    .setState(stateCode, positionMs, if (playing) playbackSpeed else 0f)
                    .build()
            )
        }
    }

    fun release() {
        flushListeningSeconds()
        progressJob?.cancel()
        sleepJob?.cancel()
        crossfadeJob?.cancel()
        ambienceEngine.release()
        releaseEffects()
        activePlayer?.let { releasePlayerQuietly(it) }
        fadingOutPlayer?.let { releasePlayerQuietly(it) }
        activePlayer = null
        fadingOutPlayer = null
        runCatching { context.unregisterReceiver(noisyReceiver) }
        runCatching { mediaSession?.release() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        }
    }
}
