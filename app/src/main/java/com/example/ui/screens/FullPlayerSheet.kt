package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.PlayerRuntimeState
import com.example.data.AmbienceState
import com.example.data.AppSettings
import com.example.data.EqPreset
import com.example.data.LyricLine
import com.example.data.MoodTag
import com.example.data.PlayerVisualMode
import com.example.data.RainPreset
import com.example.data.SleepTimerOption
import com.example.data.Track
import com.example.data.formatDurationMs
import com.example.ui.components.BouncyPlayButton
import com.example.ui.components.CoverArtwork
import com.example.ui.components.TiltedStickerBadge
import com.example.ui.components.ZineCard
import com.example.ui.components.paperTextureBackground
import com.example.ui.theme.KalamFamily
import com.example.ui.theme.ZineTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class PlayerDrawerTab(val label: String) {
    LYRICS("Lyrics"),
    AMBIENCE("Ambience"),
    EQ("5-Band EQ"),
    TIMER("Timer & Speed")
}

@Composable
fun FullPlayerSheet(
    playerState: PlayerRuntimeState,
    settings: AppSettings,
    lyrics: List<LyricLine>,
    isLoadingLyrics: Boolean,
    aiLyricsNote: String?,
    isAiBusy: Boolean,
    hasAiKey: Boolean,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleAbLoop: () -> Unit,
    onSetVisualMode: (PlayerVisualMode) -> Unit,
    onDownload: (Track) -> Unit,
    onToggleMoodTag: (Track, MoodTag) -> Unit,
    onFetchLyrics: (Track) -> Unit,
    onImportLrc: (Track) -> Unit,
    onTranslateLyrics: () -> Unit,
    onExplainLyrics: () -> Unit,
    onUpdateAmbience: (AmbienceState) -> Unit,
    onApplyEqPreset: (EqPreset) -> Unit,
    onSetEqBand: (Int, Float) -> Unit,
    onSetBassBoost: (Int) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit,
    onOpenTrackMenu: (Track) -> Unit
) {
    val palette = ZineTheme.palette
    val track = playerState.currentTrack ?: return
    val ambient = track.accentColor
    var activeDrawer by remember { mutableStateOf<PlayerDrawerTab?>(null) }

    val progress = if (playerState.durationMs > 0L) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .paperTextureBackground(palette.paperBg, palette.ink)
            .background(
                Brush.verticalGradient(
                    listOf(
                        ambient.copy(alpha = if (palette.isDark) 0.28f else 0.22f),
                        Color.Transparent,
                        ambient.copy(alpha = if (palette.isDark) 0.16f else 0.12f)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("collapse_player_button")) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close player", tint = palette.ink, modifier = Modifier.size(30.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("NOW SPINNING", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                    Text(track.album, style = MaterialTheme.typography.labelLarge, color = palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onOpenTrackMenu(track) }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Track options", tint = palette.ink)
                }
            }

            // Visual Mode Toggle (Art Card / Spinning Vinyl / Dual-Reel Cassette)
            Surface(
                color = palette.cardBg,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.3.dp, palette.ink)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PlayerVisualMode.entries.forEach { mode ->
                        val selected = settings.visualMode == mode
                        Surface(
                            color = if (selected) palette.terracotta else Color.Transparent,
                            shape = RoundedCornerShape(16.dp),
                            border = if (selected) BorderStroke(1.2.dp, palette.ink) else null,
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { onSetVisualMode(mode) }
                                .testTag("visual_mode_${mode.name.lowercase()}")
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color(0xFFFFFDF9) else palette.ink
                                )
                            }
                        }
                    }
                }
            }

            // Stage: Art Card, Spinning Vinyl, or Animated Dual-Reel Cassette Tape
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(targetState = settings.visualMode, label = "visual_stage") { mode ->
                    when (mode) {
                        PlayerVisualMode.ART -> {
                            ZineCard(
                                cornerRadius = 22.dp,
                                shadowOffset = 4.dp,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                CoverArtwork(
                                    track = track,
                                    modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(22.dp)
                                )
                            }
                        }

                        PlayerVisualMode.VINYL -> SpinningVinylDisc(track = track, isPlaying = playerState.isPlaying)
                        PlayerVisualMode.CASSETTE -> AnimatedCassetteTape(track = track, isPlaying = playerState.isPlaying)
                    }
                }

                if (track.stickerBadge.isNotBlank()) {
                    TiltedStickerBadge(
                        label = track.stickerBadge,
                        backgroundColor = palette.stickerButter,
                        rotationDegrees = 8f,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                    )
                }
            }

            // Title, Artist & Download Action
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = palette.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} • ${track.sourceType.label}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.mutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (track.isOfflineAvailable) {
                    Surface(
                        color = palette.stickerSage,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, palette.ink)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Offline ready", tint = palette.stickerText, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Offline", style = MaterialTheme.typography.labelSmall, color = palette.stickerText)
                        }
                    }
                } else {
                    IconButton(onClick = { onDownload(track) }, modifier = Modifier.testTag("player_download_button")) {
                        Icon(Icons.Rounded.Download, contentDescription = "Download track", tint = palette.terracotta, modifier = Modifier.size(28.dp))
                    }
                }
            }

            if (track.downloadProgress != null) {
                LinearProgressIndicator(
                    progress = { track.downloadProgress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                    color = palette.terracotta,
                    trackColor = palette.sunkenBg
                )
            }

            if (playerState.errorMessage != null) {
                ZineCard(containerColor = palette.stickerRose) {
                    Text(
                        text = playerState.errorMessage,
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.stickerText
                    )
                }
            }

            // Sticker Mood Tag Picker
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MoodTag.entries.forEach { mood ->
                    val tagged = track.moodTags.contains(mood)
                    Surface(
                        color = if (tagged) mood.color(palette) else palette.cardBg.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(if (tagged) 1.6.dp else 1.dp, palette.ink),
                        modifier = Modifier.height(48.dp).clickable { onToggleMoodTag(track, mood) }
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = (if (tagged) "✓ " else "+ ") + mood.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tagged) palette.stickerText else palette.mutedInk
                            )
                        }
                    }
                }
            }

            // Progress Scrubber + A-B Loop indicator
            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = progress,
                    onValueChange = { frac ->
                        onSeek((frac * playerState.durationMs).toLong())
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = palette.terracotta,
                        activeTrackColor = palette.terracotta,
                        inactiveTrackColor = palette.ink.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatDurationMs(playerState.positionMs), style = MaterialTheme.typography.bodySmall, color = palette.ink)
                    if (playerState.loopAMs != null) {
                        val bLabel = playerState.loopBMs?.let { formatDurationMs(it) } ?: "…"
                        TiltedStickerBadge(
                            label = "LOOP ${formatDurationMs(playerState.loopAMs)} → $bLabel",
                            backgroundColor = palette.stickerButter,
                            rotationDegrees = 0f
                        )
                    } else if (playerState.sleepRemainingSec != null) {
                        val m = playerState.sleepRemainingSec / 60
                        val s = playerState.sleepRemainingSec % 60
                        TiltedStickerBadge(
                            label = "SLEEP %d:%02d".format(m, s),
                            backgroundColor = palette.stickerLavender,
                            rotationDegrees = 0f
                        )
                    }
                    Text(formatDurationMs(playerState.durationMs), style = MaterialTheme.typography.bodySmall, color = palette.ink)
                }
            }

            // Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // A-B Loop Toggle
                IconButton(
                    onClick = onToggleAbLoop,
                    modifier = Modifier.testTag("ab_loop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = "Toggle A-B Loop",
                        tint = if (playerState.loopAMs != null) palette.terracotta else palette.ink,
                        modifier = Modifier.size(26.dp)
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.testTag("player_prev")) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = palette.ink, modifier = Modifier.size(34.dp))
                }
                if (playerState.isBuffering) {
                    CircularProgressIndicator(color = palette.terracotta, modifier = Modifier.size(56.dp))
                } else {
                    BouncyPlayButton(
                        isPlaying = playerState.isPlaying,
                        onClick = onTogglePlayPause,
                        size = 66.dp
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.testTag("player_next")) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = palette.ink, modifier = Modifier.size(34.dp))
                }
                IconButton(
                    onClick = { activeDrawer = if (activeDrawer == PlayerDrawerTab.LYRICS) null else PlayerDrawerTab.LYRICS },
                    modifier = Modifier.testTag("player_lyrics_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Toggle synced lyrics",
                        tint = if (activeDrawer == PlayerDrawerTab.LYRICS) palette.terracotta else palette.ink,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // Drawer Tool Chips (Lyrics / Ambience / 5-Band EQ / Timer & Speed)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DrawerToolChip("Lyrics", Icons.Rounded.Lyrics, activeDrawer == PlayerDrawerTab.LYRICS, palette.stickerButter) {
                    activeDrawer = if (activeDrawer == PlayerDrawerTab.LYRICS) null else PlayerDrawerTab.LYRICS
                }
                DrawerToolChip("Ambience", Icons.Rounded.WaterDrop, activeDrawer == PlayerDrawerTab.AMBIENCE || playerState.ambience.isAnyActive, palette.stickerMist) {
                    activeDrawer = if (activeDrawer == PlayerDrawerTab.AMBIENCE) null else PlayerDrawerTab.AMBIENCE
                }
                DrawerToolChip("5-Band EQ", Icons.Rounded.Equalizer, activeDrawer == PlayerDrawerTab.EQ, palette.stickerSage) {
                    activeDrawer = if (activeDrawer == PlayerDrawerTab.EQ) null else PlayerDrawerTab.EQ
                }
                DrawerToolChip("Timer & Speed", Icons.Rounded.Bedtime, activeDrawer == PlayerDrawerTab.TIMER || playerState.sleepTimerOption != SleepTimerOption.OFF, palette.stickerLavender) {
                    activeDrawer = if (activeDrawer == PlayerDrawerTab.TIMER) null else PlayerDrawerTab.TIMER
                }
            }

            // Expanded Drawer Card
            when (activeDrawer) {
                PlayerDrawerTab.LYRICS -> LyricsDrawerCard(
                    lyrics = lyrics,
                    positionMs = playerState.positionMs,
                    isLoading = isLoadingLyrics,
                    aiLyricsNote = aiLyricsNote,
                    isAiBusy = isAiBusy,
                    hasAiKey = hasAiKey,
                    onFetchOnline = { onFetchLyrics(track) },
                    onImportLrc = { onImportLrc(track) },
                    onTranslate = onTranslateLyrics,
                    onExplain = onExplainLyrics,
                    onSeekToLine = { onSeek(it) }
                )

                PlayerDrawerTab.AMBIENCE -> AmbienceMixerCard(
                    ambience = playerState.ambience,
                    onUpdate = onUpdateAmbience
                )

                PlayerDrawerTab.EQ -> EqualizerCard(
                    settings = settings,
                    eqBypassed = playerState.eqBypassed,
                    onSelectPreset = onApplyEqPreset,
                    onSetBand = onSetEqBand,
                    onSetBassBoost = onSetBassBoost
                )

                PlayerDrawerTab.TIMER -> SpeedAndSleepCard(
                    speed = settings.playbackSpeed,
                    sleepOption = playerState.sleepTimerOption,
                    sleepRemainingSec = playerState.sleepRemainingSec,
                    onSetSpeed = onSetSpeed,
                    onSetSleepTimer = onSetSleepTimer
                )

                null -> Unit
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DrawerToolChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    val palette = ZineTheme.palette
    Surface(
        color = if (active) activeColor else palette.cardBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (active) 1.8.dp else 1.2.dp, palette.ink),
        modifier = Modifier.height(48.dp).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = if (active) palette.stickerText else palette.ink, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (active) palette.stickerText else palette.ink)
        }
    }
}

