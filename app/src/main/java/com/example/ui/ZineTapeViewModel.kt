package com.example.ui

import android.app.Application
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioPlayerEngine
import com.example.audio.PlayerRuntimeState
import com.example.data.AmbienceState
import com.example.data.AppDatabase
import com.example.data.AppSettings
import com.example.data.AudioSourceType
import com.example.data.DEFAULT_QUEUE_NAMES
import com.example.data.DownloadStatus
import com.example.data.EqPreset
import com.example.data.LibraryFilter
import com.example.data.ListeningStats
import com.example.data.LyricLine
import com.example.data.MoodTag
import com.example.data.MusicRepository
import com.example.data.PlayerVisualMode
import com.example.data.Playlist
import com.example.data.QueueDeck
import com.example.data.SettingsStore
import com.example.data.SleepTimerOption
import com.example.data.Track
import com.example.data.defaultPastelHex
import com.example.network.AiBuddyService
import com.example.network.DriveAuthExpiredException
import com.example.network.GoogleDriveService
import com.example.network.OnlineBridgeService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class ZineTapeViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val settingsStore = SettingsStore(application)
    val repository = MusicRepository(application, db, settingsStore)

    private val _selectedMood = MutableStateFlow<MoodTag?>(null)
    val selectedMood: StateFlow<MoodTag?> = _selectedMood.asStateFlow()

    private val _libraryFilter = MutableStateFlow(LibraryFilter.ALL)
    val libraryFilter: StateFlow<LibraryFilter> = _libraryFilter.asStateFlow()

    private val _onlineResults = MutableStateFlow<List<Track>>(emptyList())
    val onlineResults: StateFlow<List<Track>> = _onlineResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Map<String, DownloadStatus>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, DownloadStatus>> = _downloadProgress.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _lyrics = MutableStateFlow<List<LyricLine>>(emptyList())
    val lyrics: StateFlow<List<LyricLine>> = _lyrics.asStateFlow()

    private val _isLoadingLyrics = MutableStateFlow(false)
    val isLoadingLyrics: StateFlow<Boolean> = _isLoadingLyrics.asStateFlow()

    private val _spotifyImportResults = MutableStateFlow<List<String>>(emptyList())
    val spotifyImportResults: StateFlow<List<String>> = _spotifyImportResults.asStateFlow()

    private val _isFullPlayerOpen = MutableStateFlow(false)
    val isFullPlayerOpen: StateFlow<Boolean> = _isFullPlayerOpen.asStateFlow()

    private val _activePlaylistFilterId = MutableStateFlow<String?>(null)
    val activePlaylistFilterId: StateFlow<String?> = _activePlaylistFilterId.asStateFlow()

    // Short-lived Google Drive OAuth access token kept strictly in memory (never written to backups/logs)
    private val _driveAccessToken = MutableStateFlow("")
    private val _driveConnected = MutableStateFlow(false)
    val driveConnected: StateFlow<Boolean> = _driveConnected.asStateFlow()

    private val _driveAuthExpired = MutableStateFlow(false)
    val driveAuthExpired: StateFlow<Boolean> = _driveAuthExpired.asStateFlow()

    private val _isSyncingDrive = MutableStateFlow(false)
    val isSyncingDrive: StateFlow<Boolean> = _isSyncingDrive.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _aiDiaryReflection = MutableStateFlow<String?>(null)
    val aiDiaryReflection: StateFlow<String?> = _aiDiaryReflection.asStateFlow()

    private val _aiLyricsNote = MutableStateFlow<String?>(null)
    val aiLyricsNote: StateFlow<String?> = _aiLyricsNote.asStateFlow()

    @Volatile
    private var playbackRequestSeq = 0

    @Volatile
    private var lyricsRequestSeq = 0

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val tracks: StateFlow<List<Track>> = combine(repository.tracksFlow, _downloadProgress) { list, dlMap ->
        list.map { track ->
            val st = dlMap[track.id]
            if (st != null && st.progress < 1f && !st.isError) {
                track.copy(downloadProgress = st.progress)
            } else {
                track
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val playlists: StateFlow<List<Playlist>> = repository.playlistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stats: StateFlow<ListeningStats> = repository.statsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStats())

    val queues: StateFlow<List<QueueDeck>> = combine(repository.queuesFlow, tracks) { qItems, allTracks ->
        val byId = allTracks.associateBy { it.id }
        (0..2).map { qIdx ->
            val qTracks = qItems.filter { it.queueIndex == qIdx }
                .sortedBy { it.positionOrder }
                .mapNotNull { byId[it.trackId] }
            QueueDeck(index = qIdx, name = DEFAULT_QUEUE_NAMES[qIdx], tracks = qTracks)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DEFAULT_QUEUE_NAMES.mapIndexed { i, n -> QueueDeck(i, n) })

    private val playerEngine = AudioPlayerEngine(
        context = application,
        scope = viewModelScope,
        onTrackCompleted = { playNext() },
        onRequestNext = { playNext() },
        onRequestPrev = { playPrevious() },
        onSaveResume = { id, pos ->
            viewModelScope.launch { settingsStore.savePlaybackResume(id, pos) }
        },
        onLogListening = { track, sec ->
            viewModelScope.launch { repository.logListeningSeconds(track, sec) }
        }
    )

    val playerState: StateFlow<PlayerRuntimeState> = playerEngine.state

    init {
        // Render the UI shell immediately first; defer demo file hydration & resume off initial frame
        viewModelScope.launch {
            delay(180L)
            repository.ensureSeeded()
            val curSettings = repository.settingsFlow.first()
            playerEngine.applySettings(
                crossfadeSeconds = curSettings.crossfadeSeconds,
                speed = curSettings.playbackSpeed,
                bandsDb = curSettings.eqBandsDb,
                bassBoostLevel = curSettings.bassBoost
            )
            // Restore last played track & timestamp without firing network requests on startup
            val all = repository.tracksFlow.first()
            val resumeTrack = curSettings.lastTrackId?.let { id -> all.firstOrNull { it.id == id } }
                ?: all.firstOrNull { it.id == "demo_midnight_tea" }
                ?: all.firstOrNull()
            if (resumeTrack != null) {
                loadLyricsFor(resumeTrack, allowOnlineFetch = false)
                playerEngine.playTrack(
                    track = resumeTrack,
                    startPositionMs = curSettings.lastPositionMs,
                    autoStart = false
                )
            }
        }

        // Keep engine tuned whenever settings change
        viewModelScope.launch {
            settings.collect { s ->
                playerEngine.applySettings(
                    crossfadeSeconds = s.crossfadeSeconds,
                    speed = s.playbackSpeed,
                    bandsDb = s.eqBandsDb,
                    bassBoostLevel = s.bassBoost
                )
            }
        }
    }

    fun triggerHaptic() {
        runCatching {
            val ctx = getApplication<Application>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = ctx.getSystemService(VibratorManager::class.java)
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = ctx.getSystemService(Vibrator::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(12)
                }
            }
        }
    }

    fun showMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun clearMessage() {
        _toastMessage.value = null
    }

    fun setFullPlayerOpen(open: Boolean) {
        _isFullPlayerOpen.value = open
    }

    fun selectMood(mood: MoodTag?) {
        triggerHaptic()
        _selectedMood.value = if (_selectedMood.value == mood) null else mood
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        triggerHaptic()
        _libraryFilter.value = filter
        _activePlaylistFilterId.value = null
    }

    fun openPlaylistFilter(playlistId: String?) {
        _activePlaylistFilterId.value = playlistId
    }

    // --- Playback Actions ---

    fun playTrack(track: Track, startMs: Long = 0L) {
        triggerHaptic()
        val reqId = ++playbackRequestSeq
        loadLyricsFor(track)
        viewModelScope.launch {
            repository.recordPlay(track)
            when {
                track.isOfflineAvailable -> {
                    if (reqId != playbackRequestSeq) return@launch
                    playerEngine.playTrack(track, startMs, autoStart = true)
                }
                track.sourceType == AudioSourceType.ONLINE && OnlineBridgeService.isDirectAudioStreamUrl(track.sourceUri) -> {
                    if (reqId != playbackRequestSeq) return@launch
                    playerEngine.playTrack(track, startMs, autoStart = true, resolvedStreamUrl = track.sourceUri)
                }
                track.sourceType == AudioSourceType.ONLINE && !track.youtubeVideoId.isNullOrBlank() -> {
                    showMessage("Loading stream…")
                    val resolved = OnlineBridgeService.resolvePipedAudioStream(track.youtubeVideoId, settings.value.pipedInstances)
                    if (reqId != playbackRequestSeq) return@launch
                    resolved.onSuccess { url ->
                        playerEngine.playTrack(track, startMs, autoStart = true, resolvedStreamUrl = url)
                    }.onFailure { err ->
                        showMessage("Stream unavailable: ${err.message}")
                    }
                }
                track.sourceType == AudioSourceType.SPOTIFY_REF -> {
                    showMessage("Finding \"${track.title}\"…")
                    val res = OnlineBridgeService.searchOnlineMusic("${track.title} ${track.artist}", settings.value.pipedInstances)
                    if (reqId != playbackRequestSeq) return@launch
                    val match = res.getOrNull()?.firstOrNull()
                    if (match != null) {
                        val directUrl = if (OnlineBridgeService.isDirectAudioStreamUrl(match.sourceUri)) {
                            match.sourceUri
                        } else if (!match.youtubeVideoId.isNullOrBlank()) {
                            OnlineBridgeService.resolvePipedAudioStream(match.youtubeVideoId, settings.value.pipedInstances).getOrNull()
                        } else null
                        if (directUrl != null && reqId == playbackRequestSeq) {
                            val updated = track.copy(
                                sourceUri = match.sourceUri,
                                durationMs = if (track.durationMs > 0L) track.durationMs else match.durationMs,
                                artworkUri = track.artworkUri ?: match.artworkUri,
                                youtubeVideoId = match.youtubeVideoId ?: track.youtubeVideoId
                            )
                            repository.upsertTrack(updated)
                            playerEngine.playTrack(updated, 0L, autoStart = true, resolvedStreamUrl = directUrl)
                        } else {
                            showMessage("Couldn't stream track — use Open in Spotify / Metrolist.")
                        }
                    } else {
                        showMessage("No online match found — use Open in Spotify / Metrolist.")
                    }
                }
                track.sourceType == AudioSourceType.DRIVE -> {
                    val token = _driveAccessToken.value
                    if (token.isBlank()) {
                        _driveAuthExpired.value = true
                        showMessage("Drive token expired — tap Reconnect Drive in Library or Profile.")
                        return@launch
                    }
                    if (reqId != playbackRequestSeq) return@launch
                    playerEngine.playTrack(
                        track = track,
                        startPositionMs = startMs,
                        autoStart = true,
                        resolvedStreamUrl = track.sourceUri,
                        authBearerToken = token
                    )
                }
                else -> {
                    if (reqId != playbackRequestSeq) return@launch
                    playerEngine.playTrack(track, startMs, autoStart = true)
                }
            }
        }
    }

    fun togglePlayPause() {
        triggerHaptic()
        val cur = playerState.value.currentTrack
        if (cur == null) {
            tracks.value.firstOrNull()?.let { playTrack(it) }
        } else {
            playerEngine.togglePlayPause()
        }
    }

    fun seekTo(ms: Long) = playerEngine.seekTo(ms)

    fun playNext() {
        triggerHaptic()
        val pool = activePlaybackPool()
        if (pool.isEmpty()) return
        val curId = playerState.value.currentTrack?.id
        val idx = pool.indexOfFirst { it.id == curId }
        val next = pool[(idx + 1).mod(pool.size)]
        playTrack(next)
    }

    fun playPrevious() {
        triggerHaptic()
        if (playerState.value.positionMs > 4000L) {
            playerEngine.seekTo(0L)
            return
        }
        val pool = activePlaybackPool()
        if (pool.isEmpty()) return
        val curId = playerState.value.currentTrack?.id
        val idx = pool.indexOfFirst { it.id == curId }
        val prev = pool[(idx - 1).mod(pool.size)]
        playTrack(prev)
    }

    private fun activePlaybackPool(): List<Track> {
        val activeQ = queues.value.getOrNull(settings.value.activeQueueIndex)?.tracks.orEmpty()
        val rawPool = if (activeQ.isNotEmpty()) activeQ else tracks.value
        return if (settings.value.offlineOnly) rawPool.filter { it.isOfflineAvailable } else rawPool
    }

    fun toggleAbLoop() {
        triggerHaptic()
        playerEngine.toggleAbLoopPoint()
        val st = playerState.value
        val msg = when {
            st.loopAMs != null && st.loopBMs == null -> "A marker set! Tap again for B."
            st.loopAMs != null && st.loopBMs != null -> "A-B Loop active!"
            else -> "A-B Loop cleared."
        }
        showMessage(msg)
    }

    fun clearAbLoop() = playerEngine.clearAbLoop()

    fun setSleepTimer(option: SleepTimerOption) {
        triggerHaptic()
        playerEngine.setSleepTimer(option)
        showMessage(if (option == SleepTimerOption.OFF) "Sleep timer off" else "Sleep timer: ${option.label}")
    }

    fun updateAmbience(ambience: AmbienceState) = playerEngine.updateAmbience(ambience)

    // --- Theme & Audio Settings ---

    fun toggleDarkMode() {
        triggerHaptic()
        viewModelScope.launch { settingsStore.setDarkMode(!settings.value.darkMode) }
    }

    fun toggleOfflineOnly() {
        triggerHaptic()
        viewModelScope.launch {
            val next = !settings.value.offlineOnly
            settingsStore.setOfflineOnly(next)
            showMessage(if (next) "Offline-Only Mode ON" else "Showing all hybrid sources")
        }
    }

    fun setCrossfade(seconds: Int) = viewModelScope.launch { settingsStore.setCrossfade(seconds) }
    fun setPlaybackSpeed(speed: Float) = viewModelScope.launch { settingsStore.setPlaybackSpeed(speed) }
    fun setVisualMode(mode: PlayerVisualMode) {
        triggerHaptic()
        viewModelScope.launch { settingsStore.setVisualMode(mode) }
    }

    fun applyEqPreset(preset: EqPreset) {
        triggerHaptic()
        viewModelScope.launch { settingsStore.setEq(preset, preset.bandsDb, preset.bassBoost) }
    }

    fun setEqBand(index: Int, db: Float) {
        val updated = settings.value.eqBandsDb.toMutableList()
        if (index in updated.indices) {
            updated[index] = db.coerceIn(-12f, 12f)
            viewModelScope.launch { settingsStore.setEq(settings.value.eqPreset, updated, settings.value.bassBoost) }
        }
    }

    fun setBassBoost(strength: Int) {
        viewModelScope.launch { settingsStore.setEq(settings.value.eqPreset, settings.value.eqBandsDb, strength) }
    }

    fun setActiveQueue(index: Int) {
        triggerHaptic()
        viewModelScope.launch { settingsStore.setActiveQueue(index) }
    }

    fun addTrackToQueue(track: Track, queueIndex: Int = settings.value.activeQueueIndex, playNext: Boolean = false) {
        triggerHaptic()
        viewModelScope.launch {
            repository.upsertTrack(track)
            repository.addToQueue(queueIndex, track.id, playNext, playerState.value.currentTrack?.id)
            showMessage(if (playNext) "Playing next in ${DEFAULT_QUEUE_NAMES[queueIndex]}" else "Added to ${DEFAULT_QUEUE_NAMES[queueIndex]}")
        }
    }

    fun removeTrackFromQueue(queueIndex: Int, trackId: String) {
        viewModelScope.launch { repository.removeFromQueue(queueIndex, trackId) }
    }

    // --- Library & Downloads ---

    fun importLocalAudio(uri: Uri) {
        viewModelScope.launch {
            repository.importLocalAudio(uri).onSuccess { track ->
                showMessage("Imported \"${track.title}\" to offline shelf")
            }.onFailure { err ->
                showMessage("Import failed: ${err.message}")
            }
        }
    }

    fun addDirectAudioUrl(url: String, title: String, artist: String) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http")) {
            showMessage("Enter a valid http(s) audio URL")
            return
        }
        viewModelScope.launch {
            val track = Track(
                id = "url_${UUID.randomUUID().toString().take(8)}",
                title = title.trim().ifBlank { cleanUrl.substringAfterLast("/").substringBefore("?").ifBlank { "Web Stream" } },
                artist = artist.trim().ifBlank { "Direct Stream" },
                album = "Web Tape",
                sourceType = AudioSourceType.DIRECT_URL,
                sourceUri = cleanUrl,
                artworkResKey = "golden_meadow",
                accentColorHex = defaultPastelHex((System.currentTimeMillis() % 5).toInt()),
                stickerBadge = "NEW"
            )
            repository.upsertTrack(track)
            showMessage("Added \"${track.title}\"")
        }
    }

    fun searchOnline(query: String) {
        val q = query.trim()
        if (q.isBlank()) return
        _isSearching.value = true
        viewModelScope.launch {
            OnlineBridgeService.searchOnlineMusic(q, settings.value.pipedInstances)
                .onSuccess { results ->
                    _onlineResults.value = results
                    if (results.isEmpty()) showMessage("No matches found.")
                }
                .onFailure { err ->
                    _onlineResults.value = emptyList()
                    showMessage("Online search unavailable: ${err.message}")
                }
            _isSearching.value = false
        }
    }

    fun clearOnlineResults() {
        _onlineResults.value = emptyList()
    }

    fun saveOnlineTrackToLibrary(track: Track) {
        viewModelScope.launch {
            repository.upsertTrack(track)
            showMessage("Saved \"${track.title}\" to Library")
        }
    }

    fun downloadTrack(track: Track) {
        triggerHaptic()
        viewModelScope.launch {
            repository.upsertTrack(track)
            _downloadProgress.value = _downloadProgress.value + (track.id to DownloadStatus(0.05f))
            showMessage("Downloading \"${track.title}\"…")
            val result = if (track.sourceType == AudioSourceType.DRIVE) {
                GoogleDriveService.downloadDriveTrackToInternal(
                    context = getApplication(),
                    track = track,
                    accessToken = _driveAccessToken.value,
                    onProgress = { pct ->
                        _downloadProgress.value = _downloadProgress.value + (track.id to DownloadStatus(pct))
                    }
                )
            } else {
                OnlineBridgeService.downloadTrackToInternal(
                    context = getApplication(),
                    track = track,
                    instances = settings.value.pipedInstances,
                    onProgress = { pct ->
                        _downloadProgress.value = _downloadProgress.value + (track.id to DownloadStatus(pct))
                    }
                )
            }
            result.onSuccess { file ->
                repository.saveDownloadRecord(track.id, file)
                _downloadProgress.value = _downloadProgress.value - track.id
                showMessage("Downloaded \"${track.title}\" for offline play!")
            }.onFailure { err ->
                _downloadProgress.value = _downloadProgress.value - track.id
                if (err is DriveAuthExpiredException) {
                    _driveAuthExpired.value = true
                    _driveConnected.value = false
                }
                showMessage("Download failed: ${err.message}")
            }
        }
    }

    fun deleteDownload(track: Track) {
        triggerHaptic()
        viewModelScope.launch {
            repository.removeDownloadedCopy(track)
            showMessage("Removed offline copy of \"${track.title}\"")
        }
    }

    fun deleteTrack(track: Track) {
        viewModelScope.launch {
            if (playerState.value.currentTrack?.id == track.id) {
                playerEngine.stopAndClear()
            }
            repository.deleteTrack(track)
            showMessage("Deleted \"${track.title}\"")
        }
    }

    fun exportTrackToDevice(track: Track, targetUri: Uri) {
        val path = track.localFilePath ?: return showMessage("Download track first to save it to device.")
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val src = File(path)
                getApplication<Application>().contentResolver.openOutputStream(targetUri)?.use { out ->
                    src.inputStream().use { it.copyTo(out) }
                }
                showMessage("Saved \"${track.title}\" to device!")
            }.onFailure {
                showMessage("Could not save file: ${it.message}")
            }
        }
    }

    fun toggleMoodTagOnTrack(track: Track, tag: MoodTag) {
        triggerHaptic()
        val updated = track.moodTags.toMutableList()
        if (updated.contains(tag)) updated.remove(tag) else updated.add(tag)
        viewModelScope.launch { repository.updateMoodTags(track.id, updated) }
    }

    fun updateTrackMetadata(track: Track, title: String, artist: String, album: String, artworkUri: Uri?) {
        viewModelScope.launch {
            val savedArt = if (artworkUri != null) {
                repository.copyArtworkToInternal(artworkUri) ?: run {
                    showMessage("Couldn't save cover image (check free storage).")
                    track.artworkUri
                }
            } else {
                track.artworkUri
            }
            repository.updateTrackMetadata(track.id, title, artist, album, savedArt)
            showMessage("Updated tag & cover art!")
        }
    }

    fun createPlaylist(name: String, description: String, badge: String, moods: List<MoodTag>) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.upsertPlaylist(
                Playlist(
                    id = "pl_${UUID.randomUUID().toString().take(8)}",
                    name = name.trim(),
                    description = description.trim(),
                    stickerBadge = badge.trim().uppercase(),
                    moodTags = moods
                )
            )
            showMessage("Created playlist \"$name\"")
        }
    }

    fun addTrackToPlaylist(playlist: Playlist, trackId: String) {
        if (playlist.trackIds.contains(trackId)) {
            showMessage("Already in \"${playlist.name}\"")
            return
        }
        viewModelScope.launch {
            repository.upsertPlaylist(playlist.copy(trackIds = playlist.trackIds + trackId))
            showMessage("Added to \"${playlist.name}\"")
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            showMessage("Playlist deleted")
        }
    }

    // --- Lyrics ---

    fun loadLyricsFor(track: Track, allowOnlineFetch: Boolean = true) {
        lyricsRequestSeq++
        _aiLyricsNote.value = null
        val local = OnlineBridgeService.parseLrc(track.lrcContent)
        _lyrics.value = local
        _isLoadingLyrics.value = false
        if (allowOnlineFetch && local.isEmpty() && track.title.isNotBlank()) {
            fetchOnlineLyrics(track, silent = true)
        }
    }

    fun fetchOnlineLyrics(track: Track, silent: Boolean = false) {
        val reqId = ++lyricsRequestSeq
        _isLoadingLyrics.value = true
        viewModelScope.launch {
            OnlineBridgeService.fetchSyncedLyrics(track.title, track.artist)
                .onSuccess { lrcText ->
                    repository.updateTrackLyrics(track.id, lrcText)
                    if (reqId == lyricsRequestSeq) {
                        _lyrics.value = OnlineBridgeService.parseLrc(lrcText)
                    }
                    if (!silent) showMessage("Synced lyrics loaded from LRCLIB!")
                }
                .onFailure {
                    if (!silent) showMessage("No synced lyrics found on LRCLIB.")
                }
            if (reqId == lyricsRequestSeq) {
                _isLoadingLyrics.value = false
            }
        }
    }

    fun importLocalLrc(track: Track, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                if (text.isNotBlank()) {
                    repository.updateTrackLyrics(track.id, text)
                    _lyrics.value = OnlineBridgeService.parseLrc(text)
                    showMessage("Loaded local .lrc lyrics!")
                }
            }.onFailure {
                showMessage("Failed to read .lrc file")
            }
        }
    }

    // --- External Bridges, Importers & Backup ---

    fun savePipedInstances(rawLines: String) {
        val list = rawLines.lines().map { it.trim() }.filter { it.startsWith("http") }
        if (list.isEmpty()) {
            showMessage("Include at least one valid https:// instance URL")
            return
        }
        viewModelScope.launch {
            settingsStore.setPipedInstances(list)
            showMessage("Saved ${list.size} Piped instances")
        }
    }

    fun saveSpotifySettings(clientId: String, accessToken: String) {
        viewModelScope.launch {
            settingsStore.setSpotifyClientId(clientId)
            settingsStore.setSpotifyAccessToken(accessToken)
            showMessage("Saved Spotify bridge settings")
        }
    }

    fun importSpotifyPlaylistUrl(url: String) {
        val trimmed = url.trim()
        val id = Regex("""playlist/([A-Za-z0-9]+)""").find(trimmed)?.groupValues?.get(1)
        if (id == null) {
            showMessage("Paste a valid Spotify playlist link (open.spotify.com/playlist/...)")
            return
        }
        val token = settings.value.spotifyAccessToken
        if (token.isNotBlank()) {
            syncSpotifyUserPlaylists()
        } else {
            showMessage("Playlist ID $id noted! Add your Spotify OAuth token or import an Exportify CSV to pull all tracks.")
        }
    }

    fun syncSpotifyUserPlaylists() {
        val token = settings.value.spotifyAccessToken
        if (token.isBlank()) {
            showMessage("Add a Spotify OAuth Access Token in the Bridge panel first.")
            return
        }
        viewModelScope.launch {
            OnlineBridgeService.fetchSpotifyUserPlaylists(token)
                .onSuccess { pls ->
                    var count = 0
                    for ((name, tList) in pls) {
                        if (tList.isNotEmpty()) {
                            repository.upsertTracks(tList)
                            repository.upsertPlaylist(
                                Playlist(
                                    id = "sp_pl_${UUID.randomUUID().toString().take(8)}",
                                    name = name,
                                    description = "Imported via Spotify 2026 /me/playlists & /items API",
                                    stickerBadge = "NEW",
                                    trackIds = tList.map { it.id }
                                )
                            )
                            count += tList.size
                        }
                    }
                    showMessage("Imported ${pls.size} Spotify playlists ($count tracks)!")
                }
                .onFailure { err ->
                    showMessage("Spotify sync failed: ${err.message}")
                }
        }
    }

    fun importSpotifyCsv(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                val parsed = OnlineBridgeService.parseSpotifyCsv(text)
                if (parsed.isEmpty()) {
                    showMessage("No tracks found in CSV.")
                } else {
                    repository.upsertTracks(parsed)
                    repository.upsertPlaylist(
                        Playlist(
                            id = "sp_csv_${UUID.randomUUID().toString().take(8)}",
                            name = "Spotify CSV Mix",
                            description = "${parsed.size} tracks imported from Exportify CSV",
                            stickerBadge = "NEW",
                            trackIds = parsed.map { it.id }
                        )
                    )
                    showMessage("Imported ${parsed.size} tracks from Spotify CSV!")
                }
            }.onFailure {
                showMessage("Could not parse CSV: ${it.message}")
            }
        }
    }

    fun importPlaylistFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                if (text.trimStart().startsWith("{")) {
                    val (tList, pList, instances) = OnlineBridgeService.parseBackupJson(text)
                    if (tList.isNotEmpty()) repository.upsertTracks(tList)
                    pList.forEach { repository.upsertPlaylist(it) }
                    if (!instances.isNullOrEmpty()) settingsStore.setPipedInstances(instances)
                    showMessage("Restored ${tList.size} tracks & ${pList.size} playlists from JSON!")
                } else {
                    val (plName, tList) = OnlineBridgeService.parseM3u8(text)
                    if (tList.isNotEmpty()) {
                        repository.upsertTracks(tList)
                        repository.upsertPlaylist(
                            Playlist(
                                id = "m3u_${UUID.randomUUID().toString().take(8)}",
                                name = plName,
                                description = "Metrolist / M3U8 import",
                                stickerBadge = "NEW",
                                trackIds = tList.map { it.id }
                            )
                        )
                        showMessage("Imported \"$plName\" (${tList.size} tracks)!")
                    } else {
                        showMessage("No tracks found in playlist file.")
                    }
                }
            }.onFailure {
                showMessage("Import failed: ${it.message}")
            }
        }
    }

    fun exportM3u8ToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val text = OnlineBridgeService.exportM3u8("Desktape Library", tracks.value)
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(text.toByteArray())
                }
                showMessage("Exported Metrolist-compatible M3U8!")
            }.onFailure {
                showMessage("Export failed: ${it.message}")
            }
        }
    }

    fun exportBackupJsonToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val json = OnlineBridgeService.exportFullBackupJson(tracks.value, playlists.value, settings.value)
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray())
                }
                showMessage("Full Desktape backup saved as JSON!")
            }.onFailure {
                showMessage("Backup failed: ${it.message}")
            }
        }
    }

    // --- Google Drive Cloud Music Library ---

    fun saveDriveConfig(clientId: String, folderName: String) {
        viewModelScope.launch {
            settingsStore.setDriveConfig(clientId, folderName)
            showMessage("Saved Google Drive settings")
        }
    }

    fun connectDriveWithToken(accessToken: String) {
        val clean = accessToken.trim()
        if (clean.isBlank()) {
            showMessage("Paste a Google Drive OAuth access token first.")
            return
        }
        _driveAccessToken.value = clean
        _driveConnected.value = true
        _driveAuthExpired.value = false
        syncGoogleDrive()
    }

    fun syncGoogleDrive() {
        val token = _driveAccessToken.value
        if (token.isBlank()) {
            _driveAuthExpired.value = true
            _driveConnected.value = false
            showMessage("Connect Google Drive to load your cloud tracks.")
            return
        }
        _isSyncingDrive.value = true
        viewModelScope.launch {
            GoogleDriveService.listAudioFilesInFolder(token, settings.value.driveFolderName)
                .onSuccess { cloudTracks ->
                    _driveConnected.value = true
                    _driveAuthExpired.value = false
                    if (cloudTracks.isNotEmpty()) {
                        // Preserve any existing offline download records for already-downloaded Drive files
                        val existingById = tracks.value.associateBy { it.id }
                        val merged = cloudTracks.map { ct ->
                            val prev = existingById[ct.id]
                            if (prev != null && prev.isDownloaded) {
                                ct.copy(
                                    localFilePath = prev.localFilePath,
                                    isDownloaded = true,
                                    moodTags = prev.moodTags,
                                    title = prev.title,
                                    artist = prev.artist,
                                    artworkUri = prev.artworkUri
                                )
                            } else ct
                        }
                        repository.upsertTracks(merged)
                    }
                    showMessage("Synced ${cloudTracks.size} tracks from Drive (${settings.value.driveFolderName})")
                }
                .onFailure { err ->
                    if (err is DriveAuthExpiredException) {
                        _driveAuthExpired.value = true
                        _driveConnected.value = false
                    }
                    showMessage(err.message ?: "Google Drive sync failed.")
                }
            _isSyncingDrive.value = false
        }
    }

    // --- Opt-In AI Music Buddy (BYO Gemini Key) ---

    fun saveGeminiApiKey(apiKey: String) {
        viewModelScope.launch {
            settingsStore.setGeminiApiKey(apiKey)
            showMessage(if (apiKey.isBlank()) "Cleared Gemini API key" else "Saved Gemini API key on this device")
        }
    }

    fun generateVibePlaylistWithAi(vibePrompt: String) {
        val key = settings.value.geminiApiKey
        if (key.isBlank()) {
            showMessage("Add your Gemini API Key in Profile → AI Music Buddy first.")
            return
        }
        _isAiBusy.value = true
        viewModelScope.launch {
            AiBuddyService.generateVibePlaylist(key, vibePrompt, tracks.value)
                .onSuccess { suggestion ->
                    repository.upsertPlaylist(
                        Playlist(
                            id = "ai_${UUID.randomUUID().toString().take(8)}",
                            name = suggestion.name,
                            description = suggestion.description,
                            stickerBadge = "VIBE",
                            moodTags = suggestion.moodTags,
                            trackIds = suggestion.trackIds
                        )
                    )
                    showMessage("Created \"${suggestion.name}\" (${suggestion.trackIds.size} tracks)!")
                }
                .onFailure { err -> showMessage(err.message ?: "Couldn't generate vibe mix.") }
            _isAiBusy.value = false
        }
    }

    fun cleanupAndTagTrackWithAi(track: Track) {
        val key = settings.value.geminiApiKey
        if (key.isBlank()) {
            showMessage("Add your Gemini API Key in Profile → AI Music Buddy first.")
            return
        }
        _isAiBusy.value = true
        viewModelScope.launch {
            AiBuddyService.cleanupTrackAndTag(key, track.title, track.artist)
                .onSuccess { clean ->
                    repository.updateTrackMetadata(track.id, clean.title, clean.artist, track.album, track.artworkUri)
                    if (clean.moodTags.isNotEmpty()) {
                        repository.updateMoodTags(track.id, (track.moodTags + clean.moodTags).distinct())
                    }
                    showMessage("Cleaned title & added sticker tags!")
                }
                .onFailure { err -> showMessage(err.message ?: "Couldn't clean track metadata.") }
            _isAiBusy.value = false
        }
    }

    fun analyzeLyricsWithAi(explainOnly: Boolean) {
        val key = settings.value.geminiApiKey
        if (key.isBlank()) {
            showMessage("Add your Gemini API Key in Profile → AI Music Buddy first.")
            return
        }
        val lines = _lyrics.value.map { it.text }
        if (lines.isEmpty()) {
            showMessage("Load lyrics first before translating or explaining.")
            return
        }
        _isAiBusy.value = true
        viewModelScope.launch {
            AiBuddyService.translateOrExplainLyrics(key, lines, explainOnly)
                .onSuccess { note -> _aiLyricsNote.value = note }
                .onFailure { err -> showMessage(err.message ?: "Couldn't analyze lyrics.") }
            _isAiBusy.value = false
        }
    }

    fun generateDiaryReflectionWithAi() {
        val key = settings.value.geminiApiKey
        if (key.isBlank()) {
            showMessage("Add your Gemini API Key in Profile → AI Music Buddy first.")
            return
        }
        _isAiBusy.value = true
        viewModelScope.launch {
            AiBuddyService.generateWeeklyReflection(key, stats.value)
                .onSuccess { text -> _aiDiaryReflection.value = text }
                .onFailure { err -> showMessage(err.message ?: "Couldn't write journal reflection.") }
            _isAiBusy.value = false
        }
    }

    fun generateCoverArtWithAi(track: Track) {
        val key = settings.value.geminiApiKey
        if (key.isBlank()) {
            showMessage("Add your Gemini API Key in Profile → AI Music Buddy first.")
            return
        }
        _isAiBusy.value = true
        viewModelScope.launch {
            AiBuddyService.generatePastelCoverArt(getApplication(), key, track.title, track.artist)
                .onSuccess { path ->
                    repository.updateTrackMetadata(track.id, track.title, track.artist, track.album, path)
                    showMessage("Generated new pastel cover art!")
                }
                .onFailure { err -> showMessage(err.message ?: "Couldn't generate cover art.") }
            _isAiBusy.value = false
        }
    }

    override fun onCleared() {
        playerEngine.release()
        super.onCleared()
    }
}
