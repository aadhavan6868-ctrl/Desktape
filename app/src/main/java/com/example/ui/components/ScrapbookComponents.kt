package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AudioSourceType
import com.example.data.Track
import com.example.data.formatDurationMs
import com.example.ui.theme.KalamFamily
import com.example.ui.theme.ZineTheme
import java.io.File
import kotlin.random.Random

/**
 * Draws a subtle tactile textured cream/dark-sepia paper grain behind every screen.
 * Cached per layout size via drawWithCache to avoid per-frame allocations during scroll.
 */
fun Modifier.paperTextureBackground(baseColor: Color, grainColor: Color): Modifier = this.drawWithCache {
    val rng = Random(1337)
    val dotCount = 140
    val dots = Array(dotCount) {
        Triple(
            Offset(rng.nextFloat() * size.width, rng.nextFloat() * size.height),
            0.7f + rng.nextFloat() * 1.2f,
            0.03f + rng.nextFloat() * 0.04f
        )
    }
    val step = 88f
    val lines = mutableListOf<Float>()
    var yLine = step
    while (yLine < size.height) {
        lines.add(yLine)
        yLine += step
    }
    val lineColor = grainColor.copy(alpha = 0.03f)
    onDrawBehind {
        drawRect(baseColor)
        for (i in dots.indices) {
            val (center, r, alpha) = dots[i]
            drawCircle(color = grainColor.copy(alpha = alpha), radius = r, center = center)
        }
        for (i in lines.indices) {
            val y = lines[i]
            drawLine(color = lineColor, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1f)
        }
    }
}

/**
 * Tactile indie-zine card with crisp 1.5dp charcoal border and solid offset shadow.
 */
@Composable
fun ZineCard(
    modifier: Modifier = Modifier,
    containerColor: Color = ZineTheme.palette.cardBg,
    borderColor: Color = ZineTheme.palette.ink,
    shadowOffset: Dp = 3.dp,
    cornerRadius: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = ZineTheme.palette
    val shape = RoundedCornerShape(cornerRadius)
    Box(modifier = modifier) {
        // Offset solid charcoal ink shadow
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = shadowOffset, y = shadowOffset)
                .clip(shape)
                .background(palette.shadowInk.copy(alpha = if (palette.isDark) 0.55f else 0.9f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(containerColor)
                .border(BorderStroke(1.5.dp, borderColor), shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            content = content
        )
    }
}

/**
 * Signature perforated postage-stamp card with scalloped semicircular edges drawn on Canvas.
 */
@Composable
fun PerforatedStampCard(
    modifier: Modifier = Modifier,
    stampPaperColor: Color = ZineTheme.palette.cardBg,
    innerBgColor: Color = ZineTheme.palette.terracottaSoft,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = ZineTheme.palette
    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .drawWithCache {
                val toothR = 8.dp.toPx() * 0.72f
                val step = 22.dp.toPx()
                val w = size.width
                val h = size.height
                val shadowOff = 3.dp.toPx()
                val corner = CornerRadius(6.dp.toPx())
                val borderStroke = Stroke(width = 1.4.dp.toPx())
                val perfStroke = Stroke(width = 1.1.dp.toPx())
                val shadowColor = palette.shadowInk.copy(alpha = if (palette.isDark) 0.5f else 0.78f)
                val perfCenters = mutableListOf<Offset>()
                var x = step * 0.65f
                while (x < w - step * 0.4f) {
                    perfCenters.add(Offset(x, 0f))
                    perfCenters.add(Offset(x, h))
                    x += step
                }
                var y = step * 0.75f
                while (y < h - step * 0.4f) {
                    perfCenters.add(Offset(0f, y))
                    perfCenters.add(Offset(w, y))
                    y += step
                }
                onDrawBehind {
                    drawRoundRect(color = shadowColor, topLeft = Offset(shadowOff, shadowOff), size = Size(w, h), cornerRadius = corner)
                    drawRoundRect(color = stampPaperColor, topLeft = Offset.Zero, size = Size(w, h), cornerRadius = corner)
                    drawRoundRect(color = palette.ink, topLeft = Offset.Zero, size = Size(w, h), cornerRadius = corner, style = borderStroke)
                    for (i in perfCenters.indices) {
                        val c = perfCenters[i]
                        drawCircle(color = palette.paperBg, radius = toothR, center = c)
                        drawCircle(color = palette.ink, radius = toothR, center = c, style = perfStroke)
                    }
                }
            }
            .padding(14.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(innerBgColor)
                .border(BorderStroke(1.2.dp, palette.ink), RoundedCornerShape(10.dp))
                .padding(12.dp),
            content = content
        )
    }
}

/**
 * Tilted pastel zine sticker badge ("PLAY", "TRENDING", "NEW", "FAV").
 */
@Composable
fun TiltedStickerBadge(
    label: String,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    rotationDegrees: Float = -5f
) {
    val palette = ZineTheme.palette
    Surface(
        modifier = modifier.graphicsLayer { rotationZ = rotationDegrees },
        color = backgroundColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.3.dp, palette.ink),
        shadowElevation = 2.dp
    ) {
        Text(
            text = label.uppercase(),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            color = palette.stickerText,
            fontFamily = KalamFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
            maxLines = 1
        )
    }
}

/**
 * Gently bouncing animated equalizer bars for the currently active track.
 */