@Composable
private fun SpinningVinylDisc(track: Track, isPlaying: Boolean) {
    val palette = ZineTheme.palette
    val rotation = if (isPlaying) {
        val infinite = rememberInfiniteTransition(label = "vinyl_spin")
        val angle by infinite.animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
            label = "vinyl_angle"
        )
        angle
    } else 0f

    Box(modifier = Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = rotation }) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = Color(0xFF1E1D1C), radius = r, center = c)
            drawCircle(color = palette.ink, radius = r, center = c, style = Stroke(3.dp.toPx()))
            // Subtle vinyl grooves
            for (i in 1..6) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = r * (0.42f + i * 0.085f),
                    center = c,
                    style = Stroke(1.3.dp.toPx())
                )
            }
            // Specular highlight arc
            drawArc(
                color = Color.White.copy(alpha = 0.14f),
                startAngle = -35f,
                sweepAngle = 55f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.78f, c.y - r * 0.78f),
                size = Size(r * 1.56f, r * 1.56f),
                style = Stroke(10.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        // Center album art label
        CoverArtwork(
            track = track,
            modifier = Modifier.size(104.dp).graphicsLayer { rotationZ = rotation },
            shape = CircleShape
        )
        // Spindle hole
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(palette.paperBg)
                .border(BorderStroke(1.5.dp, palette.ink), CircleShape)
        )
    }
}

