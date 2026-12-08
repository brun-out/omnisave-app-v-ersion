package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AccentPalette
import com.example.data.model.BoardThemeMode
import com.example.data.model.WorkspacePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.workspaceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "omnisave_workspace_prefs"
)

class WorkspacePreferencesStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val PURE_BLACK_OLED = booleanPreferencesKey("pure_black_oled")
        val PREFER_NATIVE_APPS = booleanPreferencesKey("prefer_native_apps")
        val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
        val AUTO_OCR_ENABLED = booleanPreferencesKey("auto_ocr_enabled")
        val AUTO_CATEGORIZE_ENABLED = booleanPreferencesKey("auto_categorize_enabled")
    }

    val preferencesFlow: Flow<WorkspacePreferences> = context.workspaceDataStore.data.map { prefs ->
        WorkspacePreferences(
            themeMode = BoardThemeMode.fromName(
                prefs[Keys.THEME_MODE] ?: BoardThemeMode.DAYLIGHT_CORK.name
            ),
            accentPalette = AccentPalette.fromName(
                prefs[Keys.ACCENT_PALETTE] ?: AccentPalette.TERRACOTTA_CRIMSON.name
            ),
            pureBlackOled = prefs[Keys.PURE_BLACK_OLED] ?: false,
            preferNativeApps = prefs[Keys.PREFER_NATIVE_APPS] ?: true,
            customWallpaperPath = prefs[Keys.CUSTOM_WALLPAPER_PATH],
            autoOcrEnabled = prefs[Keys.AUTO_OCR_ENABLED] ?: true,
            autoCategorizeEnabled = prefs[Keys.AUTO_CATEGORIZE_ENABLED] ?: true
        )
    }

    suspend fun setThemeMode(mode: BoardThemeMode) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.ACCENT_PALETTE] = palette.name
        }
    }

    suspend fun setCustomWallpaperPath(path: String?) {
        context.workspaceDataStore.edit { prefs ->
            if (path.isNullOrBlank()) {
                prefs.remove(Keys.CUSTOM_WALLPAPER_PATH)
            } else {
                prefs[Keys.CUSTOM_WALLPAPER_PATH] = path
                prefs[Keys.THEME_MODE] = BoardThemeMode.CUSTOM_WALLPAPER.name
            }
        }
    }

    suspend fun setPureBlackOled(enabled: Boolean) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.PURE_BLACK_OLED] = enabled
        }
    }

    suspend fun setPreferNativeApps(enabled: Boolean) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.PREFER_NATIVE_APPS] = enabled
        }
    }

    suspend fun setAutoOcrEnabled(enabled: Boolean) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.AUTO_OCR_ENABLED] = enabled
        }
    }

    suspend fun setAutoCategorizeEnabled(enabled: Boolean) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.AUTO_CATEGORIZE_ENABLED] = enabled
        }
    }
}
