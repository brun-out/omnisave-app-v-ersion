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
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VerticalSplit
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MarkdownEditorMode(val label: String) {
    PREVIEW("Read"),
    EDIT("Edit"),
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

    // Default to expanded Read preview whenever the entry already has content, OCR, URL, or media
    var editorMode by remember(entry.id) {
        mutableStateOf(
            if (entry.content.isBlank() &&
                entry.ocrExtractedText.isBlank() &&
                entry.url.isNullOrBlank() &&
                entry.localFilePath.isNullOrBlank()
            ) {
                MarkdownEditorMode.EDIT
            } else {
                MarkdownEditorMode.PREVIEW
            }
        )
    }

    var showInsertTableDialog by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var showMoreActionsMenu by remember { mutableStateOf(false) }
    var pendingExportFormat by remember { mutableStateOf(ExportDocumentFormat.MARKDOWN) }

    var previewRevision by remember { mutableStateOf<EntryRevisionEntity?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var showMonographConfig by remember { mutableStateOf(false) }
    var showReminderPicker by remember { mutableStateOf(false) }

    val hasUnsavedChanges = remember(
        editableTitle,
        editableContent,
        editableTags,
        editableFolderId,
        entry.title,
        entry.content,
        entry.tagsCsv,
        entry.folderId
    ) {
        editableTitle != entry.title ||
            editableContent != entry.content ||
            editableTags != entry.tagsCsv ||
            editableFolderId != entry.folderId
    }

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

    val decryptedImageBytes by produceState<ByteArray?>(
        initialValue = null,
        entry.localFilePath,
        entry.type
    ) {
        value = if (entryType == EntryType.IMAGE && !entry.localFilePath.isNullOrBlank()) {
            fileVaultManager.readBytes(entry.localFilePath)
        } else {
            null
        }
    }

    val pdfPages by produceState<List<Bitmap>>(initialValue = emptyList(), entry.localFilePath, entry.type) {
        if (entryType == EntryType.PDF && !entry.localFilePath.isNullOrBlank()) {
            value = fileVaultManager.renderPdfPages(entry.localFilePath, maxPages = 4)
        }
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    val scrollState = rememberScrollState()

    fun saveCurrentEdits() {
        val tags = editableTags.split(",")
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotBlank() }
        onSaveEdit(editableTitle, editableContent, tags, editableFolderId)
    }

    fun appendMarkdownSnippet(snippet: String) {
        editableContent = buildString {
            if (editableContent.isNotEmpty() && !editableContent.endsWith("\n")) {
                append(editableContent)
                append("\n")
            } else {
                append(editableContent)
            }
            append(snippet)
        }
        if (editorMode == MarkdownEditorMode.PREVIEW) {
            editorMode = MarkdownEditorMode.SPLIT
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
            // Clean Modern Header with Main OmniSave Logo + Quick Actions
            Surface(
                color = palette.surfaceGlassColor,
                tonalElevation = if (palette.isPureBlackOled) 0.dp else 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_back_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to pinboard")
                        }
                        OmniSaveLogoMark(size = 30.dp)
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = entryType.displayLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Updated ${dateFormatter.format(Date(entry.updatedAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleLock,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_lock_btn")
                        ) {
                            Icon(
                                imageVector = if (entry.isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                contentDescription = if (entry.isLocked) "Unlock note" else "Lock note",
                                tint = if (entry.isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleStar,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_star_btn")
                        ) {
                            Icon(
                                imageVector = if (entry.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Toggle Star",
                                tint = if (entry.isStarred) palette.starGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_pin_btn")
                        ) {
                            Icon(
                                imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = "Toggle Pin",
                                tint = if (entry.isPinned) palette.pushpinColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showMoreActionsMenu = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("detail_more_actions_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "More note actions"
                                )
                            }
                            DropdownMenu(
                                expanded = showMoreActionsMenu,
                                onDismissRequest = { showMoreActionsMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Copy Note Text") },
                                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        showMoreActionsMenu = false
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
                                    modifier = Modifier.testTag("detail_copy_btn")
                                )
                                DropdownMenuItem(
                                    text = { Text("Share") },
                                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                    onClick = {
                                        showMoreActionsMenu = false
                                        scope.launch {
                                            shareArchiveEntry(
                                                context = context,
                                                entry = entry,
                                                currentTitle = editableTitle,
                                                currentContent = editableContent,
                                                fileVaultManager = fileVaultManager,
                                                onError = onMessage
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("detail_share_btn")
                                )
                                DropdownMenuItem(
                                    text = { Text("Export Document...") },
                                    leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
                                    onClick = {
                                        showMoreActionsMenu = false
                                        showExportMenu = true
                                    },
                                    modifier = Modifier.testTag("detail_export_menu_btn")
                                )
                                if (!entry.isTrashed) {
                                    DropdownMenuItem(
                                        text = { Text(if (entry.isArchived) "Unarchive" else "Move to Archive") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (entry.isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showMoreActionsMenu = false
                                            onToggleArchive()
                                        },
                                        modifier = Modifier.testTag("detail_archive_btn")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move to Trash", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.DeleteOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showMoreActionsMenu = false
                                            onMoveToTrash()
                                        },
                                        modifier = Modifier.testTag("detail_delete_btn")
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("Restore from Trash") },
                                        leadingIcon = { Icon(Icons.Filled.RestoreFromTrash, contentDescription = null) },
                                        onClick = {
                                            showMoreActionsMenu = false
                                            onRestoreFromTrash()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete Forever", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.DeleteForever,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showMoreActionsMenu = false
                                            onDeleteForever()
                                        }
                                    )
                                }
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
                    }
                }
            }

            HorizontalDivider(color = palette.hairlineBorderColor)

            // Main Reading / Editing Canvas
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Expanded Reading View Header (when in PREVIEW) OR Title Input (when in EDIT/SPLIT)
                if (editorMode == MarkdownEditorMode.PREVIEW) {
                    SelectionContainer {
                        Text(
                            text = editableTitle.ifBlank { "Untitled Note" },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_reading_title")
                        )
                    }

                    // Compact Metadata Pills (Folder, Reminder, Tags) — tappable right from reading view
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val folderName = editableFolderId?.let { id ->
                            folders.firstOrNull { it.id == id }?.name
                        } ?: "Unfiled"
                        Box {
                            AssistChipPill(
                                icon = Icons.Filled.Folder,
                                label = folderName,
                                onClick = { folderMenuExpanded = true }
                            )
                            FolderSelectorMenu(
                                expanded = folderMenuExpanded,
                                folders = folders,
                                onDismiss = { folderMenuExpanded = false },
                                onSelect = { id ->
                                    editableFolderId = id
                                    folderMenuExpanded = false
                                }
                            )
                        }

                        AssistChipPill(
                            icon = Icons.Filled.Notifications,
                            label = entry.reminderAt?.let { dateFormatter.format(Date(it)) } ?: "Reminder",
                            onClick = { showReminderPicker = true },
                            testTag = "detail_reminder_btn"
                        )

                        editableTags.split(",")
                            .map { it.trim().removePrefix("#") }
                            .filter { it.isNotBlank() }
                            .forEach { tag ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = "#$tag",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                    }
                } else {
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(folderName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                            FolderSelectorMenu(
                                expanded = folderMenuExpanded,
                                folders = folders,
                                onDismiss = { folderMenuExpanded = false },
                                onSelect = { id ->
                                    editableFolderId = id
                                    folderMenuExpanded = false
                                }
                            )
                        }

                        OutlinedButton(
                            onClick = { showReminderPicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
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
                }

                // Expanded Decrypted Media & Link Preview Block
                if (entryType == EntryType.IMAGE && decryptedImageBytes != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(14.dp))
                    ) {
                        AsyncImage(
                            model = decryptedImageBytes,
                            contentDescription = entry.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp, max = 340.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }
                }

                if (entryType == EntryType.PDF && pdfPages.isNotEmpty()) {
                    Text("PDF Pages", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pdfPages.forEachIndexed { idx, bmp ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(10.dp))
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "PDF Page ${idx + 1}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(280.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }

                if (entryType == EntryType.LINK && !entry.url.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(14.dp))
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
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Text(
                                text = entry.ogTitle ?: entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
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

                // Expanded Reading Preview &/or Markdown Editor
                if (editorMode == MarkdownEditorMode.PREVIEW || editorMode == MarkdownEditorMode.SPLIT) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(14.dp))
                            .testTag("detail_reading_preview_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SelectionContainer {
                                if (editableContent.isNotBlank()) {
                                    MarkdownRichPreview(markdown = editableContent)
                                } else if (entry.ocrExtractedText.isNotBlank()) {
                                    Text(
                                        text = entry.ocrExtractedText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Text(
                                        text = "No written note content yet. Tap Edit below to start writing or insert a Markdown table.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (editorMode == MarkdownEditorMode.EDIT || editorMode == MarkdownEditorMode.SPLIT) {
                    OutlinedTextField(
                        value = editableContent,
                        onValueChange = { editableContent = it },
                        label = { Text("Content / Markdown / Tables (UTF-8)") },
                        minLines = if (editorMode == MarkdownEditorMode.SPLIT) 5 else 9,
                        maxLines = if (editorMode == MarkdownEditorMode.SPLIT) 12 else 22,
                        textStyle = if (entryType == EntryType.MARKDOWN || entryType == EntryType.PROMPT || editableContent.contains("| ---")) {
                            MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_content_input")
                    )

                    OutlinedTextField(
                        value = editableTags,
                        onValueChange = { editableTags = it },
                        label = { Text("Tags (comma-separated)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_tags_input")
                    )
                }

                if (entry.ocrExtractedText.isNotBlank() && editableContent.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(12.dp))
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
                            SelectionContainer {
                                Text(
                                    text = entry.ocrExtractedText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Monograph Publishing Card (compact when unpublished, full actions when published)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (!entry.monographUrl.isNullOrBlank()) MaterialTheme.colorScheme.primary
                            else palette.hairlineBorderColor,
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
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = "Monograph settings", modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (isPublishingMonograph) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("monograph_sync_progress")
                            )
                        }

                        val publishedUrl = entry.monographUrl
                        if (publishedUrl.isNullOrBlank()) {
                            Text(
                                text = "Publish as a shareable Monograph web page with optional password encryption and self-destruct rules.",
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

                if (showHistory) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Revision History", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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

                Spacer(Modifier.height(12.dp))
            }

            // Accessible Nearby Tool Dock pinned cleanly right at bottom of reading/editing view
            HorizontalDivider(color = palette.hairlineBorderColor)
            Surface(
                color = palette.surfaceGlassColor,
                tonalElevation = if (palette.isPureBlackOled) 0.dp else 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Row 1: Reading/Editing/Split mode switcher + accessible Markdown formatting tools
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MarkdownEditorMode.entries.forEach { mode ->
                            val modeIcon = when (mode) {
                                MarkdownEditorMode.PREVIEW -> Icons.Filled.MenuBook
                                MarkdownEditorMode.EDIT -> Icons.Filled.Edit
                                MarkdownEditorMode.SPLIT -> Icons.Filled.VerticalSplit
                            }
                            FilterChip(
                                selected = editorMode == mode,
                                onClick = { editorMode = mode },
                                leadingIcon = {
                                    Icon(
                                        imageVector = modeIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("detail_md_mode_${mode.name.lowercase()}")
                            )
                        }

                        if (editorMode != MarkdownEditorMode.PREVIEW) {
                            OutlinedButton(
                                onClick = { showInsertTableDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("detail_insert_table_btn")
                            ) {
                                Icon(Icons.Filled.TableChart, contentDescription = "Insert table", modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("+ Table", style = MaterialTheme.typography.labelMedium)
                            }
                            QuickFormatIconChip(
                                icon = Icons.Filled.Title,
                                contentDescription = "Insert heading",
                                onClick = { appendMarkdownSnippet("# ") }
                            )
                            QuickFormatIconChip(
                                icon = Icons.Filled.FormatBold,
                                contentDescription = "Insert bold text",
                                onClick = { appendMarkdownSnippet("**bold**") }
                            )
                            QuickFormatIconChip(
                                icon = Icons.Filled.FormatListBulleted,
                                contentDescription = "Insert bullet list item",
                                onClick = { appendMarkdownSnippet("- ") }
                            )
                            QuickFormatIconChip(
                                icon = Icons.Filled.CheckBox,
                                contentDescription = "Insert checklist item",
                                onClick = { appendMarkdownSnippet("- [ ] ") }
                            )
                            QuickFormatIconChip(
                                icon = Icons.Filled.Code,
                                contentDescription = "Insert code block",
                                onClick = { appendMarkdownSnippet("```\n\n```") }
                            )
                        }
                    }

                    // Row 2: Nearby primary actions (History, MonoGraph shortcut, Copy/Share, Save)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showHistory = !showHistory },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_history_toggle_btn")
                        ) {
                            Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("History (${revisions.size})", style = MaterialTheme.typography.labelMedium)
                        }

                        OutlinedButton(
                            onClick = { showMonographConfig = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_toolbar_monograph_btn")
                        ) {
                            Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (!entry.monographUrl.isNullOrBlank()) "Live" else "Publish",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        Button(
                            onClick = { saveCurrentEdits() },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_save_revision_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (hasUnsavedChanges) "Save" else "Saved", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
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
                if (editorMode == MarkdownEditorMode.PREVIEW || editorMode == MarkdownEditorMode.EDIT) {
                    editorMode = MarkdownEditorMode.SPLIT
                }
            }
        )
    }
}

@Composable
private fun AssistChipPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String? = null
) {
    val palette = LocalOmniSaveBoardPalette.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier
            .border(1.dp, palette.hairlineBorderColor, CircleShape)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickFormatIconChip(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val palette = LocalOmniSaveBoardPalette.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .border(1.dp, palette.hairlineBorderColor, CircleShape)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun FolderSelectorMenu(
    expanded: Boolean,
    folders: List<FolderEntity>,
    onDismiss: () -> Unit,
    onSelect: (Long?) -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        DropdownMenuItem(
            text = { Text("Unfiled") },
            onClick = { onSelect(null) }
        )
        folders.forEach { folder ->
            DropdownMenuItem(
                text = { Text(folder.name) },
                onClick = { onSelect(folder.id) }
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private suspend fun shareArchiveEntry(
    context: Context,
    entry: ArchiveEntryEntity,
    currentTitle: String,
    currentContent: String,
    fileVaultManager: FileVaultManager,
    onError: (String) -> Unit
) {
    val localPath = entry.localFilePath
    if (!localPath.isNullOrBlank()) {
        val shareUri = fileVaultManager.getShareableUri(localPath, entry.originalFileName)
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