@Composable
private fun AnimatedCassetteTape(track: Track, isPlaying: Boolean) {
    val palette = ZineTheme.palette
    val rot = if (isPlaying) {
        val infinite = rememberInfiniteTransition(label = "tape_reels")
        val reelAngle by infinite.animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
            label = "reel_angle"
        )
        reelAngle
    } else 0f

    ZineCard(
        containerColor = palette.cardBg,
        cornerRadius = 18.dp,
        shadowOffset = 4.dp,
        modifier = Modifier.fillMaxWidth().aspectRatio(1.45f)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            // Cassette sticker label header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(track.accentColor.copy(alpha = 0.5f))
                    .border(BorderStroke(1.3.dp, palette.ink), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "SIDE A  •  ${track.title}",
                    fontFamily = KalamFamily,
                    fontWeight = FontWeight.Bold,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 15.sp
                )
            }

            // Dual spinning cassette reels window
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.sunkenBg)
                    .border(BorderStroke(1.4.dp, palette.ink), RoundedCornerShape(10.dp))
            ) {
                val leftC = Offset(size.width * 0.28f, size.height / 2f)
                val rightC = Offset(size.width * 0.72f, size.height / 2f)
                val reelR = size.height * 0.34f

                // Magnetic tape ribbon connecting reels
                drawLine(
                    color = Color(0xFF2E221D),
                    start = Offset(leftC.x, leftC.y + reelR * 0.85f),
                    end = Offset(rightC.x, rightC.y + reelR * 0.85f),
                    strokeWidth = 3.dp.toPx()
                )

                listOf(leftC, rightC).forEach { center ->
                    // Outer dark tape wound ring
                    drawCircle(color = Color(0xFF3A2D28), radius = reelR * 1.15f, center = center)
                    drawCircle(color = palette.paperBg, radius = reelR * 0.78f, center = center)
                    drawCircle(color = palette.ink, radius = reelR * 0.78f, center = center, style = Stroke(2.dp.toPx()))
                    rotate(degrees = rot, pivot = center) {
                        for (k in 0 until 6) {
                            val rad = (k * 60.0) * PI / 180.0
                            val sx = center.x + (reelR * 0.25f) * cos(rad).toFloat()
                            val sy = center.y + (reelR * 0.25f) * sin(rad).toFloat()
                            val ex = center.x + (reelR * 0.72f) * cos(rad).toFloat()
                            val ey = center.y + (reelR * 0.72f) * sin(rad).toFloat()
                            drawLine(color = palette.ink, start = Offset(sx, sy), end = Offset(ex, ey), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                        }
                    }
                    drawCircle(color = palette.ink, radius = reelR * 0.2f, center = center)
                }
            }

            // Bottom trapezoid cutout
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("DESKTAPE C-60", style = MaterialTheme.typography.labelSmall, color = palette.mutedInk)
                Text(if (isPlaying) "● REC / PLAY" else "❚❚ PAUSED", style = MaterialTheme.typography.labelSmall, color = palette.terracotta)
            }
        }
    }
}

