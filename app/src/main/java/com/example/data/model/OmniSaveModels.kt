package com.example.data.model

enum class EntryType(
    val displayLabel: String,
    val shortBadge: String
) {
    NOTE("Sticky Note", "NOTE"),
    AI_CHAT("AI Chat", "AI CHAT"),
    PROMPT("Prompt", "PROMPT"),
    LINK("Web Link", "LINK"),
    IMAGE("Image", "IMAGE"),
    PDF("PDF", "PDF"),
    MARKDOWN("Markdown", "MD"),
    DOCUMENT("Document", "DOC");

    companion object {
        fun fromName(name: String): EntryType =
            entries.firstOrNull { it.name == name } ?: NOTE
    }
}

enum class BoardThemeMode(val label: String) {
    DAYLIGHT_CORK("Daylight Corkboard"),
    HIGH_CONTRAST_DARK("Pure OLED Dark"),
    TRANSPARENT("Transparent"),
    CUSTOM_WALLPAPER("Custom Wallpaper"),
    WARM_CREAM("Minimalist Warm Cream"),
    MATTE_DARK("Matte Dark"),
    OLED_MIX("Pure OLED Mix");

    companion object {
        fun fromName(name: String): BoardThemeMode =
            entries.firstOrNull { it.name == name } ?: DAYLIGHT_CORK
    }
}

enum class AccentPalette(
    val label: String,
    val hexLabel: String,
    val description: String,
    val primaryHex: Long,
    val onPrimaryHex: Long,
    val secondaryHex: Long,
    val threadHex: Long
) {
    PURE_RED(
        label = "Pure Red",
        hexLabel = "#FF0000",
        description = "Maximum red intensity, high energy, bold, and attention-grabbing.",
        primaryHex = 0xFFFF0000,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFFFF4D4D,
        threadHex = 0xFFFF0000
    ),
    BRIGHT_SKY_BLUE(
        label = "Bright Sky Blue",
        hexLabel = "#3DC2EC",
        description = "Fresh, high-saturation cyan-blue; modern, clean, and energetic.",
        primaryHex = 0xFF3DC2EC,
        onPrimaryHex = 0xFF041C24,
        secondaryHex = 0xFF7AD7F4,
        threadHex = 0xFFFF3B30
    ),
    ELECTRIC_VIOLET(
        label = "Electric Violet",
        hexLabel = "#7900FF",
        description = "Deep, neon-leaning blue-violet; vibrant and futuristic.",
        primaryHex = 0xFF7900FF,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFFA454FF,
        threadHex = 0xFFFF2E63
    ),
    CORAL_ORANGE(
        label = "Coral Orange",
        hexLabel = "#FF6F3C",
        description = "Warm, punchy red-orange sitting between bright orange and coral.",
        primaryHex = 0xFFFF6F3C,
        onPrimaryHex = 0xFF1F0900,
        secondaryHex = 0xFFFF9873,
        threadHex = 0xFFFF3B30
    ),
    HALO_BLUE(
        label = "Halo Blue",
        hexLabel = "#1D74FF",
        description = "Luminous electric halo blue with crisp high-contrast clarity.",
        primaryHex = 0xFF1D74FF,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFF66A3FF,
        threadHex = 0xFF1D74FF
    ),
    WARM_ESPRESSO(
        label = "Warm Espresso",
        hexLabel = "#6B4E3D",
        description = "Earthy roasted espresso brown tailored for Warm Cream and Matte Dark.",
        primaryHex = 0xFF6B4E3D,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFF9C7A65,
        threadHex = 0xFFB85C38
    ),
    TERRACOTTA_SAND(
        label = "Terracotta Sand",
        hexLabel = "#C86D51",
        description = "Minimalist clay terracotta accent with warm editorial balance.",
        primaryHex = 0xFFC86D51,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFFE29D87,
        threadHex = 0xFFC86D51
    ),
    SAGE_OLIVE(
        label = "Sage Olive",
        hexLabel = "#5D7A5E",
        description = "Calm botanical sage green for distraction-free reading and boards.",
        primaryHex = 0xFF5D7A5E,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFF8AA88B,
        threadHex = 0xFF5D7A5E
    );

    companion object {
        fun fromName(name: String): AccentPalette =
            entries.firstOrNull { it.name == name } ?: PURE_RED
    }
}

enum class DrawerSection(val label: String) {
    NOTES("Notes"),
    FAVORITES("Favorites"),
    REMINDERS("Reminders"),
    MONOGRAPHS("Monographs"),
    ARCHIVE("Archive"),
    TRASH("Trash")
}

enum class MonographSelfDestructMode(val label: String) {
    NONE("Keep Published"),
    AFTER_VIEW("Expire after 1st view"),
    ONE_HOUR("Expire in 1 hour"),
    TWENTY_FOUR_HOURS("Expire in 24 hours"),
    SEVEN_DAYS("Expire in 7 days");

    companion object {
        fun fromName(name: String?): MonographSelfDestructMode =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

enum class AppLockAuthType(val label: String) {
    PIN_4("4-Digit PIN"),
    PIN_6("6-Digit PIN"),
    PASSWORD("Custom Password");

    companion object {
        fun fromName(name: String?): AppLockAuthType =
            entries.firstOrNull { it.name == name } ?: PIN_4
    }
}

data class WorkspacePreferences(
    val themeMode: BoardThemeMode = BoardThemeMode.DAYLIGHT_CORK,
    val isDarkMode: Boolean = false,
    val accentPalette: AccentPalette = AccentPalette.PURE_RED,
    val pureBlackOled: Boolean = true,
    val preferNativeApps: Boolean = true,
    val customWallpaperPath: String? = null,
    val autoOcrEnabled: Boolean = true,
    val customTags: List<String> = emptyList(),
    val appLockEnabled: Boolean = false,
    val appLockAuthType: AppLockAuthType = AppLockAuthType.PIN_4,
    val appLockPinLength: Int = 4,
    val appLockOnLaunch: Boolean = true,
    val appLockImmediate: Boolean = true,
    val appLockScreenCaptureBlocked: Boolean = true,
    val appLockCooldownEnabled: Boolean = true,
    val failedPinAttempts: Int = 0,
    val appLockoutUntilMs: Long = 0L,
    val appLockHash: String? = null,
    val appLockSalt: String? = null
)

data class OgMetadata(
    val title: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val faviconUrl: String? = null
)
