package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppTab
import com.example.data.AudioSourceType
import com.example.data.LibraryFilter
import com.example.data.MoodTag
import com.example.data.Playlist
import com.example.data.Track
import com.example.network.GoogleDriveService
import com.example.network.OnlineBridgeService
import com.example.ui.components.FloatingFrostedBottomDock
import com.example.ui.components.ZineWashiDivider
import com.example.ui.components.paperTextureBackground
import com.example.ui.screens.FullPlayerSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.ZineTapeTheme
import com.example.ui.theme.ZineTheme

private val EXPLICIT_AUDIO_MIMES = arrayOf(
    "audio/mpeg",
    "audio/mp4",
    "audio/x-m4a",
    "audio/wav",
    "audio/x-wav",
    "audio/flac",
    "audio/ogg"
)

private val EXPLICIT_CSV_MIMES = arrayOf(
    "text/csv",
    "text/comma-separated-values",
    "application/csv",
    "text/plain"
)

private val EXPLICIT_PLAYLIST_MIMES = arrayOf(
    "application/json",
    "audio/x-mpegurl",
    "application/vnd.apple.mpegurl",
    "text/plain"
)

private val EXPLICIT_LRC_MIMES = arrayOf(
    "text/plain",
    "application/octet-stream"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZineTapeApp(vm: ZineTapeViewModel = viewModel()) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tracks by vm.tracks.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val queues by vm.queues.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val playerState by vm.playerState.collectAsStateWithLifecycle()
    val onlineResults by vm.onlineResults.collectAsStateWithLifecycle()
    val isSearching by vm.isSearching.collectAsStateWithLifecycle()
    val selectedMood by vm.selectedMood.collectAsStateWithLifecycle()
    val libraryFilter by vm.libraryFilter.collectAsStateWithLifecycle()
    val activePlaylistId by vm.activePlaylistFilterId.collectAsStateWithLifecycle()
    val isFullPlayerOpen by vm.isFullPlayerOpen.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val isLoadingLyrics by vm.isLoadingLyrics.collectAsStateWithLifecycle()
    val toastMessage by vm.toastMessage.collectAsStateWithLifecycle()
    val driveConnected by vm.driveConnected.collectAsStateWithLifecycle()
    val driveAuthExpired by vm.driveAuthExpired.collectAsStateWithLifecycle()
    val isSyncingDrive by vm.isSyncingDrive.collectAsStateWithLifecycle()
    val isAiBusy by vm.isAiBusy.collectAsStateWithLifecycle()
    val aiDiaryReflection by vm.aiDiaryReflection.collectAsStateWithLifecycle()
    val aiLyricsNote by vm.aiLyricsNote.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(AppTab.HOME) }
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var editingTrack by remember { mutableStateOf<Track?>(null) }
    var pendingSaveDeviceTrack by remember { mutableStateOf<Track?>(null) }
    var pendingLrcTrack by remember { mutableStateOf<Track?>(null) }
    var pickedArtworkUri by remember { mutableStateOf<Uri?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearMessage()
    }

    // Zero-permission SAF & Android Photo Picker launchers (Play Policy Compliant)
    val importAudioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importLocalAudio(it) }
    }
    val importLrcLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val t = pendingLrcTrack
        if (uri != null && t != null) vm.importLocalLrc(t, uri)
        pendingLrcTrack = null
    }
    val importCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importSpotifyCsv(it) }
    }
    val importPlaylistLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importPlaylistFile(it) }
    }
    val exportM3u8Launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        uri?.let { vm.exportM3u8ToUri(it) }
    }
    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.exportBackupJsonToUri(it) }
    }
    val exportAudioTrackLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/mp4")) { uri ->
        val t = pendingSaveDeviceTrack
        if (uri != null && t != null) vm.exportTrackToDevice(t, uri)
        pendingSaveDeviceTrack = null
    }
    val pickCoverArtLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedArtworkUri = uri
    }

    // Handle back button cleanly across Full Player and secondary tabs
    BackHandler(enabled = isFullPlayerOpen || activePlaylistId != null || selectedTab != AppTab.HOME) {
        when {
            isFullPlayerOpen -> vm.setFullPlayerOpen(false)
            activePlaylistId != null -> vm.openPlaylistFilter(null)
            selectedTab != AppTab.HOME -> selectedTab = AppTab.HOME
        }
    }

    ZineTapeTheme(darkTheme = settings.darkMode) {
        val palette = ZineTheme.palette
        val activeTrack = playerState.currentTrack?.let { cur ->
            tracks.firstOrNull { it.id == cur.id } ?: onlineResults.firstOrNull { it.id == cur.id } ?: cur
        }
        val syncedPlayerState = if (activeTrack !== playerState.currentTrack) {
            playerState.copy(currentTrack = activeTrack)
        } else playerState

        Box(
            modifier = Modifier
                .fillMaxSize()
                .paperTextureBackground(palette.paperBg, palette.ink)
        ) {
            // Centered adaptive container (fluid on phones, comfortably bounded on tablets)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(modifier = Modifier.fillMaxSize().widthIn(max = 640.dp)) {
                    when (selectedTab) {
                        AppTab.HOME -> HomeScreen(
                            tracks = tracks,
                            playlists = playlists,
                            onlineResults = onlineResults,
                            isSearching = isSearching,
                            currentTrack = activeTrack,
                            isPlaying = playerState.isPlaying,
                            selectedMood = selectedMood,
                            darkMode = settings.darkMode,
                            offlineOnly = settings.offlineOnly,
                            onToggleDarkMode = vm::toggleDarkMode,
                            onToggleOfflineOnly = vm::toggleOfflineOnly,
                            onSelectMood = vm::selectMood,
                            onPlayTrack = { vm.playTrack(it) },
                            onTogglePlayPause = vm::togglePlayPause,
                            onDownloadTrack = vm::downloadTrack,
                            onOpenTrackMenu = { menuTrack = it },
                            onSearchOnline = vm::searchOnline,
                            onClearOnlineResults = vm::clearOnlineResults,
                            onOpenPlaylistInLibrary = { plId ->
                                vm.setLibraryFilter(LibraryFilter.PLAYLISTS)
                                vm.openPlaylistFilter(plId)
                                selectedTab = AppTab.LIBRARY
                            }
                        )

                        AppTab.LIBRARY -> LibraryScreen(
                            tracks = tracks,
                            playlists = playlists,
                            queues = queues,
                            activeQueueIndex = settings.activeQueueIndex,
                            selectedFilter = libraryFilter,
                            activePlaylistId = activePlaylistId,
                            currentTrack = activeTrack,
                            isPlaying = playerState.isPlaying,
                            offlineOnly = settings.offlineOnly,
                            driveConnected = driveConnected,
                            driveAuthExpired = driveAuthExpired,
                            isSyncingDrive = isSyncingDrive,
                            onSelectFilter = vm::setLibraryFilter,
                            onOpenPlaylist = vm::openPlaylistFilter,
                            onSelectQueue = vm::setActiveQueue,
                            onRemoveFromQueue = vm::removeTrackFromQueue,
                            onPlayTrack = { vm.playTrack(it) },
                            onDownloadTrack = vm::downloadTrack,
                            onDeleteDownload = vm::deleteDownload,
                            onSaveTrackToDevice = { t ->
                                pendingSaveDeviceTrack = t
                                val mime = GoogleDriveService.explicitAudioMimeFor(t.localFilePath ?: t.title)
                                val ext = GoogleDriveService.extensionForMimeOrName(mime, t.localFilePath ?: t.title)
                                exportAudioTrackLauncher.launch("${t.title.replace(" ", "_")}.$ext")
                            },
                            onImportLocalAudio = { importAudioLauncher.launch(EXPLICIT_AUDIO_MIMES) },
                            onSyncDrive = vm::syncGoogleDrive,
                            onGoToDriveSettings = {
                                selectedTab = AppTab.PROFILE
                                vm.showMessage("Open Connected Apps to connect Google Drive.")
                            },
                            onCreatePlaylist = vm::createPlaylist,
                            onDeletePlaylist = vm::deletePlaylist,
                            onOpenTrackMenu = { menuTrack = it }
                        )

                        AppTab.PROFILE -> ProfileScreen(
                            settings = settings,
                            stats = stats,
                            trackCount = tracks.size,
                            playlistCount = playlists.size,
                            driveConnected = driveConnected,
                            driveAuthExpired = driveAuthExpired,
                            isSyncingDrive = isSyncingDrive,
                            isAiBusy = isAiBusy,
                            aiDiaryReflection = aiDiaryReflection,
                            onImportLocalAudio = { importAudioLauncher.launch(EXPLICIT_AUDIO_MIMES) },
                            onAddDirectUrl = vm::addDirectAudioUrl,
                            onToggleDarkMode = vm::toggleDarkMode,
                            onToggleOfflineOnly = vm::toggleOfflineOnly,
                            onSetCrossfade = vm::setCrossfade,
                            onSavePipedInstances = vm::savePipedInstances,
                            onSaveSpotifySettings = vm::saveSpotifySettings,
                            onImportSpotifyPlaylistUrl = vm::importSpotifyPlaylistUrl,
                            onSyncSpotifyUserPlaylists = vm::syncSpotifyUserPlaylists,
                            onImportSpotifyCsv = { importCsvLauncher.launch(EXPLICIT_CSV_MIMES) },
                            onImportPlaylistJsonOrM3u8 = { importPlaylistLauncher.launch(EXPLICIT_PLAYLIST_MIMES) },
                            onExportM3u8 = { exportM3u8Launcher.launch("desktape_metrolist.m3u8") },
                            onExportFullBackupJson = { exportBackupLauncher.launch("desktape_backup.json") },
                            onSaveDriveConfig = vm::saveDriveConfig,
                            onConnectDriveToken = vm::connectDriveWithToken,
                            onOpenDriveOAuth = {
                                if (!GoogleDriveService.openDriveOAuthInBrowser(context, settings.driveClientId)) {
                                    vm.showMessage("Enter a valid Google OAuth Client ID first.")
                                }
                            },
                            onSyncDrive = vm::syncGoogleDrive,
                            onSaveGeminiApiKey = vm::saveGeminiApiKey,
                            onGenerateVibePlaylist = vm::generateVibePlaylistWithAi,
                            onGenerateDiaryReflection = vm::generateDiaryReflectionWithAi
                        )
                    }
                }
            }

            // Snackbar notifications above dock
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 165.dp, start = 16.dp, end = 16.dp)
            )

            // Compact Floating Frosted-Glass Bottom Dock (ONLY 3 icons!) + Mini-Player
            FloatingFrostedBottomDock(
                selectedTab = selectedTab,
                onSelectTab = {
                    vm.triggerHaptic()
                    selectedTab = it
                },
                currentTrack = activeTrack,
                isPlaying = playerState.isPlaying,
                positionMs = playerState.positionMs,
                durationMs = playerState.durationMs,
                onTogglePlayPause = vm::togglePlayPause,
                onNext = vm::playNext,
                onExpandPlayer = { vm.setFullPlayerOpen(true) },
                modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 600.dp)
            )

            // Full-Screen Player Overlay
            AnimatedVisibility(
                visible = isFullPlayerOpen,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it })
            ) {
                FullPlayerSheet(
                    playerState = syncedPlayerState,
                    settings = settings,
                    lyrics = lyrics,
                    isLoadingLyrics = isLoadingLyrics,
                    aiLyricsNote = aiLyricsNote,
                    isAiBusy = isAiBusy,
                    hasAiKey = settings.geminiApiKey.isNotBlank(),
                    onClose = { vm.setFullPlayerOpen(false) },
                    onTogglePlayPause = vm::togglePlayPause,
                    onNext = vm::playNext,
                    onPrevious = vm::playPrevious,
                    onSeek = vm::seekTo,
                    onToggleAbLoop = vm::toggleAbLoop,
                    onSetVisualMode = vm::setVisualMode,
                    onDownload = vm::downloadTrack,
                    onToggleMoodTag = vm::toggleMoodTagOnTrack,
                    onFetchLyrics = { vm.fetchOnlineLyrics(it) },
                    onImportLrc = { t ->
                        pendingLrcTrack = t
                        importLrcLauncher.launch(EXPLICIT_LRC_MIMES)
                    },
                    onTranslateLyrics = { vm.analyzeLyricsWithAi(explainOnly = false) },
                    onExplainLyrics = { vm.analyzeLyricsWithAi(explainOnly = true) },
                    onUpdateAmbience = vm::updateAmbience,
                    onApplyEqPreset = vm::applyEqPreset,
                    onSetEqBand = vm::setEqBand,
                    onSetBassBoost = vm::setBassBoost,
                    onSetSpeed = vm::setPlaybackSpeed,
                    onSetSleepTimer = vm::setSleepTimer,
                    onOpenTrackMenu = { menuTrack = it }
                )
            }

            // Track "..." Context Menu Bottom Sheet (Open In Bridges, Queue, Playlist, Edit, Download, Mood Tags)
            val currentMenuTrack = menuTrack?.let { m ->
                tracks.firstOrNull { it.id == m.id } ?: onlineResults.firstOrNull { it.id == m.id } ?: m
            }
            if (currentMenuTrack != null) {
                ModalBottomSheet(
                    onDismissRequest = { menuTrack = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = palette.cardBg
                ) {
                    TrackOptionsSheetContent(
                        track = currentMenuTrack,
                        playlists = playlists,
                        onPlayNext = {
                            vm.addTrackToQueue(currentMenuTrack, playNext = true)
                            menuTrack = null
                        },
                        onAddToQueue = {
                            vm.addTrackToQueue(currentMenuTrack, playNext = false)
                            menuTrack = null
                        },
                        onAddToPlaylist = { pl ->
                            vm.addTrackToPlaylist(pl, currentMenuTrack.id)
                            menuTrack = null
                        },
                        onDownload = {
                            vm.downloadTrack(currentMenuTrack)
                            menuTrack = null
                        },
                        onSaveToDevice = {
                            pendingSaveDeviceTrack = currentMenuTrack
                            val ext = currentMenuTrack.localFilePath?.substringAfterLast(".", "m4a") ?: "m4a"
                            exportAudioTrackLauncher.launch("${currentMenuTrack.title.replace(" ", "_")}.$ext")
                            menuTrack = null
                        },
                        onEditTag = {
                            pickedArtworkUri = null
                            editingTrack = currentMenuTrack
                            menuTrack = null
                        },
                        onCleanAndTagAi = {
                            vm.cleanupAndTagTrackWithAi(currentMenuTrack)
                            menuTrack = null
                        },
                        onOpenMetrolist = {
                            OnlineBridgeService.openInMetrolistOrYtMusic(context, currentMenuTrack)
                            menuTrack = null
                        },
                        onOpenSpotify = {
                            OnlineBridgeService.openInSpotify(context, currentMenuTrack)
                            menuTrack = null
                        },
                        onToggleMood = { mood -> vm.toggleMoodTagOnTrack(currentMenuTrack, mood) },
                        onDelete = {
                            vm.deleteTrack(currentMenuTrack)
                            menuTrack = null
                        }
                    )
                }
            }

            // In-App Tag & Album Art Editor Dialog
            val trackToEdit = editingTrack
            if (trackToEdit != null) {
                var title by remember(trackToEdit.id) { mutableStateOf(trackToEdit.title) }
                var artist by remember(trackToEdit.id) { mutableStateOf(trackToEdit.artist) }
                var album by remember(trackToEdit.id) { mutableStateOf(trackToEdit.album) }
                AlertDialog(
                    onDismissRequest = { editingTrack = null },
                    containerColor = palette.cardBg,
                    title = { Text("Edit Tag & Cover Art", style = MaterialTheme.typography.headlineMedium, color = palette.ink) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                            OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artist") }, singleLine = true)
                            OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("Album") }, singleLine = true)
                            Surface(
                                color = palette.stickerMist,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.2.dp, palette.ink),
                                modifier = Modifier.fillMaxWidth().height(48.dp).clickable {
                                    pickCoverArtLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            ) {
                                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, tint = palette.stickerText)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (pickedArtworkUri != null) "New Cover Selected ✓" else "Replace Cover Art", style = MaterialTheme.typography.labelLarge, color = palette.stickerText)
                                }
                            }
                            Surface(
                                color = palette.stickerLavender,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.2.dp, palette.ink),
                                modifier = Modifier.fillMaxWidth().height(48.dp).clickable(enabled = !isAiBusy) {
                                    vm.generateCoverArtWithAi(trackToEdit)
                                    editingTrack = null
                                }
                            ) {
                                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.stickerText)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isAiBusy) "Generating…" else "Generate Pastel Cover (AI)", style = MaterialTheme.typography.labelLarge, color = palette.stickerText)
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            vm.updateTrackMetadata(trackToEdit, title, artist, album, pickedArtworkUri)
                            editingTrack = null
                        }) { Text("Save", color = palette.terracotta) }
                    },
                    dismissButton = {
                        TextButton(onClick = { editingTrack = null }) { Text("Cancel", color = palette.mutedInk) }
                    }
                )
            }
        }
    }
}

