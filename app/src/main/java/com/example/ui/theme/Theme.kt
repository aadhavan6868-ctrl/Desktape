package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ZinePalette(
    val isDark: Boolean,
    val paperBg: Color,
    val cardBg: Color,
    val sunkenBg: Color,
    val ink: Color,
    val mutedInk: Color,
    val terracotta: Color,
    val terracottaSoft: Color,
    val stickerSage: Color,
    val stickerButter: Color,
    val stickerRose: Color,
    val stickerMist: Color,
    val stickerLavender: Color,
    val stickerText: Color,
    val shadowInk: Color
)

val DayZinePalette = ZinePalette(
    isDark = false,
    paperBg = CreamPaper,
    cardBg = CreamCard,
    sunkenBg = CreamSunken,
    ink = CharcoalInk,
    mutedInk = CharcoalMuted,
    terracotta = Terracotta,
    terracottaSoft = TerracottaSoft,
    stickerSage = StickerSage,
    stickerButter = StickerButter,
    stickerRose = StickerRose,
    stickerMist = StickerMist,
    stickerLavender = StickerLavender,
    stickerText = CharcoalInk,
    shadowInk = CharcoalInk
)

val NightZinePalette = ZinePalette(
    isDark = true,
    paperBg = NightDesk,
    cardBg = NightCard,
    sunkenBg = NightSunken,
    ink = NightInk,
    mutedInk = NightMuted,
    terracotta = NightTerracotta,
    terracottaSoft = NightTerracottaSoft,
    stickerSage = NightStickerSage,
    stickerButter = NightStickerButter,
    stickerRose = NightStickerRose,
    stickerMist = NightStickerMist,
    stickerLavender = NightStickerLavender,
    stickerText = NightInk,
    shadowInk = Color(0xFF0E0C0B)
)

val LocalZinePalette = staticCompositionLocalOf { DayZinePalette }

private val LightColors = lightColorScheme(
    primary = Terracotta,
    onPrimary = CreamCard,
    primaryContainer = TerracottaSoft,
    onPrimaryContainer = CharcoalInk,
    secondary = StickerSage,
    onSecondary = CharcoalInk,
    secondaryContainer = StickerButter,
    onSecondaryContainer = CharcoalInk,
    tertiary = StickerMist,
    onTertiary = CharcoalInk,
    background = CreamPaper,
    onBackground = CharcoalInk,
    surface = CreamCard,
    onSurface = CharcoalInk,
    surfaceVariant = CreamSunken,
    onSurfaceVariant = CharcoalMuted,
    outline = CharcoalInk,
    outlineVariant = CharcoalMuted.copy(alpha = 0.3f)
)

private val DarkColors = darkColorScheme(
    primary = NightTerracotta,
    onPrimary = NightDesk,
    primaryContainer = NightTerracottaSoft,
    onPrimaryContainer = NightInk,
    secondary = NightStickerSage,
    onSecondary = NightInk,
    secondaryContainer = NightStickerButter,
    onSecondaryContainer = NightInk,
    tertiary = NightStickerMist,
    onTertiary = NightInk,
    background = NightDesk,
    onBackground = NightInk,
    surface = NightCard,
    onSurface = NightInk,
    surfaceVariant = NightSunken,
    onSurfaceVariant = NightMuted,
    outline = NightInk.copy(alpha = 0.65f),
    outlineVariant = NightMuted.copy(alpha = 0.3f)
)

val ZineShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ZineTapeTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) NightZinePalette else DayZinePalette
    val colorScheme = if (darkTheme) DarkColors else LightColors
    CompositionLocalProvider(LocalZinePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ZineTypography,
            shapes = ZineShapes,
            content = content
        )
    }
}

object ZineTheme {
    val palette: ZinePalette
        @Composable get() = LocalZinePalette.current
}
