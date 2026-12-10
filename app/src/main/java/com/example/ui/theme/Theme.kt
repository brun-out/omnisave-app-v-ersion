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
    val isDark = preferences.isDarkMode ||
        preferences.themeMode == BoardThemeMode.HIGH_CONTRAST_DARK ||
        preferences.themeMode == BoardThemeMode.MATTE_DARK ||
        preferences.themeMode == BoardThemeMode.OLED_MIX
    val isWallpaperActive = preferences.themeMode == BoardThemeMode.CUSTOM_WALLPAPER &&
        !preferences.customWallpaperPath.isNullOrBlank()
    val isWallpaperDarkGlass = isDark && isWallpaperActive
    val isMatteDark = isDark && preferences.themeMode == BoardThemeMode.MATTE_DARK && !isWallpaperDarkGlass
    val isOledMix = isDark && preferences.themeMode == BoardThemeMode.OLED_MIX && !isWallpaperDarkGlass
    val isWarmCream = !isDark && preferences.themeMode == BoardThemeMode.WARM_CREAM
    val isOled = isDark &&
        !isMatteDark &&
        !isWallpaperDarkGlass &&
        (isOledMix || preferences.pureBlackOled)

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
            onPrimaryContainer = if (isMatteDark) MatteDarkOnSurface else DarkOnSurface,
            secondary = accentSecondary,
            onSecondary = accentOnPrimary,
            secondaryContainer = when {
                isWallpaperDarkGlass -> WallpaperDarkGlass
                isMatteDark -> MatteDarkVariant
                isOledMix -> Color(0xFF1B1E26)
                isOled -> OledSurfaceVariant
                else -> DarkSlateVariant
            },
            onSecondaryContainer = if (isMatteDark) MatteDarkOnSurface else DarkOnSurface,
            background = when {
                isMatteDark -> MatteDarkBase
                isOled || isWallpaperDarkGlass -> OledPureBlack
                else -> DarkSlateBase
            },
            onBackground = if (isMatteDark) MatteDarkOnSurface else DarkOnSurface,
            surface = when {
                isWallpaperDarkGlass -> WallpaperDarkGlass
                isMatteDark -> MatteDarkSurface
                isOledMix -> Color(0xFF12141A)
                isOled -> OledPureBlack
                else -> DarkSlateSurface
            },
            onSurface = if (isMatteDark) MatteDarkOnSurface else DarkOnSurface,
            surfaceVariant = when {
                isWallpaperDarkGlass -> Color(0xCC121216)
                isMatteDark -> MatteDarkVariant
                isOledMix -> Color(0xFF1B1E26)
                isOled -> OledSurfaceVariant
                else -> DarkSlateVariant
            },
            onSurfaceVariant = if (isMatteDark) MatteDarkOnSurfaceVariant else Color(0xFFD0D6E0),
            outline = when {
                isWallpaperDarkGlass -> WallpaperDarkGlassBorder
                isMatteDark -> MatteDarkOutline
                isOledMix -> Color(0xFF2A2E3B)
                isOled -> OledOutline
                else -> DarkOutline
            }
        )
    } else if (isWarmCream) {
        lightColorScheme(
            primary = accentPrimary,
            onPrimary = accentOnPrimary,
            primaryContainer = accentPrimary.copy(alpha = 0.14f),
            onPrimaryContainer = WarmCreamOnSurface,
            secondary = accentSecondary,
            onSecondary = accentOnPrimary,
            secondaryContainer = WarmCreamVariant,
            onSecondaryContainer = WarmCreamOnSurface,
            background = WarmCreamBase,
            onBackground = WarmCreamOnSurface,
            surface = WarmCreamSurface,
            onSurface = WarmCreamOnSurface,
            surfaceVariant = WarmCreamVariant,
            onSurfaceVariant = WarmCreamOnSurfaceVariant,
            outline = WarmCreamOutline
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
            isMatteDark -> listOf(
                StickyMatteSand,
                StickyMatteSage,
                StickyMatteSlate,
                StickyMattePlum,
                StickyMatteClay,
                StickyMatteIndigo
            )
            isOledMix -> listOf(
                Color(0xFF171920),
                Color(0xFF151C1A),
                Color(0xFF151A24),
                Color(0xFF1E171D),
                Color(0xFF1B1815),
                Color(0xFF181724)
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
            cardTextPrimary = if (isMatteDark) MatteDarkOnSurface else Color(0xFFF5F7FA),
            cardTextSecondary = if (isMatteDark) MatteDarkOnSurfaceVariant else Color(0xFFD5DCE6),
            stickyColors = darkStickies,
            frostedCardAlpha = if (isWallpaperDarkGlass) 0.90f else 1f,
            surfaceGlassColor = when {
                isWallpaperDarkGlass -> WallpaperDarkGlass
                isMatteDark -> MatteDarkSurface.copy(alpha = 0.96f)
                isOledMix -> Color(0xFF101218)
                isOled -> Color(0xFF0E1015)
                else -> DarkSlateSurface.copy(alpha = 0.96f)
            },
            hairlineBorderColor = when {
                isWallpaperDarkGlass -> WallpaperDarkGlassBorder
                isMatteDark -> MatteDarkOutline
                isOledMix -> Color(0xFF2A2E3B)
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
            cardTextPrimary = if (isWarmCream) WarmCreamOnSurface else DaylightOnSurface,
            cardTextSecondary = if (isWarmCream) WarmCreamOnSurfaceVariant else Color(0xFF5A4E44),
            stickyColors = if (isWarmCream) {
                listOf(
                    StickyCreamButter,
                    StickyCreamSage,
                    StickyCreamSand,
                    StickyCreamRose,
                    StickyCreamMist,
                    StickyCreamOat
                )
            } else {
                listOf(
                    StickyButterLight,
                    StickyMintLight,
                    StickySkyLight,
                    StickyBlushLight,
                    StickyKraftLight,
                    StickyLavenderLight
                )
            },
            frostedCardAlpha = cardAlpha,
            surfaceGlassColor = when {
                isWarmCream -> WarmCreamSurface.copy(alpha = 0.96f)
                isWallpaperActive || preferences.themeMode == BoardThemeMode.TRANSPARENT ->
                    DaylightSurface.copy(alpha = 0.88f)
                else -> DaylightSurface.copy(alpha = 0.95f)
            },
            hairlineBorderColor = if (isWarmCream) WarmCreamOutline else DaylightOutline.copy(alpha = 0.65f)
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
