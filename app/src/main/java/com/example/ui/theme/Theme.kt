package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.model.AccentPalette
import com.example.data.model.BoardThemeMode
import com.example.data.model.WorkspacePreferences

@Immutable
data class OmniSaveBoardPalette(
    val isDark: Boolean,
    val isPureBlackOled: Boolean,
    val isWallpaperDarkGlass: Boolean,
    val accentPalette: AccentPalette,
    val themeMode: BoardThemeMode,
    val threadColor: Color,
    val pushpinColor: Color,
    val starGold: Color,
    val cardTextPrimary: Color,
    val cardTextSecondary: Color,
    val stickyColors: List<Color>,
    val frostedCardAlpha: Float,
    val surfaceGlassColor: Color,
    val hairlineBorderColor: Color
)

val LocalOmniSaveBoardPalette = staticCompositionLocalOf {
    OmniSaveBoardPalette(
        isDark = false,
        isPureBlackOled = false,
        isWallpaperDarkGlass = false,
        accentPalette = AccentPalette.PURE_RED,
        themeMode = BoardThemeMode.DAYLIGHT_CORK,
        threadColor = ThreadCrimson,
        pushpinColor = PushpinCrimson,
        starGold = PushpinBrass,
        cardTextPrimary = DaylightOnSurface,
        cardTextSecondary = Color(0xFF5A4E44),
        stickyColors = listOf(
            StickyButterLight,
            StickyMintLight,
            StickySkyLight,
            StickyBlushLight,
            StickyKraftLight,
            StickyLavenderLight
        ),
        frostedCardAlpha = 1f,
        surfaceGlassColor = DaylightSurface.copy(alpha = 0.94f),
        hairlineBorderColor = DaylightOutline.copy(alpha = 0.6f)
    )
}

