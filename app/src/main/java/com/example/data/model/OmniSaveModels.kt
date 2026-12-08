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
    HIGH_CONTRAST_DARK("High-Contrast Dark"),
    TRANSPARENT("Transparent"),
    CUSTOM_WALLPAPER("Custom Wallpaper");

    companion object {
        fun fromName(name: String): BoardThemeMode =
            entries.firstOrNull { it.name == name } ?: DAYLIGHT_CORK
    }
}

enum class AccentPalette(
    val label: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val threadHex: Long
) {
    TERRACOTTA_CRIMSON("Crimson Thread", 0xFFC62828, 0xFFE65100, 0xFFD32F2F),
    COBALT_INK("Cobalt Studio", 0xFF1565C0, 0xFF00838F, 0xFFD32F2F),
    FOREST_SAGE("Forest Archive", 0xFF2E7D32, 0xFF558B2F, 0xFFC62828),
    AMBER_OCHRE("Amber Ochre", 0xFFBF360C, 0xFFF9A825, 0xFFC62828),
    PLUM_BERRY("Plum Ink", 0xFF6A1B9A, 0xFFAD1457, 0xFFE53935),
    MONOCHROME("Monochrome", 0xFF212121, 0xFF616161, 0xFFE53935),
    TOKYO_NIGHT("Tokyo Night", 0xFF7AA2F7, 0xFFBB9AF7, 0xFFF7768E);

    companion object {
        fun fromName(name: String): AccentPalette =
            entries.firstOrNull { it.name == name } ?: TERRACOTTA_CRIMSON
    }
}

data class WorkspacePreferences(
    val themeMode: BoardThemeMode = BoardThemeMode.DAYLIGHT_CORK,
    val accentPalette: AccentPalette = AccentPalette.TERRACOTTA_CRIMSON,
    val pureBlackOled: Boolean = false,
    val preferNativeApps: Boolean = true,
    val customWallpaperPath: String? = null,
    val autoOcrEnabled: Boolean = true,
    val autoCategorizeEnabled: Boolean = true
)

data class OgMetadata(
    val title: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val faviconUrl: String? = null
)
