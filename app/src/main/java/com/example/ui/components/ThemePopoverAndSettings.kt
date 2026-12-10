package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.PinVerifyOutcome
import com.example.data.model.AccentPalette
import com.example.data.model.AppLockAuthType
import com.example.data.model.BoardThemeMode
import com.example.data.model.WorkspacePreferences
import com.example.service.CloudAuthUser
import com.example.service.GoogleSignInButton
import com.example.service.signOutFromGoogle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: WorkspacePreferences,
    entryCount: Int,
    folderCount: Int,
    lockoutRemainingSeconds: Int,
    isExportingZip: Boolean,
    isImportingNotes: Boolean,
    cloudAuthUser: CloudAuthUser? = null,
    statusMessage: String?,
    onClearStatusMessage: () -> Unit,
    onPostStatusMessage: (String) -> Unit = {},
    onBack: () -> Unit,
    onSelectThemeMode: (BoardThemeMode) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onSelectAccentPalette: (AccentPalette) -> Unit,
    onSetPureBlackOled: (Boolean) -> Unit,
    onSetPreferNativeApps: (Boolean) -> Unit,
    onImportWallpaper: (Uri) -> Unit,
    onClearWallpaper: () -> Unit,
    onSetAutoOcr: (Boolean) -> Unit,
    onSaveAppLockCredential: (secret: String, authType: AppLockAuthType) -> Unit,
    onSetAppLockOnLaunch: (Boolean) -> Unit,
    onSetAppLockImmediate: (Boolean) -> Unit,
    onSetAppLockScreenCaptureBlocked: (Boolean) -> Unit,
    onSetAppLockCooldownEnabled: (Boolean) -> Unit,
    onRemoveAppLock: (String, (PinVerifyOutcome) -> Unit) -> Unit,
    onLockVaultNow: () -> Unit,
    onImportNotesUris: (List<Uri>) -> Unit,
    onExportZipToUri: (Uri) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val suppressPickerLock = LocalPickerLockSuppressor.current
    var showSetupAppLockDialog by remember { mutableStateOf(false) }
    var showRemoveAppLockDialog by remember { mutableStateOf(false) }
    val activeAccentColor = Color(preferences.accentPalette.primaryHex)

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

    val noteImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onImportNotesUris(uris)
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
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                    RoundedCornerShape(16.dp)
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OmniSaveLogoMark(size = 32.dp)
                        Column {
                            Text("Appearance & Theme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Warm Cream, Matte Dark, Pure OLED Mix, and classic board themes.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dark Mode", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "Works with Custom Wallpaper via dark glass layer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.isDarkMode,
                            onCheckedChange = onToggleDarkMode,
                            modifier = Modifier.testTag("settings_dark_mode_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pure OLED Black (#000000)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "True #000000 background for Pure OLED Dark & OLED Mix.",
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

                    // Consolidated Board Themes (all existing + Minimalist Warm Cream, Matte Dark, Pure OLED Mix)
                    Text("Board & Surface Theme", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        BoardThemeMode.entries.forEach { mode ->
                            val isSelected = preferences.themeMode == mode
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (mode == BoardThemeMode.CUSTOM_WALLPAPER && preferences.customWallpaperPath.isNullOrBlank()) {
                                        suppressPickerLock()
                                        wallpaperPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } else {
                                        onSelectThemeMode(mode)
                                    }
                                },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("board_theme_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                suppressPickerLock()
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

                    // Single consolidated inline Color Themes swatch bar (compact so App Lock appears right below)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Palette,
                                contentDescription = null,
                                tint = activeAccentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Color Themes",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("settings_color_themes_header")
                            )
                        }
                        Text(
                            text = "${preferences.accentPalette.label} (${preferences.accentPalette.hexLabel})",
                            style = MaterialTheme.typography.labelMedium,
                            color = activeAccentColor,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccentPalette.entries.forEach { palette ->
                            val picked = preferences.accentPalette == palette
                            val swatchColor = Color(palette.primaryHex)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (picked) 3.dp else 1.5.dp,
                                        color = if (picked) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.7f),
                                        shape = CircleShape
                                    )
                                    .clickable { onSelectAccentPalette(palette) }
                                    .testTag("color_theme_${palette.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (picked) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "${palette.label} selected",
                                        tint = Color(palette.onPrimaryHex),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Built-in App Lock & Password Section — placed immediately below Theme Changer
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                        RoundedCornerShape(16.dp)
                    )
                    .testTag("settings_app_lock_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("App Lock & Password", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (preferences.appLockEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surface
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (preferences.appLockEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = when {
                                    !preferences.appLockEnabled -> "OFF"
                                    preferences.appLockAuthType == AppLockAuthType.PASSWORD -> "ACTIVE • PASSWORD"
                                    else -> "ACTIVE • ${preferences.appLockPinLength}-DIGIT PIN"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (preferences.appLockEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = if (preferences.appLockEnabled) {
                            "Offline salted protection is active for OmniSave launch, app switching, and locked notes."
                        } else {
                            "Set a 4-digit PIN, 6-digit PIN, or custom password stored securely on your device."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showSetupAppLockDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_setup_applock_btn")
                        ) {
                            Text(if (preferences.appLockEnabled) "Change PIN / Password" else "Set PIN or Password")
                        }
                        if (preferences.appLockEnabled) {
                            OutlinedButton(
                                onClick = { showRemoveAppLockDialog = true },
                                modifier = Modifier.testTag("settings_disable_applock_btn")
                            ) {
                                Text("Disable")
                            }
                        }
                    }

                    if (preferences.appLockEnabled) {
                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Lock Immediately on App Exit", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Automatically re-lock as soon as you switch apps or turn off the screen.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.appLockImmediate,
                                onCheckedChange = onSetAppLockImmediate,
                                modifier = Modifier.testTag("settings_applock_immediate_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Require Lock on Launch", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Prompt for your ${preferences.appLockAuthType.label.lowercase()} whenever OmniSave starts.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.appLockOnLaunch,
                                onCheckedChange = onSetAppLockOnLaunch,
                                modifier = Modifier.testTag("settings_applock_launch_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Block Screenshots & Recents Preview", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Hide notes from system screenshots, screen recordings, and app-switcher thumbnails.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.appLockScreenCaptureBlocked,
                                onCheckedChange = onSetAppLockScreenCaptureBlocked,
                                modifier = Modifier.testTag("settings_screen_capture_block_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Failed-Attempt Retry Cooldown", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Enforce a 30s+ security cooldown after 5 consecutive wrong guesses.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.appLockCooldownEnabled,
                                onCheckedChange = onSetAppLockCooldownEnabled,
                                modifier = Modifier.testTag("settings_applock_cooldown_switch")
                            )
                        }

                        OutlinedButton(
                            onClick = onLockVaultNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_lock_vault_now_btn")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lock Vault Now")
                        }
                    }
                }
            }

            // Structured Note Import & Full ZIP Backup Section
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                    RoundedCornerShape(16.dp)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Export & Import Backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Bundle all $entryCount archive items, $folderCount folders, revision histories, UTF-8 Markdown exports, images, and PDFs into a single .zip file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            suppressPickerLock()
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
                            Text("Exporting ZIP Backup...")
                        } else {
                            Icon(Icons.Filled.Archive, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Export Full Backup (.zip)")
                        }
                    }

                    HorizontalDivider()

                    Text(
                        text = "Import structured .md (YAML frontmatter), .pdf, .txt, .docx / .doc, .json, or .zip archives preserving UTF-8 Bengali & English titles, tables, tags, and folders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            suppressPickerLock()
                            noteImportLauncher.launch(
                                arrayOf(
                                    "text/markdown",
                                    "text/plain",
                                    "application/pdf",
                                    "application/msword",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "application/json",
                                    "application/zip",
                                    "*/*"
                                )
                            )
                        },
                        enabled = !isImportingNotes,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_import_notes_btn")
                    ) {
                        if (isImportingNotes) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Importing Files...")
                        } else {
                            Icon(Icons.Filled.FileUpload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Import (.md, .pdf, .txt, .docx, .zip)")
                        }
                    }
                }
            }

            // Smart Link Redirection & OCR Section
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                    RoundedCornerShape(16.dp)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Links, OCR & Organization", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prefer Native Apps", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Deep-link YouTube, Pinterest, Facebook, Wikipedia, and supported URLs into native apps first, falling back smoothly to your browser.",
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

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Background OCR & Content Scan", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Extract searchable text from images, PDFs, and documents on-device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.autoOcrEnabled,
                            onCheckedChange = onSetAutoOcr
                        )
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                    RoundedCornerShape(16.dp)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Cloud Monograph Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (cloudAuthUser != null) {
                        Text(
                            text = buildString {
                                append("Signed in as ")
                                append(cloudAuthUser.displayName?.takeIf { it.isNotBlank() } ?: "Google Account")
                                if (!cloudAuthUser.email.isNullOrBlank()) {
                                    append(" (${cloudAuthUser.email})")
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Published Monographs are synced to Cloud Firestore under your account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                signOutFromGoogle(credentialManager, scope) {
                                    onPostStatusMessage("Signed out of Cloud Monograph account")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_google_sign_out_btn")
                        ) {
                            Text("Sign Out")
                        }
                    } else {
                        Text(
                            text = "Local notes stay private on your device. Connect Google to publish, update, or unpublish shareable cloud Monographs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GoogleSignInButton(
                            onAuthSuccess = {
                                onPostStatusMessage("Connected Google account for Monograph publishing")
                            },
                            onAuthError = { msg -> onPostStatusMessage(msg) },
                            onAuthCancelled = { onPostStatusMessage("Google Sign-In cancelled") },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "settings_google_sign_in_btn"
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSetupAppLockDialog) {
        ConfigureAppLockDialog(
            isUpdatingExisting = preferences.appLockEnabled,
            initialAuthType = preferences.appLockAuthType,
            initialPinLength = preferences.appLockPinLength,
            onDismiss = { showSetupAppLockDialog = false },
            onConfirmCredential = onSaveAppLockCredential
        )
    }

    if (showRemoveAppLockDialog) {
        RemoveAppLockDialog(
            authType = preferences.appLockAuthType,
            pinLength = preferences.appLockPinLength,
            lockoutRemainingSeconds = lockoutRemainingSeconds,
            cooldownEnabled = preferences.appLockCooldownEnabled,
            onDismiss = { showRemoveAppLockDialog = false },
            onVerifyAndRemove = onRemoveAppLock
        )
    }
}