@Composable
private fun LyricsDrawerCard(
    lyrics: List<LyricLine>,
    positionMs: Long,
    isLoading: Boolean,
    aiLyricsNote: String?,
    isAiBusy: Boolean,
    hasAiKey: Boolean,
    onFetchOnline: () -> Unit,
    onImportLrc: () -> Unit,
    onTranslate: () -> Unit,
    onExplain: () -> Unit,
    onSeekToLine: (Long) -> Unit
) {
    val palette = ZineTheme.palette
    val activeIdx = remember(lyrics, positionMs) {
        lyrics.indexOfLast { it.timeMs <= positionMs + 300L }
    }
    ZineCard(containerColor = palette.cardBg) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Synced Karaoke Lyrics", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        color = palette.stickerButter,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.ink),
                        modifier = Modifier.height(48.dp).clickable(onClick = onFetchOnline)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text("LRCLIB", style = MaterialTheme.typography.labelSmall, color = palette.stickerText)
                        }
                    }
                    IconButton(onClick = onImportLrc) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = "Import .lrc file", tint = palette.ink)
                    }
                }
            }
            if (lyrics.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = if (hasAiKey) palette.stickerMist else palette.sunkenBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.ink),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable(enabled = !isAiBusy, onClick = onTranslate)
                            .testTag("lyrics_translate_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Translate, contentDescription = null, tint = palette.stickerText, modifier = Modifier.size(16.dp))
                            Text("Translate", style = MaterialTheme.typography.labelSmall, color = if (hasAiKey) palette.stickerText else palette.mutedInk)
                        }
                    }
                    Surface(
                        color = if (hasAiKey) palette.stickerLavender else palette.sunkenBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.ink),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable(enabled = !isAiBusy, onClick = onExplain)
                            .testTag("lyrics_meaning_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.stickerText, modifier = Modifier.size(16.dp))
                            Text("Meaning", style = MaterialTheme.typography.labelSmall, color = if (hasAiKey) palette.stickerText else palette.mutedInk)
                        }
                    }
                }
            }
            if (isLoading || isAiBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.terracotta)
            }
            if (!aiLyricsNote.isNullOrBlank()) {
                Surface(
                    color = palette.stickerButter.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.1.dp, palette.ink)
                ) {
                    Text(
                        text = aiLyricsNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ink,
                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                    )
                }
            }
            if (lyrics.isEmpty()) {
                Text(
                    "No lyrics yet. Tap LRCLIB to auto-fetch or upload a local .lrc file.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedInk,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                )
            } else {
                lyrics.forEachIndexed { idx, line ->
                    val isActive = idx == activeIdx
                    Text(
                        text = line.text,
                        fontFamily = KalamFamily,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        fontSize = if (isActive) 22.sp else 16.sp,
                        color = if (isActive) palette.terracotta else palette.mutedInk,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeekToLine(line.timeMs) }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AmbienceMixerCard(
    ambience: AmbienceState,
    onUpdate: (AmbienceState) -> Unit
) {
    val palette = ZineTheme.palette
    ZineCard(containerColor = palette.cardBg) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Lo-Fi Ambience Mixer", style = MaterialTheme.typography.titleMedium, color = palette.ink)
            Text("Layer procedural soundscapes under any song — or play rain solo.", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk)

            // Standalone Procedural Rain Generator (Pink Noise + Biquad Filters)
            Surface(
                color = palette.stickerMist.copy(alpha = 0.42f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, palette.ink)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = palette.ink, modifier = Modifier.size(18.dp))
                                Text("Rain Generator", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                            }
                            Text(
                                text = "Pink noise + filters • standalone",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedInk
                            )
                        }
                        Surface(
                            color = if (ambience.isRainActive) palette.terracotta else palette.cardBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, palette.ink),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable {
                                    val nextVol = if (ambience.isRainActive) 0f else ambience.rainPreset.defaultIntensity
                                    onUpdate(ambience.copy(rain = nextVol))
                                }
                                .testTag("rain_toggle_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (ambience.isRainActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (ambience.isRainActive) "Stop rain" else "Play rain",
                                    tint = if (ambience.isRainActive) Color(0xFFFFFDF9) else palette.ink,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (ambience.isRainActive) "Stop" else "Play",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (ambience.isRainActive) Color(0xFFFFFDF9) else palette.ink
                                )
                            }
                        }
                    }

                    // Rain intensity presets
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RainPreset.entries.forEach { preset ->
                            val sel = ambience.rainPreset == preset
                            Surface(
                                color = if (sel) palette.stickerButter else palette.cardBg,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(if (sel) 1.6.dp else 1.dp, palette.ink),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable {
                                        onUpdate(
                                            ambience.copy(
                                                rainPreset = preset,
                                                rain = if (ambience.isRainActive) preset.defaultIntensity else ambience.rain,
                                                rainToneHz = preset.toneHz,
                                                rainDroplets = preset.droplets
                                            )
                                        )
                                    }
                                    .testTag("rain_preset_${preset.name.lowercase()}")
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(preset.label, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.stickerText else palette.ink)
                                }
                            }
                        }
                    }

                    AmbienceSliderRow("Volume", ambience.rain) { onUpdate(ambience.copy(rain = it)) }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Filter Tone", style = MaterialTheme.typography.bodyMedium, color = palette.ink, modifier = Modifier.width(110.dp))
                        Slider(
                            value = ambience.rainToneHz,
                            onValueChange = { onUpdate(ambience.copy(rainToneHz = it)) },
                            valueRange = 450f..4000f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = palette.terracotta, activeTrackColor = palette.terracotta)
                        )
                        Text(
                            text = if (ambience.rainToneHz >= 1000f) "%.1fk".format(ambience.rainToneHz / 1000f) else "${ambience.rainToneHz.toInt()}Hz",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedInk,
                            modifier = Modifier.width(42.dp),
                            textAlign = TextAlign.End
                        )
                    }
                    AmbienceSliderRow("Droplets", ambience.rainDroplets) { onUpdate(ambience.copy(rainDroplets = it)) }
                }
            }

            AmbienceSliderRow("Vinyl Crackle", ambience.vinylCrackle) { onUpdate(ambience.copy(vinylCrackle = it)) }
            AmbienceSliderRow("Forest Wind", ambience.forestWind) { onUpdate(ambience.copy(forestWind = it)) }
            AmbienceSliderRow("Café Hum", ambience.cafeHum) { onUpdate(ambience.copy(cafeHum = it)) }
        }
    }
}