@Composable
private fun TrackOptionsSheetContent(
    track: Track,
    playlists: List<Playlist>,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (Playlist) -> Unit,
    onDownload: () -> Unit,
    onSaveToDevice: () -> Unit,
    onEditTag: () -> Unit,
    onCleanAndTagAi: () -> Unit,
    onOpenMetrolist: () -> Unit,
    onOpenSpotify: () -> Unit,
    onToggleMood: (MoodTag) -> Unit,
    onDelete: () -> Unit
) {
    val palette = ZineTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(track.title, style = MaterialTheme.typography.headlineMedium, color = palette.ink)
        Text("${track.artist} • ${track.sourceType.label}", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)

        // Mood stickers quick row
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MoodTag.entries.forEach { mood ->
                val active = track.moodTags.contains(mood)
                Surface(
                    color = if (active) mood.color(palette) else palette.sunkenBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, palette.ink),
                    modifier = Modifier.height(48.dp).clickable { onToggleMood(mood) }
                ) {
                    Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        Text((if (active) "✓ " else "+ ") + mood.label, style = MaterialTheme.typography.labelSmall, color = palette.ink)
                    }
                }
            }
        }

        ZineWashiDivider()
        SheetActionRow("Play Next", Icons.Rounded.PlayArrow, onPlayNext)
        SheetActionRow("Add to Queue", Icons.AutoMirrored.Rounded.QueueMusic, onAddToQueue)
        if (!track.isOfflineAvailable && track.sourceType != AudioSourceType.SPOTIFY_REF) {
            SheetActionRow("Download for Offline Playback", Icons.Rounded.Download, onDownload, tint = palette.terracotta)
        } else if (track.isOfflineAvailable) {
            SheetActionRow("Save Audio File to Device", Icons.Rounded.SaveAlt, onSaveToDevice)
        }
        SheetActionRow("Edit Tag & Cover Art", Icons.Rounded.Edit, onEditTag)
        SheetActionRow("Clean Title & Auto-Tag (AI)", Icons.Rounded.AutoAwesome, onCleanAndTagAi, tint = palette.terracotta)

        ZineWashiDivider()
        Text("Open In (External Bridges)", style = MaterialTheme.typography.labelMedium, color = palette.mutedInk)
        SheetActionRow("Open in Metrolist / YT Music", Icons.AutoMirrored.Rounded.OpenInNew, onOpenMetrolist, tint = palette.terracotta)
        SheetActionRow("Open in Spotify", Icons.AutoMirrored.Rounded.OpenInNew, onOpenSpotify)

        if (playlists.isNotEmpty()) {
            ZineWashiDivider()
            Text("Add to Scrapbook Mixtape", style = MaterialTheme.typography.labelMedium, color = palette.mutedInk)
            playlists.forEach { pl ->
                SheetActionRow(pl.name, Icons.AutoMirrored.Rounded.PlaylistAdd, { onAddToPlaylist(pl) })
            }
        }

        if (track.sourceType != AudioSourceType.DEMO) {
            ZineWashiDivider()
            SheetActionRow("Delete from Library", Icons.Rounded.DeleteOutline, onDelete, tint = Color(0xFFB33A2E))
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun SheetActionRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tint: Color? = null
) {
    val palette = ZineTheme.palette
    val iconTint = tint ?: palette.ink
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = palette.ink)
    }
}
