package com.example

import com.example.data.model.AccentPalette
import com.example.data.model.BoardThemeMode
import com.example.data.model.DrawerSection
import com.example.data.model.MonographSelfDestructMode
import com.example.data.model.WorkspacePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun colorThemes_preserveExistingFourAndIncludeHaloBlue() {
        val palettes = AccentPalette.entries
        assertEquals(5, palettes.size)

        assertEquals("Pure Red", palettes[0].label)
        assertEquals("#FF0000", palettes[0].hexLabel)
        assertEquals(0xFFFF0000, palettes[0].primaryHex)

        assertEquals("Bright Sky Blue", palettes[1].label)
        assertEquals("#3DC2EC", palettes[1].hexLabel)
        assertEquals(0xFF3DC2EC, palettes[1].primaryHex)

        assertEquals("Electric Violet", palettes[2].label)
        assertEquals("#7900FF", palettes[2].hexLabel)
        assertEquals(0xFF7900FF, palettes[2].primaryHex)

        assertEquals("Coral Orange", palettes[3].label)
        assertEquals("#FF6F3C", palettes[3].hexLabel)
        assertEquals(0xFFFF6F3C, palettes[3].primaryHex)

        assertEquals("Halo Blue", palettes[4].label)
        assertEquals("#1D74FF", palettes[4].hexLabel)
        assertEquals(0xFF1D74FF, palettes[4].primaryHex)
    }

    @Test
    fun customWallpaper_preservesDarkModeFlag() {
        val prefs = WorkspacePreferences(
            themeMode = BoardThemeMode.CUSTOM_WALLPAPER,
            isDarkMode = true,
            pureBlackOled = true,
            customWallpaperPath = "/data/local/wallpaper.jpg"
        )
        assertTrue(prefs.isDarkMode)
        assertEquals(BoardThemeMode.CUSTOM_WALLPAPER, prefs.themeMode)

        val lightPrefs = prefs.copy(isDarkMode = false)
        assertFalse(lightPrefs.isDarkMode)
        assertEquals(BoardThemeMode.CUSTOM_WALLPAPER, lightPrefs.themeMode)
    }

    @Test
    fun drawerSections_andSelfDestructModes_areComplete() {
        assertEquals(
            listOf("Notes", "Favorites", "Reminders", "Monographs", "Archive", "Trash"),
            DrawerSection.entries.map { it.label }
        )
        assertEquals(
            MonographSelfDestructMode.AFTER_VIEW,
            MonographSelfDestructMode.fromName("AFTER_VIEW")
        )
        assertEquals(
            MonographSelfDestructMode.NONE,
            MonographSelfDestructMode.fromName(null)
        )
    }
}
