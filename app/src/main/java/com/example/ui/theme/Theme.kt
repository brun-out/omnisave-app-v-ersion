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
    val accentPalette: AccentPalette,
    val themeMode: BoardThemeMode,
    val threadColor: Color,
    val pushpinColor: Color,
    val starGold: Color,
    val cardTextPrimary: Color,
    val cardTextSecondary: Color,
    val stickyColors: List<Color>,
    val frostedCardAlpha: Float
)

val LocalOmniSaveBoardPalette = staticCompositionLocalOf {
    OmniSaveBoardPalette(
        isDark = false,
        isPureBlackOled = false,
        accentPalette = AccentPalette.TERRACOTTA_CRIMSON,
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
        frostedCardAlpha = 1f
    )
}

@Composable
fun OmniSaveTheme(
    preferences: WorkspacePreferences,
    content: @Composable () -> Unit
) {
    val isDark = preferences.themeMode == BoardThemeMode.HIGH_CONTRAST_DARK
    val isOled = isDark && preferences.pureBlackOled
    val palette = preferences.accentPalette
    val accentPrimary = Color(palette.primaryHex)
    val accentSecondary = Color(palette.secondaryHex)
    val threadBase = Color(palette.threadHex)

    val colorScheme = if (isDark) {
        when (palette) {
            AccentPalette.TOKYO_NIGHT -> darkColorScheme(
                primary = TokyoNightPrimary,
                onPrimary = TokyoNightBg,
                primaryContainer = TokyoNightPrimary.copy(alpha = 0.22f),
                onPrimaryContainer = TokyoNightOnSurface,
                secondary = TokyoNightSecondary,
                onSecondary = TokyoNightBg,
                secondaryContainer = if (isOled) OledSurfaceVariant else TokyoNightSurfaceVariant,
                onSecondaryContainer = TokyoNightOnSurface,
                background = if (isOled) OledPureBlack else TokyoNightBg,
                onBackground = TokyoNightOnSurface,
                surface = if (isOled) OledPureBlack else TokyoNightSurface,
                onSurface = TokyoNightOnSurface,
                surfaceVariant = if (isOled) OledSurfaceVariant else TokyoNightSurfaceVariant,
                onSurfaceVariant = TokyoNightSecondaryText,
                outline = if (isOled) OledOutline else TokyoNightOutline
            )
            AccentPalette.MONOCHROME -> darkColorScheme(
                primary = MonochromeFrost,
                onPrimary = MonochromeInk,
                primaryContainer = Color(0xFF333333),
                onPrimaryContainer = MonochromeFrost,
                secondary = Color(0xFFBDBDBD),
                onSecondary = MonochromeInk,
                secondaryContainer = if (isOled) OledSurfaceVariant else MonochromeDarkVariant,
                onSecondaryContainer = MonochromeFrost,
                background = if (isOled) OledPureBlack else MonochromeDarkBase,
                onBackground = MonochromeFrost,
                surface = if (isOled) OledPureBlack else MonochromeDarkSurface,
                onSurface = MonochromeFrost,
                surfaceVariant = if (isOled) OledSurfaceVariant else MonochromeDarkVariant,
                onSurfaceVariant = Color(0xFFB5B5B5),
                outline = if (isOled) OledOutline else Color(0xFF424242)
            )
            else -> darkColorScheme(
                primary = accentPrimary.copy(alpha = 0.94f),
                onPrimary = Color.White,
                primaryContainer = accentPrimary.copy(alpha = 0.25f),
                onPrimaryContainer = Color(0xFFFFDAD6),
                secondary = accentSecondary,
                onSecondary = Color.White,
                secondaryContainer = if (isOled) OledSurfaceVariant else DarkSlateVariant,
                onSecondaryContainer = DarkOnSurface,
                background = if (isOled) OledPureBlack else DarkSlateBase,
                onBackground = DarkOnSurface,
                surface = if (isOled) OledPureBlack else DarkSlateSurface,
                onSurface = DarkOnSurface,
                surfaceVariant = if (isOled) OledSurfaceVariant else DarkSlateVariant,
                onSurfaceVariant = Color(0xFFB8C2D1),
                outline = if (isOled) OledOutline else DarkOutline
            )
        }
    } else {
        when (palette) {
            AccentPalette.MONOCHROME -> lightColorScheme(
                primary = MonochromeInk,
                onPrimary = Color.White,
                primaryContainer = MonochromeLightVariant,
                onPrimaryContainer = MonochromeInk,
                secondary = Color(0xFF525252),
                onSecondary = Color.White,
                secondaryContainer = MonochromeLightVariant,
                onSecondaryContainer = MonochromeInk,
                background = MonochromeLightSurface,
                onBackground = MonochromeInk,
                surface = MonochromeLightSurface,
                onSurface = MonochromeInk,
                surfaceVariant = MonochromeLightVariant,
                onSurfaceVariant = Color(0xFF555555),
                outline = Color(0xFFC4C4C4)
            )
            AccentPalette.TOKYO_NIGHT -> lightColorScheme(
                primary = Color(0xFF3D59A1),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD9E2FF),
                onPrimaryContainer = Color(0xFF1A1B26),
                secondary = Color(0xFF7847BD),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFECE6FA),
                onSecondaryContainer = Color(0xFF1A1B26),
                background = DaylightSurface,
                onBackground = DaylightOnSurface,
                surface = DaylightSurface,
                onSurface = DaylightOnSurface,
                surfaceVariant = DaylightSurfaceVariant,
                onSurfaceVariant = Color(0xFF494D64),
                outline = DaylightOutline
            )
            else -> lightColorScheme(
                primary = accentPrimary,
                onPrimary = Color.White,
                primaryContainer = accentPrimary.copy(alpha = 0.14f),
                onPrimaryContainer = accentPrimary,
                secondary = accentSecondary,
                onSecondary = Color.White,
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
    }

    val boardPalette = if (isDark) {
        val darkStickies = when {
            isOled -> listOf(
                OledElevatedSurface,
                Color(0xFF101318),
                Color(0xFF0E1412),
                Color(0xFF161015),
                Color(0xFF14120D),
                Color(0xFF12101A)
            )
            palette == AccentPalette.MONOCHROME -> listOf(
                Color(0xFF1E1E1E),
                Color(0xFF242424),
                Color(0xFF1A1A1A),
                Color(0xFF282828),
                Color(0xFF202020),
                Color(0xFF262626)
            )
            palette == AccentPalette.TOKYO_NIGHT -> listOf(
                TokyoNightSurface,
                Color(0xFF1F2335),
                Color(0xFF222A3E),
                Color(0xFF29253B),
                Color(0xFF24283B),
                Color(0xFF272B42)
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
            accentPalette = palette,
            themeMode = preferences.themeMode,
            threadColor = if (palette == AccentPalette.TOKYO_NIGHT) Color(0xFFF7768E) else ThreadCrimsonBright,
            pushpinColor = if (palette == AccentPalette.TOKYO_NIGHT) Color(0xFFF7768E) else PushpinCrimson,
            starGold = if (palette == AccentPalette.MONOCHROME) MonochromeFrost else Color(0xFFFFCA28),
            cardTextPrimary = if (palette == AccentPalette.TOKYO_NIGHT) TokyoNightOnSurface else DarkOnSurface,
            cardTextSecondary = if (palette == AccentPalette.TOKYO_NIGHT) TokyoNightSecondaryText else Color(0xFFB8C2D1),
            stickyColors = darkStickies,
            frostedCardAlpha = 0.98f
        )
    } else {
        val alpha = when (preferences.themeMode) {
            BoardThemeMode.TRANSPARENT -> 0.84f
            BoardThemeMode.CUSTOM_WALLPAPER -> 0.92f
            else -> 1f
        }
        val lightStickies = if (palette == AccentPalette.MONOCHROME) {
            listOf(
                Color(0xFFFFFFFF),
                Color(0xFFF4F4F4),
                Color(0xFFEBEBEB),
                Color(0xFFF8F8F8),
                Color(0xFFEEEEEE),
                Color(0xFFF2F2F2)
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
        }
        OmniSaveBoardPalette(
            isDark = false,
            isPureBlackOled = false,
            accentPalette = palette,
            themeMode = preferences.themeMode,
            threadColor = threadBase,
            pushpinColor = if (palette == AccentPalette.MONOCHROME) MonochromeInk else PushpinCrimson,
            starGold = PushpinBrass,
            cardTextPrimary = DaylightOnSurface,
            cardTextSecondary = Color(0xFF5A4E44),
            stickyColors = lightStickies,
            frostedCardAlpha = alpha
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
