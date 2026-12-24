package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioSourceType
import com.example.data.LibraryFilter
import com.example.data.MoodTag
import com.example.data.Playlist
import com.example.data.QueueDeck
import com.example.data.Track
import com.example.data.formatBytes
import com.example.data.pastelForIndex
import com.example.ui.components.TiltedStickerBadge
import com.example.ui.components.TrackRowCard
import com.example.ui.components.ZineCard
import com.example.ui.components.ZineWashiDivider
import com.example.ui.theme.ZineTheme

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    playlists: List<Playlist>,
    queues: List<QueueDeck>,
    activeQueueIndex: Int,
    selectedFilter: LibraryFilter,
    activePlaylistId: String?,
    currentTrack: Track?,
    isPlaying: Boolean,
    offlineOnly: Boolean,
    driveConnected: Boolean,
    driveAuthExpired: Boolean,
    isSyncingDrive: Boolean,
    onSelectFilter: (LibraryFilter) -> Unit,
    onOpenPlaylist: (String?) -> Unit,
    onSelectQueue: (Int) -> Unit,
    onRemoveFromQueue: (Int, String) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onDeleteDownload: (Track) -> Unit,
    onSaveTrackToDevice: (Track) -> Unit,
    onImportLocalAudio: () -> Unit,
    onSyncDrive: () -> Unit,
    onGoToDriveSettings: () -> Unit,
    onCreatePlaylist: (String, String, String, List<MoodTag>) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onOpenTrackMenu: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = ZineTheme.palette
    var showCreatePlaylist by remember { mutableStateOf(false) }

    val activePlaylist = activePlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }
    val downloadedTracks = remember(tracks) { tracks.filter { it.isOfflineAvailable } }
    val localTracks = remember(tracks) { tracks.filter { it.sourceType == AudioSourceType.LOCAL } }
    val driveTracks = remember(tracks) { tracks.filter { it.sourceType == AudioSourceType.DRIVE } }
    val totalStorageBytes = remember(downloadedTracks) { downloadedTracks.sumOf { it.fileSizeBytes } }

    // Smart Auto-Playlists
    val mostPlayed = remember(tracks) { tracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(10) }
    val recentlyAdded = remember(tracks) { tracks.sortedByDescending { it.addedAt }.take(10) }
    val neverPlayedGems = remember(tracks) { tracks.filter { it.playCount == 0 }.take(10) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item(key = "lib_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activePlaylist != null) {
                    IconButton(onClick = { onOpenPlaylist(null) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.ink)
                    }
                }
                Text(
                    text = activePlaylist?.name ?: "Library Shelf",
                    style = MaterialTheme.typography.displayMedium,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // If viewing a single playlist detail
        if (activePlaylist != null) {
            val plTracks = activePlaylist.trackIds.mapNotNull { id -> tracks.firstOrNull { it.id == id } }
            item {
                ZineCard(
                    containerColor = if (activePlaylist.isTerracottaFeatured) palette.terracotta else palette.stickerButter
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = activePlaylist.description.ifBlank { "Curated scrapbook mixtape" },
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (activePlaylist.isTerracottaFeatured) Color(0xFFFFFDF9) else palette.stickerText
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${plTracks.size} tracks",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (activePlaylist.isTerracottaFeatured) Color(0xFFFFF0E0) else palette.stickerText
                        )
                    }
                }
            }
            items(plTracks, key = { "pl_${it.id}" }) { track ->
                TrackRowCard(
                    track = track,
                    isCurrent = currentTrack?.id == track.id,
                    isPlaying = isPlaying && currentTrack?.id == track.id,
                    onPlay = { onPlayTrack(track) },
                    onDownload = { onDownloadTrack(track) },
                    onOpenMenu = { onOpenTrackMenu(track) }
                )
            }
        } else {
            // Filter Tabs
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LibraryFilter.entries.forEach { filter ->
                        val selected = selectedFilter == filter
                        Surface(
                            color = if (selected) palette.stickerButter else palette.cardBg,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(if (selected) 2.dp else 1.2.dp, palette.ink),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { onSelectFilter(filter) }
                                .testTag("filter_${filter.name.lowercase()}")
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) palette.stickerText else palette.ink
                                )
                            }
                        }
                    }
                }
            }

            // Multiple Independent Queues Switcher
            item {
                ZineCard(containerColor = palette.cardBg) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = palette.terracotta, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Independent Tape Queues", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            queues.forEach { q ->
                                val active = q.index == activeQueueIndex
                                Surface(
                                    color = if (active) palette.stickerSage else palette.sunkenBg,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(if (active) 1.8.dp else 1.dp, palette.ink),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clickable { onSelectQueue(q.index) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${q.name} (${q.tracks.size})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (active) palette.stickerText else palette.ink,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        val activeTracks = queues.getOrNull(activeQueueIndex)?.tracks.orEmpty()
                        if (activeTracks.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                activeTracks.take(4).forEach { qt ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "• ${qt.title}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).clickable { onPlayTrack(qt) }
                                        )
                                        IconButton(onClick = { onRemoveFromQueue(activeQueueIndex, qt.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove from queue", tint = palette.mutedInk, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            when (selectedFilter) {
                LibraryFilter.ALL -> {
                    val list = if (offlineOnly) tracks.filter { it.isOfflineAvailable } else tracks
                    items(list, key = { it.id }) { track ->
                        TrackRowCard(
                            track = track,
                            isCurrent = currentTrack?.id == track.id,
                            isPlaying = isPlaying && currentTrack?.id == track.id,
                            onPlay = { onPlayTrack(track) },
                            onDownload = { onDownloadTrack(track) },
                            onOpenMenu = { onOpenTrackMenu(track) }
                        )
                    }
                }

                LibraryFilter.DOWNLOADS -> {
                    item {
                        ZineCard(containerColor = palette.stickerSage) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Offline Storage Used", style = MaterialTheme.typography.labelMedium, color = palette.stickerText)
                                    Text(formatBytes(totalStorageBytes), style = MaterialTheme.typography.headlineMedium, color = palette.stickerText)
                                }
                                TiltedStickerBadge(
                                    label = "${downloadedTracks.size} READY",
                                    backgroundColor = palette.cardBg,
                                    rotationDegrees = 4f
                                )
                            }
                        }
                    }
                    items(downloadedTracks, key = { "dl_${it.id}" }) { track ->
                        ZineCard(containerColor = palette.cardBg) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onPlayTrack(track) },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(track.title, style = MaterialTheme.typography.titleMedium, color = palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${track.artist} • ${formatBytes(track.fileSizeBytes)} • ${track.sourceType.label}", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)
                                    }
                                    Row {
                                        IconButton(onClick = { onSaveTrackToDevice(track) }) {
                                            Icon(Icons.Rounded.SaveAlt, contentDescription = "Save file to device", tint = palette.terracotta)
                                        }
                                        if (track.sourceType != AudioSourceType.DEMO && track.sourceType != AudioSourceType.LOCAL) {
                                            IconButton(onClick = { onDeleteDownload(track) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete download", tint = palette.ink)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryFilter.LOCAL -> {
                    if (localTracks.isEmpty()) {
                        item(key = "empty_local") {
                            ZineCard(containerColor = palette.sunkenBg, onClick = onImportLocalAudio, shadowOffset = 2.dp) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = palette.terracotta, modifier = Modifier.size(30.dp))
                                    Spacer(Modifier.height(6.dp))
                                    Text("No local audio files yet", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                                    Text("Import audio or add a URL from your Personal Diary tab.", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)
                                }
                            }
                        }
                    } else {
                        items(localTracks, key = { "loc_${it.id}" }) { track ->
                            TrackRowCard(
                                track = track,
                                isCurrent = currentTrack?.id == track.id,
                                isPlaying = isPlaying && currentTrack?.id == track.id,
                                onPlay = { onPlayTrack(track) },
                                onDownload = { onDownloadTrack(track) },
                                onOpenMenu = { onOpenTrackMenu(track) }
                            )
                        }
                    }
                }

                LibraryFilter.DRIVE -> {
                    item(key = "drive_status_card") {
                        ZineCard(
                            containerColor = if (driveAuthExpired) palette.stickerRose else palette.stickerMist,
                            shadowOffset = 2.dp
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.CloudQueue,
                                            contentDescription = null,
                                            tint = palette.stickerText
                                        )
                                        Column {
                                            Text(
                                                text = "Google Drive Cloud",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = palette.stickerText
                                            )
                                            Text(
                                                text = when {
                                                    driveAuthExpired -> "Session expired — reconnect to stream."
                                                    driveConnected -> "${driveTracks.size} cloud tracks ready to stream or download."
                                                    else -> "Connect Drive in Profile → Connected Apps."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.stickerText.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                    if (isSyncingDrive) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            color = palette.stickerText,
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (driveConnected && !driveAuthExpired) {
                                        Surface(
                                            color = palette.cardBg,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.2.dp, palette.ink),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clickable(enabled = !isSyncingDrive, onClick = onSyncDrive)
                                                .testTag("drive_sync_button")
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Rounded.Sync, contentDescription = null, tint = palette.ink, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Sync Drive", style = MaterialTheme.typography.labelLarge, color = palette.ink)
                                            }
                                        }
                                    } else {
                                        Surface(
                                            color = palette.terracotta,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.2.dp, palette.ink),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clickable(onClick = onGoToDriveSettings)
                                                .testTag("drive_reconnect_button")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = if (driveAuthExpired) "Reconnect Drive" else "Connect Drive",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color(0xFFFFFDF9)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    val visibleDrive = if (offlineOnly) driveTracks.filter { it.isOfflineAvailable } else driveTracks
                    if (visibleDrive.isEmpty()) {
                        item(key = "empty_drive") {
                            ZineCard(containerColor = palette.sunkenBg, shadowOffset = 2.dp) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (offlineOnly && driveTracks.isNotEmpty()) {
                                            "No downloaded Drive tracks yet."
                                        } else {
                                            "No cloud audio files synced yet."
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.ink
                                    )
                                    Text(
                                        text = "Add your folder & OAuth token in Profile → Connected Apps.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.mutedInk
                                    )
                                }
                            }
                        }
                    } else {
                        items(visibleDrive, key = { "drv_${it.id}" }) { track ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                TrackRowCard(
                                    track = track,
                                    isCurrent = currentTrack?.id == track.id,
                                    isPlaying = isPlaying && currentTrack?.id == track.id,
                                    onPlay = { onPlayTrack(track) },
                                    onDownload = { onDownloadTrack(track) },
                                    onOpenMenu = { onOpenTrackMenu(track) }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    if (track.isOfflineAvailable) {
                                        TiltedStickerBadge(
                                            label = "DOWNLOADED • EQ READY",
                                            backgroundColor = palette.stickerSage,
                                            rotationDegrees = -1.5f
                                        )
                                    } else {
                                        Surface(
                                            color = palette.stickerButter,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, palette.ink),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .clickable { onDownloadTrack(track) }
                                                .testTag("drive_download_${track.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = palette.stickerText, modifier = Modifier.size(16.dp))
                                                Text("Download to Device", style = MaterialTheme.typography.labelSmall, color = palette.stickerText)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryFilter.PLAYLISTS -> {
                    item {
                        ZineCard(
                            containerColor = palette.stickerRose,
                            onClick = { showCreatePlaylist = true }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.stickerText)
                                Spacer(Modifier.width(6.dp))
                                Text("Create New Scrapbook Mixtape", style = MaterialTheme.typography.titleMedium, color = palette.stickerText)
                            }
                        }
                    }
                    items(playlists, key = { it.id }) { pl ->
                        val cardBg = if (pl.isTerracottaFeatured) palette.terracotta else pastelForIndex(pl.name.length, palette)
                        val textColor = if (pl.isTerracottaFeatured) Color(0xFFFFFDF9) else palette.stickerText
                        ZineCard(
                            containerColor = cardBg,
                            onClick = { onOpenPlaylist(pl.id) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.titleLarge, color = textColor)
                                    Text("${pl.trackIds.size} tracks • ${pl.description}", style = MaterialTheme.typography.bodySmall, color = textColor.copy(alpha = 0.88f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (!pl.isTerracottaFeatured) {
                                    IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete playlist", tint = textColor)
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryFilter.AUTO -> {
                    item {
                        Text("Smart Auto-Playlists", style = MaterialTheme.typography.titleLarge, color = palette.ink)
                    }
                    item {
                        AutoPlaylistSection("Most Played", "Your heaviest rotation tapes", palette.stickerButter, mostPlayed, currentTrack, isPlaying, onPlayTrack, onDownloadTrack, onOpenTrackMenu)
                    }
                    item { ZineWashiDivider() }
                    item {
                        AutoPlaylistSection("Recently Added", "Fresh stickers on your desk", palette.stickerMist, recentlyAdded, currentTrack, isPlaying, onPlayTrack, onDownloadTrack, onOpenTrackMenu)
                    }
                    item { ZineWashiDivider() }
                    item {
                        AutoPlaylistSection("Never Played Gems", "Unspun sides waiting for a listen", palette.stickerLavender, neverPlayedGems, currentTrack, isPlaying, onPlayTrack, onDownloadTrack, onOpenTrackMenu)
                    }
                }
            }
        }
    }

    if (showCreatePlaylist) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var badge by remember { mutableStateOf("NEW") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            containerColor = palette.cardBg,
            title = { Text("New Scrapbook Mixtape", style = MaterialTheme.typography.headlineMedium, color = palette.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Mixtape Name") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Liner Note") }, singleLine = true)
                    OutlinedTextField(value = badge, onValueChange = { badge = it.take(10) }, label = { Text("Sticker Badge") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreatePlaylist(name, desc, badge, emptyList())
                    showCreatePlaylist = false
                }) { Text("Create", color = palette.terracotta) }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel", color = palette.mutedInk) }
            }
        )
    }
}

@Composable
private fun AutoPlaylistSection(
    title: String,
    subtitle: String,
    stickerColor: Color,
    tracks: List<Track>,
    currentTrack: Track?,
    isPlaying: Boolean,
    onPlayTrack: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenTrackMenu: (Track) -> Unit
) {
    val palette = ZineTheme.palette
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TiltedStickerBadge(label = title, backgroundColor = stickerColor, rotationDegrees = -2f)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)
        }
        if (tracks.isEmpty()) {
            Text("Keep listening to fill this shelf!", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)
        } else {
            tracks.take(3).forEach { track ->
                TrackRowCard(
                    track = track,
                    isCurrent = currentTrack?.id == track.id,
                    isPlaying = isPlaying && currentTrack?.id == track.id,
                    onPlay = { onPlayTrack(track) },
                    onDownload = { onDownloadTrack(track) },
                    onOpenMenu = { onOpenTrackMenu(track) }
                )
            }
        }
    }
}
