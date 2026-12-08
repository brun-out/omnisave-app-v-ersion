package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccentPalette
import com.example.data.model.BoardThemeMode
import com.example.data.model.WorkspacePreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ThemePopoverDropdown(
    expanded: Boolean,
    preferences: WorkspacePreferences,
    onDismiss: () -> Unit,
    onSelectThemeMode: (BoardThemeMode) -> Unit,
    onSelectAccentPalette: (AccentPalette) -> Unit,
    onTogglePureBlackOled: (Boolean) -> Unit,
    onPickCustomWallpaper: () -> Unit,
    onClearCustomWallpaper: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(280.dp)
    ) {
        Text(
            text = "Pinboard Atmosphere",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        DropdownMenuItem(
            text = { Text("Daylight Corkboard") },
            leadingIcon = { Icon(Icons.Filled.LightMode, contentDescription = null) },
            trailingIcon = {
                if (preferences.themeMode == BoardThemeMode.DAYLIGHT_CORK) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                }
            },
            onClick = {
                onSelectThemeMode(BoardThemeMode.DAYLIGHT_CORK)
                onDismiss()
            }
        )
        DropdownMenuItem(
            text = { Text("High-Contrast Dark") },
            leadingIcon = { Icon(Icons.Filled.DarkMode, contentDescription = null) },
            trailingIcon = {
                if (preferences.themeMode == BoardThemeMode.HIGH_CONTRAST_DARK) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                }
            },
            onClick = {
                onSelectThemeMode(BoardThemeMode.HIGH_CONTRAST_DARK)
                onDismiss()
            }
        )
        DropdownMenuItem(
            text = { Text("Pure Black OLED (#000)") },
            trailingIcon = {
                Switch(
                    checked = preferences.pureBlackOled && preferences.themeMode == BoardThemeMode.HIGH_CONTRAST_DARK,
                    onCheckedChange = { checked ->
                        onTogglePureBlackOled(checked)
                    }
                )
            },
            onClick = {
                val next = !(preferences.pureBlackOled && preferences.themeMode == BoardThemeMode.HIGH_CONTRAST_DARK)
                onTogglePureBlackOled(next)
            }
        )
        DropdownMenuItem(
            text = { Text("Transparent Board") },
            leadingIcon = { Icon(Icons.Filled.GridOn, contentDescription = null) },
            trailingIcon = {
                if (preferences.themeMode == BoardThemeMode.TRANSPARENT) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                }
            },
            onClick = {
                onSelectThemeMode(BoardThemeMode.TRANSPARENT)
                onDismiss()
            }
        )
        DropdownMenuItem(
            text = { Text("Custom Wallpaper (+)") },
            leadingIcon = { Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null) },
            trailingIcon = {
                if (preferences.themeMode == BoardThemeMode.CUSTOM_WALLPAPER) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                }
            },
            onClick = {
                onDismiss()
                onPickCustomWallpaper()
            }
        )
        if (!preferences.customWallpaperPath.isNullOrBlank()) {
            DropdownMenuItem(
                text = { Text("Remove Custom Wallpaper") },
                leadingIcon = { Icon(Icons.Filled.Clear, contentDescription = null) },
                onClick = {
                    onClearCustomWallpaper()
                    onDismiss()
                }
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Text(
            text = "Mihon Color Theme (${preferences.accentPalette.label})",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AccentPalette.entries.forEach { palette ->
                val isSelected = preferences.accentPalette == palette
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(palette.primaryHex))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.White,
                            shape = CircleShape
                        )
                        .clickable { onSelectAccentPalette(palette) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = palette.label,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: WorkspacePreferences,
    entryCount: Int,
    folderCount: Int,
    isExportingZip: Boolean,
    statusMessage: String?,
    onClearStatusMessage: () -> Unit,
    onBack: () -> Unit,
    onSelectThemeMode: (BoardThemeMode) -> Unit,
    onSelectAccentPalette: (AccentPalette) -> Unit,
    onSetPureBlackOled: (Boolean) -> Unit,
    onSetPreferNativeApps: (Boolean) -> Unit,
    onImportWallpaper: (Uri) -> Unit,
    onClearWallpaper: () -> Unit,
    onSetAutoOcr: (Boolean) -> Unit,
    onSetAutoCategorize: (Boolean) -> Unit,
    onExportZipToUri: (Uri) -> Unit
) {
    BackHandler(onBack = onBack)

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMessage)
            onClearStatusMessage()
        }
    }

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportWallpaper(uri)
    }

    val zipCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onExportZipToUri(uri)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Workspace Settings") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to pinboard")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Theme & Pinboard Background Section
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Pinboard Background & Theme", style = MaterialTheme.typography.titleMedium)

                    BoardThemeMode.entries.forEach { mode ->
                        val isSelected = preferences.themeMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surface
                                )
                                .clickable {
                                    if (mode == BoardThemeMode.CUSTOM_WALLPAPER && preferences.customWallpaperPath.isNullOrBlank()) {
                                        wallpaperPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } else {
                                        onSelectThemeMode(mode)
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected theme",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                wallpaperPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_upload_wallpaper_btn")
                        ) {
                            Icon(Icons.Filled.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Upload Wallpaper (+)")
                        }
                        if (!preferences.customWallpaperPath.isNullOrBlank()) {
                            OutlinedButton(onClick = onClearWallpaper) {
                                Text("Clear")
                            }
                        }
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pure Black OLED Dark Mode", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "True #000000 canvas and crisp hairline borders inspired by Mihon.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.pureBlackOled,
                            onCheckedChange = onSetPureBlackOled,
                            modifier = Modifier.testTag("settings_oled_switch")
                        )
                    }

                    HorizontalDivider()
                    Text("Color Theme (Mihon Palettes & Accents)", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccentPalette.entries.forEach { palette ->
                            val picked = preferences.accentPalette == palette
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (picked) Color(palette.primaryHex).copy(alpha = 0.2f)
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .border(
                                        width = if (picked) 1.5.dp else 1.dp,
                                        color = if (picked) Color(palette.primaryHex) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        shape = CircleShape
                                    )
                                    .clickable { onSelectAccentPalette(palette) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(palette.primaryHex))
                                )
                                Text(
                                    text = palette.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // Smart Link Redirection Section
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Smart Link Redirection", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prefer Native Apps", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Deep-link YouTube, Pinterest, and supported URLs into native apps first, falling back to browser if unavailable.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.preferNativeApps,
                            onCheckedChange = onSetPreferNativeApps,
                            modifier = Modifier.testTag("settings_prefer_native_switch")
                        )
                    }
                }
            }

            // Automation & Smart Tagging Section
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("OCR & Organization", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Background OCR & Content Scan", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Extract searchable text and tags from images, PDFs, and Markdown files on-device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.autoOcrEnabled,
                            onCheckedChange = onSetAutoOcr
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Categorize Unfiled Items", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Assign matching folders automatically unless you manually select a folder.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.autoCategorizeEnabled,
                            onCheckedChange = onSetAutoCategorize
                        )
                    }
                }
            }

            // One-Click Full Data Backup (.zip) Section
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Full Data Backup (.zip)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Bundle all $entryCount archive items, $folderCount folders, revision histories, UTF-8 Markdown exports, images, and PDFs into a single portable .zip file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            zipCreateLauncher.launch("OmniSave_Backup_$stamp.zip")
                        },
                        enabled = !isExportingZip,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_full_zip_btn")
                    ) {
                        if (isExportingZip) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Bundling ZIP Archive...")
                        } else {
                            Icon(Icons.Filled.Archive, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("One-Click Full Data Backup (.zip)")
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