@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    color: Color = ZineTheme.palette.terracotta,
    modifier: Modifier = Modifier
) {
    val levels = if (isPlaying) {
        val infinite = rememberInfiniteTransition(label = "eq_bars")
        val b1 by infinite.animateFloat(
            initialValue = 0.25f, targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
            label = "b1"
        )
        val b2 by infinite.animateFloat(
            initialValue = 0.9f, targetValue = 0.2f,
            animationSpec = infiniteRepeatable(tween(530, easing = LinearEasing), RepeatMode.Reverse),
            label = "b2"
        )
        val b3 by infinite.animateFloat(
            initialValue = 0.4f, targetValue = 0.95f,
            animationSpec = infiniteRepeatable(tween(370, easing = LinearEasing), RepeatMode.Reverse),
            label = "b3"
        )
        listOf(b1, b2, b3)
    } else {
        listOf(0.28f, 0.45f, 0.28f)
    }
    Row(
        modifier = modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        levels.forEach { lvl ->
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(15.dp)
                    .graphicsLayer {
                        scaleY = lvl.coerceIn(0.15f, 1f)
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

fun artworkResIdForKey(key: String): Int = when (key) {
    "rainy_window" -> R.drawable.img_cover_rainy_window_1798120178433
    "golden_meadow" -> R.drawable.img_cover_golden_meadow_1798120180182
    "vinyl_desk" -> R.drawable.img_cover_vinyl_desk_1798120179328
    else -> R.drawable.img_cover_midnight_tea_1798120177145
}

@Composable
fun CoverArtwork(
    track: Track,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(12.dp)
) {
    val palette = ZineTheme.palette
    val fallbackRes = artworkResIdForKey(track.artworkResKey)
    val model: Any = when {
        !track.artworkUri.isNullOrBlank() && File(track.artworkUri).exists() -> File(track.artworkUri)
        !track.artworkUri.isNullOrBlank() && track.artworkUri.startsWith("http") -> track.artworkUri
        else -> fallbackRes
    }
    val previewPainter = if (LocalInspectionMode.current) painterResource(fallbackRes) else null

    AsyncImage(
        model = model,
        contentDescription = "${track.title} album art",
        placeholder = previewPainter,
        error = painterResource(fallbackRes),
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(shape)
            .border(BorderStroke(1.3.dp, palette.ink), shape)
    )
}

/**
 * Reusable bouncy Play/Pause circular sticker button with tactile feedback.
 */
@Composable
fun BouncyPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = ZineTheme.palette.terracotta,
    iconColor: Color = Color(0xFFFFFDF9),
    size: Dp = 52.dp
) {
    val palette = ZineTheme.palette
    val scale by animateFloatAsState(
        targetValue = if (isPlaying) 1.05f else 1.0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
        label = "play_bounce"
    )
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(containerColor)
            .border(BorderStroke(1.5.dp, palette.ink), CircleShape)
            .clickable(onClick = onClick)
            .testTag("play_pause_button"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = iconColor,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}

@Composable
fun TrackRowCard(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = ZineTheme.palette
    val cardBg = if (isCurrent) {
        track.accentColor.copy(alpha = if (palette.isDark) 0.20f else 0.14f)
    } else {
        palette.cardBg
    }

    // Lightweight single-surface bordered card (no duplicate shadow Box per LazyColumn item)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay),
        color = cardBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isCurrent) 1.6.dp else 1.1.dp,
            color = if (isCurrent) palette.ink else palette.ink.copy(alpha = 0.28f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    CoverArtwork(
                        track = track,
                        modifier = Modifier.size(50.dp),
                        shape = RoundedCornerShape(10.dp)
                    )
                    if (isCurrent) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.ink.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedEqualizerBars(isPlaying = isPlaying, color = Color(0xFFFFFDF9))
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (track.durationMs > 0L) {
                            Text(
                                text = " • ${formatDurationMs(track.durationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedInk
                            )
                        }
                        if (track.isOfflineAvailable && track.sourceType != AudioSourceType.DEMO) {
                            Spacer(Modifier.width(5.dp))
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Downloaded",
                                tint = palette.terracotta,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                if (!track.isOfflineAvailable && track.sourceType != AudioSourceType.SPOTIFY_REF) {
                    IconButton(
                        onClick = onDownload,
                        modifier = Modifier.testTag("download_track_${track.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download for offline",
                            tint = palette.terracotta,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onOpenMenu,
                    modifier = Modifier.testTag("track_menu_${track.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Track options",
                        tint = palette.ink.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            val dlProgress = track.downloadProgress
            if (dlProgress != null) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { dlProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = palette.terracotta,
                    trackColor = palette.sunkenBg
                )
            }
        }
    }
}

/**
 * Hand-drawn dashed separator tape line.
 */
@Composable
fun ZineWashiDivider(modifier: Modifier = Modifier) {
    val ink = ZineTheme.palette.ink.copy(alpha = 0.25f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .drawWithCache {
                val dash = 12f
                val gap = 8f
                val y = size.height / 2f
                val segments = ArrayList<Pair<Float, Float>>()
                var x = 0f
                while (x < size.width) {
                    segments.add(x to (x + dash).coerceAtMost(size.width))
                    x += dash + gap
                }
                onDrawBehind {
                    for (i in segments.indices) {
                        val seg = segments[i]
                        drawLine(
                            color = ink,
                            start = Offset(seg.first, y),
                            end = Offset(seg.second, y),
                            strokeWidth = 2f
                        )
                    }
                }
            }
    )
}
