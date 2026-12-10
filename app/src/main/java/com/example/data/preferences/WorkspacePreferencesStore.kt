package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AccentPalette
import com.example.data.model.AppLockAuthType
import com.example.data.model.BoardThemeMode
import com.example.data.model.WorkspacePreferences
import com.example.service.DocumentFormatEngine
import com.example.service.SecurityLockHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.workspaceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "omnisave_workspace_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class WorkspacePreferencesStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val IS_DARK_MODE = booleanPreferencesKey("is_dark_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val PURE_BLACK_OLED = booleanPreferencesKey("pure_black_oled")
        val PREFER_NATIVE_APPS = booleanPreferencesKey("prefer_native_apps")
        val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
        val AUTO_OCR_ENABLED = booleanPreferencesKey("auto_ocr_enabled")
        val CUSTOM_TAGS = stringSetPreferencesKey("custom_tags")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_AUTH_TYPE = stringPreferencesKey("app_lock_auth_type")
        val APP_LOCK_PIN_LENGTH = intPreferencesKey("app_lock_pin_length")
        val APP_LOCK_ON_LAUNCH = booleanPreferencesKey("app_lock_on_launch")
        val APP_LOCK_IMMEDIATE = booleanPreferencesKey("app_lock_immediate")
        val APP_LOCK_SCREEN_CAPTURE_BLOCKED = booleanPreferencesKey("app_lock_screen_capture_blocked")
        val APP_LOCK_COOLDOWN_ENABLED = booleanPreferencesKey("app_lock_cooldown_enabled")
        val FAILED_PIN_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val APP_LOCKOUT_UNTIL_MS = longPreferencesKey("app_lockout_until_ms")
        val APP_LOCK_HASH = stringPreferencesKey("app_lock_hash")
        val APP_LOCK_SALT = stringPreferencesKey("app_lock_salt")
    }

    val preferencesFlow: Flow<WorkspacePreferences> = context.workspaceDataStore.data
        .catch { err ->
            if (err is IOException) {
                emit(emptyPreferences())
            } else {
                throw err
            }
        }
        .map { prefs ->
            val mode = BoardThemeMode.fromName(
                prefs[Keys.THEME_MODE] ?: BoardThemeMode.DAYLIGHT_CORK.name
            )
            val isExplicitDarkMode = mode == BoardThemeMode.HIGH_CONTRAST_DARK ||
                mode == BoardThemeMode.MATTE_DARK ||
                mode == BoardThemeMode.OLED_MIX
            val darkMode = prefs[Keys.IS_DARK_MODE] ?: isExplicitDarkMode
            val savedLen = prefs[Keys.APP_LOCK_PIN_LENGTH] ?: 4
            val resolvedAuthType = prefs[Keys.APP_LOCK_AUTH_TYPE]?.let { AppLockAuthType.fromName(it) }
                ?: if (savedLen == 6) AppLockAuthType.PIN_6 else AppLockAuthType.PIN_4
            WorkspacePreferences(
                themeMode = mode,
                isDarkMode = darkMode,
                accentPalette = AccentPalette.fromName(
                    prefs[Keys.ACCENT_PALETTE] ?: AccentPalette.PURE_RED.name
                ),
                pureBlackOled = prefs[Keys.PURE_BLACK_OLED] ?: true,
                preferNativeApps = prefs[Keys.PREFER_NATIVE_APPS] ?: true,
                customWallpaperPath = prefs[Keys.CUSTOM_WALLPAPER_PATH],
                autoOcrEnabled = prefs[Keys.AUTO_OCR_ENABLED] ?: true,
                customTags = prefs[Keys.CUSTOM_TAGS]
                    ?.map { DocumentFormatEngine.normalizeUtf8(it.trim().removePrefix("#").trim()) }
                    ?.filter { it.isNotBlank() }
                    ?.distinctBy { it.lowercase() }
                    ?.sorted()
                    ?: emptyList(),
                appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
                appLockAuthType = resolvedAuthType,
                appLockPinLength = if (resolvedAuthType == AppLockAuthType.PIN_6 || savedLen == 6) 6 else 4,
                appLockOnLaunch = prefs[Keys.APP_LOCK_ON_LAUNCH] ?: true,
                appLockImmediate = prefs[Keys.APP_LOCK_IMMEDIATE] ?: true,
                appLockScreenCaptureBlocked = prefs[Keys.APP_LOCK_SCREEN_CAPTURE_BLOCKED] ?: true,
                appLockCooldownEnabled = prefs[Keys.APP_LOCK_COOLDOWN_ENABLED] ?: true,
                failedPinAttempts = prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0,
                appLockoutUntilMs = prefs[Keys.APP_LOCKOUT_UNTIL_MS] ?: 0L,
                appLockHash = prefs[Keys.APP_LOCK_HASH],
                appLockSalt = prefs[Keys.APP_LOCK_SALT]
            )
        }

    suspend fun setThemeMode(mode: BoardThemeMode) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
            when (mode) {
                BoardThemeMode.HIGH_CONTRAST_DARK,
                BoardThemeMode.MATTE_DARK,
                BoardThemeMode.OLED_MIX -> prefs[Keys.IS_DARK_MODE] = true
                BoardThemeMode.DAYLIGHT_CORK,
                BoardThemeMode.TRANSPARENT,
                BoardThemeMode.WARM_CREAM -> prefs[Keys.IS_DARK_MODE] = false
                BoardThemeMode.CUSTOM_WALLPAPER -> Unit
            }
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.IS_DARK_MODE] = enabled
            val currentMode = BoardThemeMode.fromName(
                prefs[Keys.THEME_MODE] ?: BoardThemeMode.DAYLIGHT_CORK.name
            )
            if (currentMode != BoardThemeMode.CUSTOM_WALLPAPER) {
                if (enabled) {
                    if (currentMode !in listOf(
                            BoardThemeMode.HIGH_CONTRAST_DARK,
                            BoardThemeMode.MATTE_DARK,
                            BoardThemeMode.OLED_MIX
                        )
                    ) {
                        prefs[Keys.THEME_MODE] = BoardThemeMode.HIGH_CONTRAST_DARK.name
                    }
                } else {
                    if (currentMode !in listOf(
                            BoardThemeMode.DAYLIGHT_CORK,
                            BoardThemeMode.WARM_CREAM,
                            BoardThemeMode.TRANSPARENT
                        )
                    ) {
                        prefs[Keys.THEME_MODE] = BoardThemeMode.DAYLIGHT_CORK.name
                    }
                }
            }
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

    suspend fun addCustomTag(rawTag: String): String? {
        val normalized = DocumentFormatEngine.normalizeUtf8(
            rawTag.trim().removePrefix("#").replace(",", " ").trim()
        )
        if (normalized.isBlank()) return null
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_TAGS]?.toMutableSet() ?: mutableSetOf()
            if (current.none { it.equals(normalized, ignoreCase = true) }) {
                current.add(normalized)
                prefs[Keys.CUSTOM_TAGS] = current
            }
        }
        return normalized
    }

    suspend fun removeCustomTag(rawTag: String) {
        val target = DocumentFormatEngine.normalizeUtf8(
            rawTag.trim().removePrefix("#").trim()
        )
        if (target.isBlank()) return
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_TAGS]?.toMutableSet() ?: return@edit
            val updated = current.filterNot { it.equals(target, ignoreCase = true) }.toSet()
            prefs[Keys.CUSTOM_TAGS] = updated
        }
    }

    suspend fun setAppLockCredentials(
        hash: String,
        salt: String,
        pinLength: Int = 4,
        authType: AppLockAuthType = if (pinLength == 6) AppLockAuthType.PIN_6 else AppLockAuthType.PIN_4,
        lockOnLaunch: Boolean = true,
        immediateLock: Boolean = true
    ) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_HASH] = hash
            prefs[Keys.APP_LOCK_SALT] = salt
            prefs[Keys.APP_LOCK_AUTH_TYPE] = authType.name
            prefs[Keys.APP_LOCK_PIN_LENGTH] = if (authType == AppLockAuthType.PIN_6) 6 else 4
            prefs[Keys.APP_LOCK_ENABLED] = true
            prefs[Keys.APP_LOCK_ON_LAUNCH] = lockOnLaunch
            prefs[Keys.APP_LOCK_IMMEDIATE] = immediateLock
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
            prefs[Keys.APP_LOCKOUT_UNTIL_MS] = 0L
        }
    }

    suspend fun setAppLockOnLaunch(enabled: Boolean) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_ON_LAUNCH] = enabled
        }
    }

    suspend fun setAppLockImmediate(enabled: Boolean) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_IMMEDIATE] = enabled
        }
    }

    suspend fun setAppLockScreenCaptureBlocked(enabled: Boolean) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_SCREEN_CAPTURE_BLOCKED] = enabled
        }
    }

    suspend fun setAppLockCooldownEnabled(enabled: Boolean) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_COOLDOWN_ENABLED] = enabled
            if (!enabled) {
                prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
                prefs[Keys.APP_LOCKOUT_UNTIL_MS] = 0L
            }
        }
    }

    suspend fun recordFailedPinAttempt(
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Int, Long> {
        var newAttempts = 0
        var lockoutUntil = 0L
        context.workspaceDataStore.edit { prefs ->
            val cooldownEnabled = prefs[Keys.APP_LOCK_COOLDOWN_ENABLED] ?: true
            val current = prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0
            newAttempts = current + 1
            prefs[Keys.FAILED_PIN_ATTEMPTS] = newAttempts
            if (cooldownEnabled) {
                val durationMs = SecurityLockHelper.computeCooldownDurationMs(newAttempts)
                if (durationMs > 0L) {
                    lockoutUntil = nowMs + durationMs
                    prefs[Keys.APP_LOCKOUT_UNTIL_MS] = lockoutUntil
                }
            }
        }
        return newAttempts to lockoutUntil
    }

    suspend fun resetPinFailureState() {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
            prefs[Keys.APP_LOCKOUT_UNTIL_MS] = 0L
        }
    }

    suspend fun clearAppLock() {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_ENABLED] = false
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
            prefs[Keys.APP_LOCKOUT_UNTIL_MS] = 0L
            prefs.remove(Keys.APP_LOCK_AUTH_TYPE)
            prefs.remove(Keys.APP_LOCK_HASH)
            prefs.remove(Keys.APP_LOCK_SALT)
        }
    }
}
