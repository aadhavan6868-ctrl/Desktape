package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MoodTag
import com.example.data.Playlist
import com.example.data.Track
import com.example.ui.components.BouncyPlayButton
import com.example.ui.components.CoverArtwork
import com.example.ui.components.PerforatedStampCard
import com.example.ui.components.TrackRowCard
import com.example.ui.components.ZineWashiDivider
import com.example.ui.theme.KalamFamily
import com.example.ui.theme.ZineTheme

@Composable
fun HomeScreen(
    tracks: List<Track>,
    playlists: List<Playlist>,
    onlineResults: List<Track>,
    isSearching: Boolean,
    currentTrack: Track?,
    isPlaying: Boolean,
    selectedMood: MoodTag?,
    darkMode: Boolean,
    offlineOnly: Boolean,
    onToggleDarkMode: () -> Unit,
    onToggleOfflineOnly: () -> Unit,
    onSelectMood: (MoodTag?) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onTogglePlayPause: () -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenTrackMenu: (Track) -> Unit,
    onSearchOnline: (String) -> Unit,
    onClearOnlineResults: () -> Unit,
    onOpenPlaylistInLibrary: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = ZineTheme.palette
    var searchQuery by remember { mutableStateOf("") }

    val visibleTracks = remember(tracks, selectedMood, offlineOnly) {
        tracks.filter { t ->
            val okOffline = !offlineOnly || t.isOfflineAvailable
            val okMood = selectedMood == null || t.moodTags.contains(selectedMood)
            okOffline && okMood
        }
    }

    val featuredTrack = currentTrack ?: visibleTracks.firstOrNull() ?: tracks.firstOrNull()
    val terracottaPlaylist = playlists.firstOrNull { it.isTerracottaFeatured } ?: playlists.firstOrNull()
    val showingSearchResults = !offlineOnly && onlineResults.isNotEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Minimal Masthead with generous 48dp touch targets
        item(key = "masthead", contentType = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Desktape",
                    style = MaterialTheme.typography.displayMedium,
                    color = palette.ink
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onToggleOfflineOnly,
                        modifier = Modifier.testTag("offline_mode_chip")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (offlineOnly) palette.terracotta.copy(alpha = 0.16f)
                                    else Color.Transparent
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = "Toggle offline-only mode",
                                tint = if (offlineOnly) palette.terracotta else palette.mutedInk,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleDarkMode,
                        modifier = Modifier.testTag("theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle day/night theme",
                            tint = palette.ink,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 2. Streamlined Search Bar with full-height clear/submit touch targets
        if (!offlineOnly) {
            item(key = "search", contentType = "search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            "Search songs or artists…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = palette.mutedInk,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    trailingIcon = {
                        when {
                            isSearching -> Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.terracotta
                                )
                            }
                            searchQuery.isNotBlank() -> Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        searchQuery = ""
                                        if (onlineResults.isNotEmpty()) onClearOnlineResults()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = palette.mutedInk,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                TextButton(
                                    onClick = { onSearchOnline(searchQuery) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        "Go",
                                        color = palette.terracotta,
                                        fontFamily = KalamFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                }
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchOnline(searchQuery) }),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.ink,
                        unfocusedBorderColor = palette.ink.copy(alpha = 0.28f),
                        focusedContainerColor = palette.cardBg,
                        unfocusedContainerColor = palette.cardBg,
                        focusedTextColor = palette.ink,
                        unfocusedTextColor = palette.ink
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                        .testTag("piped_search_input")
                )
            }
        }

        // Online Search Results (replaces hero clutter while browsing results)
        if (showingSearchResults) {
            item(key = "online_header", contentType = "section") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Search Results", style = MaterialTheme.typography.titleLarge, color = palette.ink)
                    TextButton(
                        onClick = {
                            searchQuery = ""
                            onClearOnlineResults()
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Clear", style = MaterialTheme.typography.labelLarge, color = palette.mutedInk)
                    }
                }
            }
            items(onlineResults.take(8), key = { "online_${it.id}" }, contentType = { "track" }) { track ->
                TrackRowCard(
                    track = track,
                    isCurrent = currentTrack?.id == track.id,
                    isPlaying = isPlaying && currentTrack?.id == track.id,
                    onPlay = { onPlayTrack(track) },
                    onDownload = { onDownloadTrack(track) },
                    onOpenMenu = { onOpenTrackMenu(track) }
                )
            }
            item(key = "online_divider", contentType = "divider") {
                ZineWashiDivider(modifier = Modifier.padding(vertical = 8.dp))
            }
        }

        // 3. Single Unified Hero: Signature Perforated Postage-Stamp + Terracotta Mixtape
        //    (Consolidates the old duplicate Now Featured + Terracotta banner into one focal card)
        if (!showingSearchResults && (terracottaPlaylist != null || featuredTrack != null)) {
            item(key = "hero_stamp", contentType = "hero") {
                val heroBg = if (terracottaPlaylist != null) palette.terracotta
                else (featuredTrack?.accentColor ?: palette.terracotta).copy(alpha = if (palette.isDark) 0.28f else 0.22f)
                val onHeroPrimary = if (terracottaPlaylist != null) Color(0xFFFFFDF9) else palette.ink
                val onHeroSecondary = if (terracottaPlaylist != null) Color(0xFFFFF0E4).copy(alpha = 0.9f) else palette.mutedInk

                PerforatedStampCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp)
                        .testTag("postage_stamp_featured"),
                    innerBgColor = heroBg,
                    onClick = {
                        if (terracottaPlaylist != null) {
                            onOpenPlaylistInLibrary(terracottaPlaylist.id)
                        } else if (featuredTrack != null) {
                            if (currentTrack?.id == featuredTrack.id) onTogglePlayPause()
                            else onPlayTrack(featuredTrack)
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (terracottaPlaylist != null) Modifier.testTag("terracotta_playlist_card")
                                else Modifier
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (featuredTrack != null) {
                            CoverArtwork(
                                track = featuredTrack,
                                modifier = Modifier.size(64.dp),
                                shape = RoundedCornerShape(10.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (terracottaPlaylist != null) "FEATURED MIXTAPE" else "NOW FEATURED",
                                style = MaterialTheme.typography.labelSmall,
                                color = onHeroSecondary
                            )
                            Text(
                                text = terracottaPlaylist?.name ?: featuredTrack?.title.orEmpty(),
                                fontFamily = KalamFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                                color = onHeroPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (terracottaPlaylist != null) {
                                    "${terracottaPlaylist.trackIds.size} tracks • Tap to browse"
                                } else {
                                    featuredTrack?.artist.orEmpty()
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = onHeroSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        if (featuredTrack != null) {
                            BouncyPlayButton(
                                isPlaying = isPlaying && currentTrack?.id == featuredTrack.id,
                                onClick = {
                                    if (currentTrack?.id == featuredTrack.id) onTogglePlayPause()
                                    else onPlayTrack(featuredTrack)
                                },
                                containerColor = if (terracottaPlaylist != null) palette.stickerButter else palette.terracotta,
                                iconColor = if (terracottaPlaylist != null) palette.stickerText else Color(0xFFFFFDF9),
                                size = 50.dp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(palette.stickerButter)
                                    .border(BorderStroke(1.3.dp, palette.ink), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Open mixtape",
                                    tint = palette.stickerText,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Thumb-friendly Mood Filter Strip (48dp height chips)
        item(key = "moods", contentType = "chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MoodChip(
                    label = "All",
                    selected = selectedMood == null,
                    bgColor = palette.stickerButter,
                    onClick = { onSelectMood(null) }
                )
                MoodTag.entries.forEach { mood ->
                    MoodChip(
                        label = mood.label,
                        selected = selectedMood == mood,
                        bgColor = mood.color(palette),
                        onClick = { onSelectMood(mood) }
                    )
                }
            }
        }

        // 5. Calm Shelf Header & Track List
        item(key = "shelf_header", contentType = "section") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, start = 2.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selectedMood?.label ?: "Your Shelf",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.ink
                )
                Text(
                    text = "${visibleTracks.size} tracks",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedInk
                )
            }
        }

        if (visibleTracks.isEmpty()) {
            item(key = "empty_shelf", contentType = "empty") {
                Surface(
                    color = palette.sunkenBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, palette.ink.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = palette.terracotta,
                            modifier = Modifier.size(28.dp)
                        )
                        Text("No tracks match this filter.", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                        Text(
                            "Add local files or URLs from your Diary tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedInk
                        )
                        if (selectedMood != null) {
                            TextButton(
                                onClick = { onSelectMood(null) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Show All Tracks", color = palette.terracotta, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        } else {
            items(visibleTracks, key = { it.id }, contentType = { "track" }) { track ->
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

@Composable
private fun MoodChip(
    label: String,
    selected: Boolean,
    bgColor: Color,
    onClick: () -> Unit
) {
    val palette = ZineTheme.palette
    Surface(
        color = if (selected) bgColor else palette.cardBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) palette.ink else palette.ink.copy(alpha = 0.28f)
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) palette.stickerText else palette.ink
            )
        }
    }
}
