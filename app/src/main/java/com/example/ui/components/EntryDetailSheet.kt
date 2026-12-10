package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.ArchiveEntryEntity
import com.example.data.local.EntryRevisionEntity
import com.example.data.local.FolderEntity
import com.example.data.model.EntryType
import com.example.data.model.MonographSelfDestructMode
import com.example.service.DocumentFormatEngine
import com.example.service.ExportDocumentFormat
import com.example.service.FileVaultManager
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOmniSaveBoardPalette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MarkdownEditorMode(val label: String) {
    EDIT("Edit"),
    PREVIEW("Preview"),
    SPLIT("Split")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryDetailDialog(
    entry: ArchiveEntryEntity,
    folders: List<FolderEntity>,
    revisionsFlow: Flow<List<EntryRevisionEntity>>,
    fileVaultManager: FileVaultManager,
    statusMessage: String?,
    onClearStatusMessage: () -> Unit,
    onClose: () -> Unit,
    onSaveEdit: (title: String, content: String, tags: List<String>, folderId: Long?) -> Unit,
    onRestoreRevision: (EntryRevisionEntity) -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleLock: () -> Unit,
    onSetReminder: (Long?) -> Unit,
    onPublishMonograph: (passwordEnabled: Boolean, password: String, selfDestructMode: MonographSelfDestructMode) -> Unit,
    onUpdateMonograph: (title: String, content: String, tags: List<String>, folderId: Long?) -> Unit,
    onUnpublishMonograph: () -> Unit,
    onPreviewMonograph: () -> Unit,
    onToggleArchive: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRestoreFromTrash: () -> Unit,
    onDeleteForever: () -> Unit,
    onOpenUrlInNewWindow: (String) -> Unit,
    onRefreshLinkPreview: () -> Unit,
    onMessage: (String) -> Unit,
    isPublishingMonograph: Boolean = false
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val suppressPickerLock = LocalPickerLockSuppressor.current
    val scope = rememberCoroutineScope()
    val palette = LocalOmniSaveBoardPalette.current
    val entryType = EntryType.fromName(entry.type)
    val revisions by revisionsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMessage)
            onClearStatusMessage()
        }
    }

    var editableTitle by remember(entry.id) { mutableStateOf(entry.title) }
    var editableContent by remember(entry.id) { mutableStateOf(entry.content) }
    var editableTags by remember(entry.id) { mutableStateOf(entry.tagsCsv) }
    var editableFolderId by remember(entry.id) { mutableStateOf(entry.folderId) }
    var folderMenuExpanded by remember { mutableStateOf(false) }

    var editorMode by remember(entry.id) {
        mutableStateOf(
            if (entryType == EntryType.MARKDOWN || editableContent.contains("| ---")) {
                MarkdownEditorMode.SPLIT
            } else {
                MarkdownEditorMode.EDIT
            }
        )
    }
    var showInsertTableDialog by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var pendingExportFormat by remember { mutableStateOf(ExportDocumentFormat.MARKDOWN) }

    var previewRevision by remember { mutableStateOf<EntryRevisionEntity?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var showMonographConfig by remember { mutableStateOf(false) }
    var showReminderPicker by remember { mutableStateOf(false) }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            val tags = editableTags.split(",").map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }
            scope.launch {
                val res = DocumentFormatEngine.exportEntryToUri(
                    context = context,
                    entry = entry,
                    currentTitle = editableTitle,
                    currentContent = editableContent,
                    currentTags = tags,
                    format = pendingExportFormat,
                    destinationUri = uri
                )
                res.onSuccess { label -> onMessage("Exported as $label") }
                    .onFailure { err -> onMessage("Export failed: ${err.message ?: "Error"}") }
            }
        }
    }

    val pdfPages by produceState<List<Bitmap>>(initialValue = emptyList(), entry.localFilePath, entry.type) {
        if (entryType == EntryType.PDF && !entry.localFilePath.isNullOrBlank()) {
            value = fileVaultManager.renderPdfPages(entry.localFilePath, maxPages = 4)
        }
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { scaffoldPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top bar with Back on left + Compact Copy & Share corner toolbar on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("detail_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to pinboard")
                    }
                    Text(
                        text = entryType.displayLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Compact corner toolbar: Lock, Star, Pin, Copy, Share
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleLock,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("detail_lock_btn")
                        ) {
                            Icon(
                                imageVector = if (entry.isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                contentDescription = if (entry.isLocked) "Unlock note" else "Lock note",
                                tint = if (entry.isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleStar,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("detail_star_btn")
                        ) {
                            Icon(
                                imageVector = if (entry.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Toggle Star",
                                tint = if (entry.isStarred) palette.starGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("detail_pin_btn")
                        ) {
                            Icon(
                                imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = "Toggle Pin",
                                tint = if (entry.isPinned) palette.pushpinColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val textToCopy = buildString {
                                    if (editableTitle.isNotBlank()) appendLine(editableTitle)
                                    if (!entry.url.isNullOrBlank()) appendLine(entry.url)
                                    if (editableContent.isNotBlank()) appendLine(editableContent)
                                    if (editableContent.isBlank() && entry.ocrExtractedText.isNotBlank()) {
                                        appendLine(entry.ocrExtractedText)
                                    }
                                }.trim()
                                copyToClipboard(context, "OmniSave", textToCopy)
                                onMessage("Copied to clipboard")
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("detail_copy_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy entry text",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showExportMenu = true },
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("detail_export_menu_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FileDownload,
                                    contentDescription = "Export note (MD, PDF, TXT, DOCX)",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false }
                            ) {
                                ExportDocumentFormat.entries.forEach { format ->
                                    DropdownMenuItem(
                                        text = { Text("Export ${format.label}") },
                                        onClick = {
                                            pendingExportFormat = format
                                            showExportMenu = false
                                            val safeName = editableTitle
                                                .ifBlank { "omnisave_note" }
                                                .replace(Regex("[^\\p{L}\\p{M}\\p{N}._-]"), "_")
                                                .take(40)
                                            suppressPickerLock()
                                            exportDocumentLauncher.launch("$safeName.${format.extension}")
                                        }
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                shareArchiveEntry(
                                    context = context,
                                    entry = entry,
                                    currentTitle = editableTitle,
                                    currentContent = editableContent,
                                    fileVaultManager = fileVaultManager,
                                    onError = onMessage
                                )
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("detail_share_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share entry",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Monograph Publishing Panel (Pre-Publish Trigger OR Post-Publish Controls)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (!entry.monographUrl.isNullOrBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            RoundedCornerShape(14.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (!entry.monographUrl.isNullOrBlank()) "Published Monograph" else "Monograph Publishing",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (!entry.monographUrl.isNullOrBlank()) {
                                IconButton(
                                    onClick = { showMonographConfig = true },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = "Monograph settings", modifier = Modifier.size(17.dp))
                                }
                            }
                        }

                        if (isPublishingMonograph) {
                            androidx.compose.material3.LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("monograph_sync_progress")
                            )
                        }

                        val publishedUrl = entry.monographUrl
                        if (publishedUrl.isNullOrBlank()) {
                            Text(
                                text = "Publish this entry as a clean shareable Monograph with optional password protection and self-destruct rules.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { showMonographConfig = true },
                                enabled = !isPublishingMonograph,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_publish_monograph_btn")
                            ) {
                                Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isPublishingMonograph) "Publishing..." else "Publish as Monograph")
                            }
                        } else {
                            Text(
                                text = publishedUrl,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("monograph_published_url_text")
                            )
                            val mode = MonographSelfDestructMode.fromName(entry.monographSelfDestructMode)
                            val badges = buildList {
                                if (!entry.monographPasswordHash.isNullOrBlank()) add("Password Protected")
                                if (mode != MonographSelfDestructMode.NONE) add(mode.label)
                            }
                            if (badges.isNotEmpty()) {
                                Text(
                                    text = badges.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        copyToClipboard(context, "Monograph URL", publishedUrl)
                                        onMessage("Monograph link copied")
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("monograph_copy_link_btn")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy Link", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, editableTitle)
                                            putExtra(Intent.EXTRA_TEXT, "$editableTitle\n$publishedUrl")
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(shareIntent, "Share Monograph"))
                                        }.onFailure {
                                            onMessage("No share app available")
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("monograph_share_btn")
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val tags = editableTags.split(",").map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }
                                        onUpdateMonograph(editableTitle, editableContent, tags, editableFolderId)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("monograph_update_btn")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Update", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = onPreviewMonograph,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("monograph_preview_btn")
                                ) {
                                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Preview", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = onUnpublishMonograph,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("monograph_unpublish_btn")
                                ) {
                                    Icon(Icons.Filled.LinkOff, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Unpublish", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                // Media / Link Preview Block
                if (entryType == EntryType.IMAGE && !entry.localFilePath.isNullOrBlank() && File(entry.localFilePath).exists()) {
                    AsyncImage(
                        model = File(entry.localFilePath),
                        contentDescription = entry.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit
                    )
                }

                if (entryType == EntryType.PDF && pdfPages.isNotEmpty()) {
                    Text("PDF Pages Preview", style = MaterialTheme.typography.labelMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pdfPages.forEachIndexed { idx, bmp ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "PDF Page ${idx + 1}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(260.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }

                if (entryType == EntryType.LINK && !entry.url.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!entry.ogImageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = entry.ogImageUrl,
                                    contentDescription = entry.ogTitle ?: entry.title,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Text(
                                text = entry.ogTitle ?: entry.title,
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (!entry.ogDescription.isNullOrBlank()) {
                                Text(
                                    text = entry.ogDescription,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = entry.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onOpenUrlInNewWindow(entry.url) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_open_url_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Link", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onRefreshLinkPreview,
                                    modifier = Modifier.testTag("detail_refresh_preview_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Refresh oEmbed preview",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Refresh")
                                }
                            }
                        }
                    }
                }

                // Editable UTF-8 Fields (Title, Folder, Reminder, Content, Tags)
                OutlinedTextField(
                    value = editableTitle,
                    onValueChange = { editableTitle = it },
                    label = { Text("Title (UTF-8 / বাংলা / English)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detail_title_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        val folderName = editableFolderId?.let { id ->
                            folders.firstOrNull { it.id == id }?.name
                        } ?: "Unfiled"
                        OutlinedButton(
                            onClick = { folderMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(folderName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        }
                        DropdownMenu(
                            expanded = folderMenuExpanded,
                            onDismissRequest = { folderMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Unfiled") },
                                onClick = {
                                    editableFolderId = null
                                    folderMenuExpanded = false
                                }
                            )
                            folders.forEach { folder ->
                                DropdownMenuItem(
                                    text = { Text(folder.name) },
                                    onClick = {
                                        editableFolderId = folder.id
                                        folderMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showReminderPicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_reminder_btn")
                    ) {
                        Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = entry.reminderAt?.let { dateFormatter.format(Date(it)) } ?: "Set Reminder",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Markdown & Table Studio Controls (Edit | Preview | Split + Insert Table)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MarkdownEditorMode.entries.forEach { mode ->
                            FilterChip(
                                selected = editorMode == mode,
                                onClick = { editorMode = mode },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("detail_md_mode_${mode.name.lowercase()}")
                            )
                        }
                        OutlinedButton(
                            onClick = { showInsertTableDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("detail_insert_table_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TableChart,
                                contentDescription = "Insert Markdown table",
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("+ Table", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (editorMode == MarkdownEditorMode.EDIT || editorMode == MarkdownEditorMode.SPLIT) {
                        OutlinedTextField(
                            value = editableContent,
                            onValueChange = { editableContent = it },
                            label = { Text("Content / Markdown / Tables (UTF-8)") },
                            minLines = if (editorMode == MarkdownEditorMode.SPLIT) 4 else 6,
                            maxLines = if (editorMode == MarkdownEditorMode.SPLIT) 10 else 16,
                            textStyle = if (entryType == EntryType.MARKDOWN || entryType == EntryType.PROMPT || editableContent.contains("| ---")) {
                                MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_content_input")
                        )
                    }

                    if (editorMode == MarkdownEditorMode.PREVIEW || editorMode == MarkdownEditorMode.SPLIT) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(12.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Rendered Markdown & Table Preview",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                MarkdownRichPreview(markdown = editableContent)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = editableTags,
                    onValueChange = { editableTags = it },
                    label = { Text("Tags (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detail_tags_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val tags = editableTags.split(",")
                                .map { it.trim().removePrefix("#") }
                                .filter { it.isNotBlank() }
                            onSaveEdit(editableTitle, editableContent, tags, editableFolderId)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_save_revision_btn")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Version")
                    }
                    OutlinedButton(
                        onClick = { showHistory = !showHistory },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_history_toggle_btn")
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("History (${revisions.size})")
                    }
                }

                if (entry.ocrExtractedText.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Extracted OCR & Scanned Text",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = entry.ocrExtractedText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (showHistory) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Revision History", style = MaterialTheme.typography.titleSmall)
                            if (revisions.isEmpty()) {
                                Text("No revisions recorded yet.", style = MaterialTheme.typography.bodySmall)
                            } else {
                                revisions.forEach { rev ->
                                    val isPreviewing = previewRevision?.id == rev.id
                                    Surface(
                                        color = if (isPreviewing) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                previewRevision = if (isPreviewing) null else rev
                                            }
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "v${rev.versionNumber} • ${rev.summary}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = dateFormatter.format(Date(rev.createdAt)),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                TextButton(
                                                    onClick = {
                                                        editableTitle = rev.title
                                                        editableContent = rev.content
                                                        editableTags = rev.tagsCsv
                                                        onRestoreRevision(rev)
                                                    },
                                                    modifier = Modifier.testTag("restore_version_${rev.versionNumber}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Restore,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Restore")
                                                }
                                            }
                                            if (isPreviewing) {
                                                Spacer(Modifier.height(6.dp))
                                                HorizontalDivider()
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = "Title: ${rev.title}",
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                                if (rev.content.isNotBlank()) {
                                                    Text(
                                                        text = rev.content,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 8,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Archive & Trash Lifecycle Row
                if (entry.isTrashed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onRestoreFromTrash,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore")
                        }
                        OutlinedButton(
                            onClick = onDeleteForever,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete Forever", color = MaterialTheme.colorScheme.error)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onToggleArchive,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_archive_btn")
                        ) {
                            Icon(
                                imageVector = if (entry.isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (entry.isArchived) "Unarchive" else "Archive")
                        }
                        OutlinedButton(
                            onClick = onMoveToTrash,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_delete_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Move to Trash", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showMonographConfig) {
        MonographPublishDialog(
            entry = entry,
            onDismiss = { showMonographConfig = false },
            onPublish = onPublishMonograph
        )
    }

    if (showReminderPicker) {
        ReminderPickerDialog(
            currentReminderAt = entry.reminderAt,
            onDismiss = { showReminderPicker = false },
            onSetReminder = onSetReminder
        )
    }

    if (showInsertTableDialog) {
        InsertMarkdownTableDialog(
            onDismiss = { showInsertTableDialog = false },
            onInsertTable = { tableMarkdown ->
                editableContent = buildString {
                    val trimmed = editableContent.trimEnd()
                    if (trimmed.isNotEmpty()) {
                        append(trimmed)
                        append("\n\n")
                    }
                    append(tableMarkdown)
                }
                if (editorMode == MarkdownEditorMode.EDIT) {
                    editorMode = MarkdownEditorMode.SPLIT
                }
            }
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareArchiveEntry(
    context: Context,
    entry: ArchiveEntryEntity,
    currentTitle: String,
    currentContent: String,
    fileVaultManager: FileVaultManager,
    onError: (String) -> Unit
) {
    val localPath = entry.localFilePath
    if (!localPath.isNullOrBlank()) {
        val shareUri = fileVaultManager.getShareableUri(localPath)
        if (shareUri != null) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = entry.mimeType ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, currentTitle)
                if (currentContent.isNotBlank()) {
                    putExtra(Intent.EXTRA_TEXT, "$currentTitle\n\n$currentContent")
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(Intent.createChooser(sendIntent, "Share via OmniSave"))
            }.onFailure {
                onError("No share app available")
            }
            return
        }
    }

    val payload = buildString {
        if (currentTitle.isNotBlank()) appendLine(currentTitle)
        if (!entry.monographUrl.isNullOrBlank()) appendLine(entry.monographUrl)
        if (!entry.url.isNullOrBlank()) appendLine(entry.url)
        if (currentContent.isNotBlank()) {
            appendLine()
            append(currentContent)
        }
    }.trim()

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, currentTitle)
        putExtra(Intent.EXTRA_TEXT, payload)
    }
    runCatching {
        context.startActivity(Intent.createChooser(sendIntent, "Share via OmniSave"))
    }.onFailure {
        onError("No share app available")
    }
}