@Composable
fun OmniSaveTheme(
    preferences: WorkspacePreferences,
    content: @Composable () -> Unit
) {
    // Decoupled dark mode ensures Custom Wallpaper preserves Dark Mode cleanly
    val isDark = preferences.isDarkMode || preferences.themeMode == BoardThemeMode.HIGH_CONTRAST_DARK
    val isWallpaperActive = preferences.themeMode == BoardThemeMode.CUSTOM_WALLPAPER &&
        !preferences.customWallpaperPath.isNullOrBlank()
    val isWallpaperDarkGlass = isDark && isWallpaperActive
    val isOled = isDark && preferences.pureBlackOled && !isWallpaperDarkGlass

    val palette = preferences.accentPalette
    val accentPrimary = Color(palette.primaryHex)
    val accentOnPrimary = Color(palette.onPrimaryHex)
    val accentSecondary = Color(palette.secondaryHex)
    val threadBase = Color(palette.threadHex)

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accentPrimary,
            onPrimary = accentOnPrimary,
            primaryContainer = accentPrimary.copy(alpha = 0.24f),
            onPrimaryContainer = DarkOnSurface,
            secondary = accentSecondary,
            onSecondary = accentOnPrimary,
            secondaryContainer = when {
                isWallpaperDarkGlass -> WallpaperDarkGlass
                isOled -> OledSurfaceVariant
                else -> DarkSlateVariant
            },
            onSecondaryContainer = DarkOnSurface,
            background = if (isOled || isWallpaperDarkGlass) OledPureBlack else DarkSlateBase,
            onBackground = DarkOnSurface,
            surface = when {
                isWallpaperDarkGlass -> WallpaperDarkGlass
                isOled -> OledPureBlack
                else -> DarkSlateSurface
            },
            onSurface = DarkOnSurface,
            surfaceVariant = when {
                isWallpaperDarkGlass -> Color(0xCC121216)
                isOled -> OledSurfaceVariant
                else -> DarkSlateVariant
            },
            onSurfaceVariant = Color(0xFFD0D6E0),
            outline = when {
                isWallpaperDarkGlass -> WallpaperDarkGlassBorder
                isOled -> OledOutline
                else -> DarkOutline
            }
        )
    } else {
        lightColorScheme(
            primary = accentPrimary,
            onPrimary = accentOnPrimary,
            primaryContainer = accentPrimary.copy(alpha = 0.14f),
            onPrimaryContainer = DaylightOnSurface,
            secondary = accentSecondary,
            onSecondary = accentOnPrimary,
            secondaryContainer = DaylightSurfaceVariant,
            onSecondaryContainer = DaylightOnSurface,
            background = DaylightSurface,
            onBackground = DaylightOnSurface,
            surface = DaylightSurface,
            onSurface = DaylightOnSurface,
            surfaceVariant = DaylightSurfaceVariant,
            onSurfaceVariant = Color(0xFF5A4E44),
            outline = DaylightOutline
        )
    }

    val boardPalette = if (isDark) {
        val darkStickies = when {
            isWallpaperDarkGlass -> listOf(
                Color(0xDE262012),
                Color(0xDE14261C),
                Color(0xDE142232),
                Color(0xDE29151E),
                Color(0xDE241D16),
                Color(0xDE1E182F)
            )
            isOled -> listOf(
                Color(0xFF201B0F),
                Color(0xFF122119),
                Color(0xFF121E2B),
                Color(0xFF24141C),
                Color(0xFF1F1914),
                Color(0xFF1B152A)
            )
            else -> listOf(
                StickyButterDark,
                StickyMintDark,
                StickySkyDark,
                StickyBlushDark,
                StickyKraftDark,
                StickyLavenderDark
            )
        }
        OmniSaveBoardPalette(
            isDark = true,
            isPureBlackOled = isOled,
            isWallpaperDarkGlass = isWallpaperDarkGlass,
            accentPalette = palette,
            themeMode = preferences.themeMode,
            threadColor = threadBase,
            pushpinColor = accentPrimary,
            starGold = Color(0xFFFFCA28),
            cardTextPrimary = Color(0xFFF5F7FA),
            cardTextSecondary = Color(0xFFD5DCE6),
            stickyColors = darkStickies,
            frostedCardAlpha = if (isWallpaperDarkGlass) 0.90f else 1f,
            surfaceGlassColor = when {
                isWallpaperDarkGlass -> WallpaperDarkGlass
                isOled -> Color(0xFF0E1015)
                else -> DarkSlateSurface.copy(alpha = 0.96f)
            },
            hairlineBorderColor = when {
                isWallpaperDarkGlass -> WallpaperDarkGlassBorder
                isOled -> OledOutline
                else -> Color(0xFF424C60)
            }
        )
    } else {
        val cardAlpha = when (preferences.themeMode) {
            BoardThemeMode.TRANSPARENT -> 0.86f
            BoardThemeMode.CUSTOM_WALLPAPER -> 0.92f
            else -> 1f
        }
        OmniSaveBoardPalette(
            isDark = false,
            isPureBlackOled = false,
            isWallpaperDarkGlass = false,
            accentPalette = palette,
            themeMode = preferences.themeMode,
            threadColor = threadBase,
            pushpinColor = accentPrimary,
            starGold = PushpinBrass,
            cardTextPrimary = DaylightOnSurface,
            cardTextSecondary = Color(0xFF5A4E44),
            stickyColors = listOf(
                StickyButterLight,
                StickyMintLight,
                StickySkyLight,
                StickyBlushLight,
                StickyKraftLight,
                StickyLavenderLight
            ),
            frostedCardAlpha = cardAlpha,
            surfaceGlassColor = DaylightSurface.copy(
                alpha = if (isWallpaperActive || preferences.themeMode == BoardThemeMode.TRANSPARENT) 0.88f else 0.95f
            ),
            hairlineBorderColor = DaylightOutline.copy(alpha = 0.65f)
        )
    }

    CompositionLocalProvider(LocalOmniSaveBoardPalette provides boardPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
