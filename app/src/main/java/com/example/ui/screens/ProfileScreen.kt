package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AppSettings
import com.example.data.ListeningStats
import com.example.data.pastelForIndex
import com.example.ui.components.TiltedStickerBadge
import com.example.ui.components.ZineCard
import com.example.ui.theme.ZineTheme

@Composable
fun ProfileScreen(
    settings: AppSettings,
    stats: ListeningStats,
    trackCount: Int,
    playlistCount: Int,
    driveConnected: Boolean,
    driveAuthExpired: Boolean,
    isSyncingDrive: Boolean,
    isAiBusy: Boolean,
    aiDiaryReflection: String?,
    onImportLocalAudio: () -> Unit,
    onAddDirectUrl: (String, String, String) -> Unit,
    onToggleDarkMode: () -> Unit,
    onToggleOfflineOnly: () -> Unit,
    onSetCrossfade: (Int) -> Unit,
    onSavePipedInstances: (String) -> Unit,
    onSaveSpotifySettings: (String, String) -> Unit,
    onImportSpotifyPlaylistUrl: (String) -> Unit,
    onSyncSpotifyUserPlaylists: () -> Unit,
    onImportSpotifyCsv: () -> Unit,
    onImportPlaylistJsonOrM3u8: () -> Unit,
    onExportM3u8: () -> Unit,
    onExportFullBackupJson: () -> Unit,
    onSaveDriveConfig: (String, String) -> Unit,
    onConnectDriveToken: (String) -> Unit,
    onOpenDriveOAuth: () -> Unit,
    onSyncDrive: () -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onGenerateVibePlaylist: (String) -> Unit,
    onGenerateDiaryReflection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = ZineTheme.palette
    var showDirectUrlForm by remember { mutableStateOf(false) }
    var showBridges by remember { mutableStateOf(false) }
    var showAiBuddy by remember { mutableStateOf(false) }
    var pipedDraft by remember(settings.pipedInstances) { mutableStateOf(settings.pipedInstances.joinToString("\n")) }
    var spotifyUrlDraft by remember { mutableStateOf("") }
    var spotifyClientIdDraft by remember(settings.spotifyClientId) { mutableStateOf(settings.spotifyClientId) }
    var spotifyTokenDraft by remember(settings.spotifyAccessToken) { mutableStateOf(settings.spotifyAccessToken) }
    var driveClientIdDraft by remember(settings.driveClientId) { mutableStateOf(settings.driveClientId) }
    var driveFolderDraft by remember(settings.driveFolderName) { mutableStateOf(settings.driveFolderName) }
    var driveTokenDraft by remember { mutableStateOf("") }
    var geminiKeyDraft by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var vibePromptDraft by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 184.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Text("Personal Diary", style = MaterialTheme.typography.displayMedium, color = palette.ink)
        }

        // 1. Personal Diary Stats + Import Audio & Direct URL
        item(key = "diary_card") {
            ZineCard(containerColor = palette.stickerButter, shadowOffset = 2.5.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.stickerText)
                        Spacer(Modifier.width(6.dp))
                        Text("Your Listening Diary", style = MaterialTheme.typography.headlineMedium, color = palette.stickerText)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DiaryStatPill("Minutes", "${stats.totalMinutes}", palette.cardBg)
                        DiaryStatPill("Sessions", "${stats.totalPlays}", palette.cardBg)
                        DiaryStatPill("Peak Hour", stats.favoriteHourLabel, palette.cardBg)
                    }
                    if (stats.topArtists.isNotEmpty()) {
                        Text("Top Artists", style = MaterialTheme.typography.labelLarge, color = palette.stickerText)
                        val maxVal = stats.topArtists.maxOf { it.second }.coerceAtLeast(1)
                        stats.topArtists.forEachIndexed { idx, (artist, mins) ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(artist, style = MaterialTheme.typography.bodySmall, color = palette.stickerText, modifier = Modifier.width(105.dp), maxLines = 1)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(palette.cardBg.copy(alpha = 0.65f))
                                        .border(BorderStroke(1.dp, palette.ink), RoundedCornerShape(6.dp))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((mins.toFloat() / maxVal.toFloat()).coerceIn(0.1f, 1f))
                                            .height(12.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(pastelForIndex(idx + 2, palette))
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("${mins}m", style = MaterialTheme.typography.labelSmall, color = palette.stickerText)
                            }
                        }
                    } else {
                        Text(
                            "Play any track to start recording your listening diary locally.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.stickerText.copy(alpha = 0.85f)
                        )
                    }

                    // Moved Import Audio & Direct URL cleanly into Personal Diary
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BridgeButton(
                            label = "Import Audio",
                            icon = Icons.Rounded.Add,
                            bgColor = palette.stickerSage,
                            modifier = Modifier.weight(1f).testTag("diary_import_audio_button"),
                            onClick = onImportLocalAudio
                        )
                        BridgeButton(
                            label = "Direct URL",
                            icon = Icons.Rounded.Link,
                            bgColor = palette.cardBg,
                            modifier = Modifier.weight(1f).testTag("diary_direct_url_button"),
                            onClick = { showDirectUrlForm = !showDirectUrlForm }
                        )
                    }

                    AnimatedVisibility(visible = showDirectUrlForm) {
                        DirectUrlDiaryCard(
                            onAdd = { url, title, artist ->
                                onAddDirectUrl(url, title, artist)
                                showDirectUrlForm = false
                            },
                            onCancel = { showDirectUrlForm = false }
                        )
                    }

                    // Opt-in 3-line scrapbook weekly reflection
                    BridgeButton(
                        label = if (isAiBusy) "Writing reflection…" else "Journal Reflection",
                        icon = Icons.Rounded.AutoAwesome,
                        bgColor = palette.stickerLavender,
                        modifier = Modifier.fillMaxWidth().testTag("diary_reflection_button"),
                        onClick = { if (!isAiBusy) onGenerateDiaryReflection() }
                    )
                    if (!aiDiaryReflection.isNullOrBlank()) {
                        Surface(
                            color = palette.cardBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, palette.ink)
                        ) {
                            Text(
                                text = aiDiaryReflection,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.ink,
                                modifier = Modifier.fillMaxWidth().padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. Appearance & Playback Settings
        item(key = "settings_card") {
            ZineCard(containerColor = palette.cardBg, shadowOffset = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Settings", style = MaterialTheme.typography.titleLarge, color = palette.ink)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = palette.terracotta)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Cozy Night Desk", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                                Text("Dark sepia theme", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)
                            }
                        }
                        Switch(checked = settings.darkMode, onCheckedChange = { onToggleDarkMode() }, modifier = Modifier.testTag("settings_dark_mode_switch"))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = palette.terracotta)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Offline-Only Mode", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                                Text("Hide un-downloaded streams", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)
                            }
                        }
                        Switch(checked = settings.offlineOnly, onCheckedChange = { onToggleOfflineOnly() }, modifier = Modifier.testTag("settings_offline_switch"))
                    }
                    Column {
                        Text("Gapless Crossfade: ${settings.crossfadeSeconds}s", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                        Slider(
                            value = settings.crossfadeSeconds.toFloat(),
                            onValueChange = { onSetCrossfade(it.toInt()) },
                            valueRange = 0f..10f,
                            steps = 9,
                            colors = SliderDefaults.colors(thumbColor = palette.terracotta, activeTrackColor = palette.terracotta)
                        )
                    }
                }
            }
        }

        // 3. Collapsible Connected Apps & Bridge
        item(key = "bridges_card") {
            ZineCard(containerColor = palette.cardBg, shadowOffset = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable { showBridges = !showBridges },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = palette.terracotta)
                            Text("Connected Apps & Bridge", style = MaterialTheme.typography.titleLarge, color = palette.ink)
                        }
                        Icon(
                            imageVector = if (showBridges) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showBridges) "Collapse bridges" else "Expand bridges",
                            tint = palette.ink
                        )
                    }

                    AnimatedVisibility(visible = showBridges) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Google Drive Cloud Library Card
                            Surface(
                                color = palette.stickerButter.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.1.dp, palette.ink)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Rounded.CloudQueue, contentDescription = null, tint = palette.ink, modifier = Modifier.size(18.dp))
                                            Text("Google Drive Cloud Library", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                                        }
                                        TiltedStickerBadge(
                                            label = when {
                                                driveAuthExpired -> "EXPIRED"
                                                driveConnected -> "CONNECTED"
                                                else -> "OFF"
                                            },
                                            backgroundColor = when {
                                                driveAuthExpired -> palette.stickerRose
                                                driveConnected -> palette.stickerSage
                                                else -> palette.cardBg
                                            },
                                            rotationDegrees = 2f
                                        )
                                    }
                                    Text(
                                        "Stream or download audio files from your Drive folder (read-only). Token stays in memory only.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.mutedInk
                                    )
                                    OutlinedTextField(
                                        value = driveClientIdDraft,
                                        onValueChange = { driveClientIdDraft = it },
                                        label = { Text("Google OAuth Client ID") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("drive_client_id_input")
                                    )
                                    OutlinedTextField(
                                        value = driveFolderDraft,
                                        onValueChange = { driveFolderDraft = it },
                                        label = { Text("Music Folder Name") },
                                        placeholder = { Text("My Music") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("drive_folder_input")
                                    )
                                    OutlinedTextField(
                                        value = driveTokenDraft,
                                        onValueChange = { driveTokenDraft = it },
                                        label = { Text("OAuth Bearer Access Token") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth().testTag("drive_token_input")
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        BridgeButton(
                                            label = "Save Config",
                                            icon = Icons.Rounded.Backup,
                                            bgColor = palette.cardBg,
                                            modifier = Modifier.weight(1f),
                                            onClick = { onSaveDriveConfig(driveClientIdDraft, driveFolderDraft) }
                                        )
                                        BridgeButton(
                                            label = "Open OAuth",
                                            icon = Icons.Rounded.Link,
                                            bgColor = palette.stickerMist,
                                            modifier = Modifier.weight(1f),
                                            onClick = onOpenDriveOAuth
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        BridgeButton(
                                            label = if (driveAuthExpired) "Reconnect" else if (driveConnected) "Sync Drive" else "Connect Google Drive",
                                            icon = if (driveConnected && !driveAuthExpired) Icons.Rounded.Sync else Icons.Rounded.CloudQueue,
                                            bgColor = palette.terracotta,
                                            modifier = Modifier.weight(1f).testTag("drive_connect_button"),
                                            onClick = {
                                                if (driveTokenDraft.isNotBlank()) {
                                                    onConnectDriveToken(driveTokenDraft)
                                                    driveTokenDraft = ""
                                                } else if (driveConnected && !driveAuthExpired) {
                                                    onSyncDrive()
                                                } else {
                                                    onOpenDriveOAuth()
                                                }
                                            },
                                            darkText = false
                                        )
                                        if (isSyncingDrive) {
                                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = palette.terracotta, strokeWidth = 2.dp)
                                        }
                                    }
                                }
                            }

                            Surface(
                                color = palette.stickerSage.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.1.dp, palette.ink)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Metrolist & YouTube Music", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                                    Text("Import or export JSON & M3U8 playlists.", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        BridgeButton("Import", Icons.Rounded.UploadFile, palette.cardBg, Modifier.weight(1f), onImportPlaylistJsonOrM3u8)
                                        BridgeButton("Export M3U8", Icons.Rounded.Download, palette.terracotta, Modifier.weight(1f), onExportM3u8, darkText = false)
                                    }
                                }
                            }

                            Surface(
                                color = palette.stickerMist.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.1.dp, palette.ink)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Spotify Importer", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                                    Text("Exportify CSV, playlist URL, or 2026 /me/playlists & /items API.", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)
                                    BridgeButton("Upload Spotify CSV", Icons.Rounded.UploadFile, palette.stickerButter, Modifier.fillMaxWidth(), onImportSpotifyCsv)
                                    OutlinedTextField(
                                        value = spotifyUrlDraft,
                                        onValueChange = { spotifyUrlDraft = it },
                                        label = { Text("Spotify Playlist URL") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    BridgeButton(
                                        "Match Playlist Link",
                                        Icons.Rounded.Link,
                                        palette.cardBg,
                                        Modifier.fillMaxWidth(),
                                        onClick = { onImportSpotifyPlaylistUrl(spotifyUrlDraft) }
                                    )
                                    OutlinedTextField(
                                        value = spotifyClientIdDraft,
                                        onValueChange = { spotifyClientIdDraft = it },
                                        label = { Text("Optional Spotify PKCE Client ID") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = spotifyTokenDraft,
                                        onValueChange = { spotifyTokenDraft = it },
                                        label = { Text("Optional OAuth Access Token") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        BridgeButton(
                                            "Save Keys",
                                            Icons.Rounded.Backup,
                                            palette.cardBg,
                                            Modifier.weight(1f),
                                            onClick = { onSaveSpotifySettings(spotifyClientIdDraft, spotifyTokenDraft) }
                                        )
                                        BridgeButton("Sync Playlists", Icons.Rounded.Download, palette.terracotta, Modifier.weight(1f), onSyncSpotifyUserPlaylists, darkText = false)
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Fallback Piped Instances", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                                Text("Optional backup mirrors if primary streaming is unavailable.", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)
                                OutlinedTextField(
                                    value = pipedDraft,
                                    onValueChange = { pipedDraft = it },
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                BridgeButton(
                                    "Save Instances",
                                    Icons.Rounded.Backup,
                                    palette.stickerSage,
                                    Modifier.fillMaxWidth(),
                                    onClick = { onSavePipedInstances(pipedDraft) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3b. Collapsible Opt-In AI Music Buddy (BYO Gemini Key)
        item(key = "ai_buddy_card") {
            val hasKey = settings.geminiApiKey.isNotBlank()
            ZineCard(containerColor = palette.cardBg, shadowOffset = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable { showAiBuddy = !showAiBuddy }
                            .testTag("ai_buddy_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.terracotta)
                            Text("AI Music Buddy", style = MaterialTheme.typography.titleLarge, color = palette.ink)
                            TiltedStickerBadge(
                                label = if (hasKey) "KEY SET" else "OFF",
                                backgroundColor = if (hasKey) palette.stickerSage else palette.sunkenBg,
                                rotationDegrees = -2f
                            )
                        }
                        Icon(
                            imageVector = if (showAiBuddy) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showAiBuddy) "Collapse AI Music Buddy" else "Expand AI Music Buddy",
                            tint = palette.ink
                        )
                    }

                    AnimatedVisibility(visible = showAiBuddy) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Key stays on this device only and is never added to backups. App works fully offline without it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedInk
                            )
                            OutlinedTextField(
                                value = geminiKeyDraft,
                                onValueChange = { geminiKeyDraft = it },
                                label = { Text("Gemini API Key (optional)") },
                                leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = palette.mutedInk) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth().testTag("gemini_key_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BridgeButton(
                                    label = "Save Key",
                                    icon = Icons.Rounded.Backup,
                                    bgColor = palette.stickerSage,
                                    modifier = Modifier.weight(1f).testTag("save_gemini_key_button"),
                                    onClick = { onSaveGeminiApiKey(geminiKeyDraft) }
                                )
                                BridgeButton(
                                    label = "Clear",
                                    icon = Icons.Rounded.CloudOff,
                                    bgColor = palette.sunkenBg,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        geminiKeyDraft = ""
                                        onSaveGeminiApiKey("")
                                    }
                                )
                            }

                            Surface(
                                color = palette.stickerLavender.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.1.dp, palette.ink)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("\"Vibe Check\" Playlist Generator", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                                    OutlinedTextField(
                                        value = vibePromptDraft,
                                        onValueChange = { vibePromptDraft = it },
                                        placeholder = { Text("rainy night hostel study session") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("vibe_prompt_input")
                                    )
                                    if (isAiBusy) {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.terracotta)
                                    }
                                    BridgeButton(
                                        label = if (isAiBusy) "Generating…" else "Generate Mix",
                                        icon = Icons.Rounded.AutoAwesome,
                                        bgColor = palette.terracotta,
                                        modifier = Modifier.fillMaxWidth().testTag("generate_vibe_button"),
                                        onClick = { if (!isAiBusy) onGenerateVibePlaylist(vibePromptDraft) },
                                        darkText = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Full Library JSON Backup & Restore
        item(key = "backup_card") {
            ZineCard(containerColor = palette.cardBg, shadowOffset = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Backup & Restore", style = MaterialTheme.typography.titleLarge, color = palette.ink)
                    Text("$trackCount tracks • $playlistCount playlists", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BridgeButton("Backup JSON", Icons.Rounded.Backup, palette.terracotta, Modifier.weight(1f), onExportFullBackupJson, darkText = false)
                        BridgeButton("Restore JSON", Icons.Rounded.Restore, palette.stickerButter, Modifier.weight(1f), onImportPlaylistJsonOrM3u8)
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectUrlDiaryCard(
    onAdd: (String, String, String) -> Unit,
    onCancel: () -> Unit
) {
    val palette = ZineTheme.palette
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    Surface(
        color = palette.cardBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, palette.ink)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Add Direct Audio URL", style = MaterialTheme.typography.titleMedium, color = palette.ink)
            OutlinedTextField(
                value = url, onValueChange = { url = it },
                placeholder = { Text("https://example.com/song.mp3") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    placeholder = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = artist, onValueChange = { artist = it },
                    placeholder = { Text("Artist") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCancel) { Text("Cancel", color = palette.mutedInk) }
                Spacer(Modifier.width(6.dp))
                Surface(
                    color = palette.terracotta,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.2.dp, palette.ink),
                    modifier = Modifier.clickable { onAdd(url, title, artist) }
                ) {
                    Text(
                        "Add Track",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        color = Color(0xFFFFFDF9),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun DiaryStatPill(label: String, value: String, bg: Color) {
    val palette = ZineTheme.palette
    Surface(
        color = bg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, palette.ink)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = palette.ink)
            Text(label, style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
        }
    }
}

@Composable
private fun BridgeButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    bgColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    darkText: Boolean = true
) {
    val palette = ZineTheme.palette
    val fg = if (darkText) palette.ink else Color(0xFFFFFDF9)
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.2.dp, palette.ink),
        modifier = modifier.height(48.dp).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
        }
    }
}