@Composable
private fun AmbienceSliderRow(label: String, value: Float, onValueChange: (Float) -> Unit) {
    val palette = ZineTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.ink, modifier = Modifier.width(110.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = palette.terracotta, activeTrackColor = palette.terracotta)
        )
        Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
    }
}

@Composable
private fun EqualizerCard(
    settings: AppSettings,
    eqBypassed: Boolean,
    onSelectPreset: (EqPreset) -> Unit,
    onSetBand: (Int, Float) -> Unit,
    onSetBassBoost: (Int) -> Unit
) {
    val palette = ZineTheme.palette
    val bandLabels = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")
    ZineCard(containerColor = palette.cardBg) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("5-Band Equalizer & Bass Boost", style = MaterialTheme.typography.titleMedium, color = palette.ink, modifier = Modifier.weight(1f))
                if (eqBypassed) {
                    Surface(
                        color = palette.stickerButter,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.ink)
                    ) {
                        Text(
                            text = "EQ bypassed",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.stickerText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            if (eqBypassed) {
                Text(
                    text = "EQ bypassed for this stream so audio continues cleanly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedInk
                )
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EqPreset.entries.forEach { preset ->
                    val sel = settings.eqPreset == preset
                    Surface(
                        color = if (sel) palette.stickerSage else palette.sunkenBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(if (sel) 1.6.dp else 1.dp, palette.ink),
                        modifier = Modifier.height(48.dp).clickable { onSelectPreset(preset) }
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                            Text(preset.label, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.stickerText else palette.ink)
                        }
                    }
                }
            }
            bandLabels.forEachIndexed { idx, freq ->
                val db = settings.eqBandsDb.getOrElse(idx) { 0f }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(freq, style = MaterialTheme.typography.bodySmall, color = palette.ink, modifier = Modifier.width(48.dp))
                    Slider(
                        value = db,
                        onValueChange = { onSetBand(idx, it) },
                        valueRange = -12f..12f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = palette.terracotta, activeTrackColor = palette.terracotta)
                    )
                    Text("%+.0fdB".format(db), style = MaterialTheme.typography.bodySmall, color = palette.mutedInk, modifier = Modifier.width(46.dp), textAlign = TextAlign.End)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bass Boost", style = MaterialTheme.typography.bodyMedium, color = palette.ink, modifier = Modifier.width(86.dp))
                Slider(
                    value = settings.bassBoost.toFloat(),
                    onValueChange = { onSetBassBoost(it.toInt()) },
                    valueRange = 0f..1000f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = palette.terracotta, activeTrackColor = palette.terracotta)
                )
                Text("${settings.bassBoost / 10}%", style = MaterialTheme.typography.bodySmall, color = palette.mutedInk, modifier = Modifier.width(40.dp), textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun SpeedAndSleepCard(
    speed: Float,
    sleepOption: SleepTimerOption,
    sleepRemainingSec: Int?,
    onSetSpeed: (Float) -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit
) {
    val palette = ZineTheme.palette
    ZineCard(containerColor = palette.cardBg) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = palette.terracotta, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Speed & Pitch: %.2fx".format(speed), style = MaterialTheme.typography.titleMedium, color = palette.ink)
            }
            Slider(
                value = speed,
                onValueChange = onSetSpeed,
                valueRange = 0.5f..2.0f,
                colors = SliderDefaults.colors(thumbColor = palette.terracotta, activeTrackColor = palette.terracotta)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = palette.terracotta, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sleep Timer (15s gentle fade-out)", style = MaterialTheme.typography.titleMedium, color = palette.ink)
            }
            if (sleepRemainingSec != null) {
                Text(
                    "Fading out in %d:%02d".format(sleepRemainingSec / 60, sleepRemainingSec % 60),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.terracotta
                )
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SleepTimerOption.entries.forEach { opt ->
                    val sel = sleepOption == opt
                    Surface(
                        color = if (sel) palette.stickerLavender else palette.sunkenBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(if (sel) 1.6.dp else 1.dp, palette.ink),
                        modifier = Modifier.height(48.dp).clickable { onSetSleepTimer(opt) }
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text(opt.label, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.stickerText else palette.ink)
                        }
                    }
                }
            }
        }
    }
}
