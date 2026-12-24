package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppTab
import com.example.data.Track
import com.example.ui.theme.ZineTheme

/**
 * Compact floating frosted-glass bottom navigation dock containing ONLY 3 icons
 * (Home, Library/Music Note, Profile/User) softly tinted with the current track's accent color.
 * NO hearts or extra clutter on the dock.
 */
@Composable
fun FloatingFrostedBottomDock(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    currentTrack: Track?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onExpandPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = ZineTheme.palette
    val ambientColor by animateColorAsState(
        targetValue = currentTrack?.accentColor ?: palette.terracotta,
        animationSpec = spring(stiffness = 120f),
        label = "ambient_dock_tint"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Floating Mini-Player Pill tinted softly with ambient track glow
        if (currentTrack != null) {
            val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(elevation = 10.dp, shape = RoundedCornerShape(22.dp), ambientColor = ambientColor, spotColor = ambientColor)
                    .clickable(onClick = onExpandPlayer)
                    .testTag("mini_player_bar"),
                shape = RoundedCornerShape(22.dp),
                color = palette.cardBg,
                border = BorderStroke(1.5.dp, palette.ink)
            ) {
                val midTint = ambientColor.copy(alpha = if (palette.isDark) 0.24f else 0.18f).compositeOver(palette.cardBg)
                Box(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.cardBg, midTint, palette.cardBg)
                            )
                        )
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CoverArtwork(
                                track = currentTrack,
                                modifier = Modifier.size(42.dp),
                                shape = RoundedCornerShape(10.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentTrack.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isPlaying) {
                                        AnimatedEqualizerBars(
                                            isPlaying = true,
                                            color = palette.terracotta,
                                            modifier = Modifier.height(11.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                    }
                                    Text(
                                        text = currentTrack.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.mutedInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier.testTag("mini_play_pause")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = palette.ink,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            IconButton(
                                onClick = onNext,
                                modifier = Modifier.testTag("mini_next")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Next track",
                                    tint = palette.ink,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = palette.terracotta,
                            trackColor = Color.Transparent
                        )
                    }
                }
            }
        }

        // Compact floating frosted-glass dock — ONLY 3 icons (Home, Library/Music Note, Profile/User)
        Surface(
            modifier = Modifier
                .shadow(elevation = 12.dp, shape = RoundedCornerShape(32.dp), ambientColor = ambientColor, spotColor = ambientColor),
            shape = RoundedCornerShape(32.dp),
            color = palette.cardBg,
            border = BorderStroke(1.5.dp, palette.ink)
        ) {
            val dockMidTint = ambientColor.copy(alpha = if (palette.isDark) 0.20f else 0.14f).compositeOver(palette.cardBg)
            Row(
                modifier = Modifier
                    .background(
                        Brush.horizontalGradient(
                            listOf(palette.cardBg, dockMidTint, palette.cardBg)
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockIconButton(
                    selected = selectedTab == AppTab.HOME,
                    selectedIcon = Icons.Rounded.Home,
                    unselectedIcon = Icons.Outlined.Home,
                    contentDescription = "Home",
                    testTag = "nav_home",
                    onClick = { onSelectTab(AppTab.HOME) }
                )
                DockIconButton(
                    selected = selectedTab == AppTab.LIBRARY,
                    selectedIcon = Icons.Rounded.MusicNote,
                    unselectedIcon = Icons.Outlined.MusicNote,
                    contentDescription = "Library",
                    testTag = "nav_library",
                    onClick = { onSelectTab(AppTab.LIBRARY) }
                )
                DockIconButton(
                    selected = selectedTab == AppTab.PROFILE,
                    selectedIcon = Icons.Rounded.Person,
                    unselectedIcon = Icons.Outlined.Person,
                    contentDescription = "Profile",
                    testTag = "nav_profile",
                    onClick = { onSelectTab(AppTab.PROFILE) }
                )
            }
        }
    }
}

@Composable
private fun DockIconButton(
    selected: Boolean,
    selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = ZineTheme.palette
    val pillColor by animateColorAsState(
        targetValue = if (selected) palette.terracotta else Color.Transparent,
        label = "dock_pill"
    )
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 48.dp)
            .clip(CircleShape)
            .background(pillColor)
            .then(
                if (selected) Modifier.border(BorderStroke(1.3.dp, palette.ink), CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = contentDescription,
            tint = if (selected) Color(0xFFFFFDF9) else palette.ink,
            modifier = Modifier.size(26.dp)
        )
    }
}
