package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.service.FileVaultManager
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOmniSaveBoardPalette
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryDetailDialog(
    entry: ArchiveEntryEntity,
    folders: List<FolderEntity>,
    revisionsFlow: Flow<List<EntryRevisionEntity>>,
    fileVaultManager: FileVaultManager,
    onClose: () -> Unit,
    onSaveEdit: (title: String, content: String, tags: List<String>, folderId: Long?) -> Unit,
    onRestoreRevision: (EntryRevisionEntity) -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onDelete: () -> Unit,
    onOpenUrlInNewWindow: (String) -> Unit,
    onRefreshLinkPreview: () -> Unit,
    onMessage: (String) -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val palette = LocalOmniSaveBoardPalette.current
    val entryType = EntryType.fromName(entry.type)
    val revisions by revisionsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var editableTitle by remember(entry.id, entry.title, entry.updatedAt) { mutableStateOf(entry.title) }
    var editableContent by remember(entry.id, entry.content, entry.updatedAt) { mutableStateOf(entry.content) }
    var editableTags by remember(entry.id, entry.tagsCsv, entry.updatedAt) { mutableStateOf(entry.tagsCsv) }
    var editableFolderId by remember(entry.id, entry.folderId) { mutableStateOf(entry.folderId) }
    var folderMenuExpanded by remember { mutableStateOf(false) }

    var previewRevision by remember { mutableStateOf<EntryRevisionEntity?>(null) }
    var showHistory by remember { mutableStateOf(false) }

    val pdfPages by produceState<List<Bitmap>>(initialValue = emptyList(), entry.localFilePath, entry.type) {
        if (entryType == EntryType.PDF && !entry.localFilePath.isNullOrBlank()) {
            value = fileVaultManager.renderPdfPages(entry.localFilePath, maxPages = 4)
        }
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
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
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                // Compact corner toolbar: Pin, Star, Copy, Share
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleStar,
                            modifier = Modifier.testTag("detail_star_btn")
                        ) {
                            Icon(
                                imageVector = if (entry.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Toggle Star",
                                tint = if (entry.isStarred) palette.starGold else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier.testTag("detail_pin_btn")
                        ) {
                            Icon(
                                imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = "Toggle Pin",
                                tint = if (entry.isPinned) palette.pushpinColor else MaterialTheme.colorScheme.onSurfaceVariant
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
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("OmniSave", textToCopy))
                                onMessage("Copied to clipboard")
                            },
                            modifier = Modifier.testTag("detail_copy_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy entry text",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                shareArchiveEntry(
                                    context = context,
                                    entry = entry,
                                    currentTitle = editableTitle,
                                    currentContent = editableContent,
                                    fileVaultManager = fileVaultManager
                                )
                            },
                            modifier = Modifier.testTag("detail_share_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share entry",
                                tint = MaterialTheme.colorScheme.primary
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

                // Editable UTF-8 Fields (Title, Folder, Content, Tags)
                OutlinedTextField(
                    value = editableTitle,
                    onValueChange = { editableTitle = it },
                    label = { Text("Title (UTF-8 / বাংলা / English)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detail_title_input")
                )

                // Folder Selector
                Box {
                    val folderName = editableFolderId?.let { id ->
                        folders.firstOrNull { it.id == id }?.name
                    } ?: "Unfiled"
                    OutlinedButton(
                        onClick = { folderMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Folder: $folderName", modifier = Modifier.weight(1f))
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

                OutlinedTextField(
                    value = editableContent,
                    onValueChange = { editableContent = it },
                    label = { Text("Content / Markdown / AI Chat / Notes") },
                    minLines = 5,
                    maxLines = 14,
                    textStyle = if (entryType == EntryType.MARKDOWN || entryType == EntryType.PROMPT) {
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

                // OCR Extracted Text section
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

                // Version Control History & One-Click Restore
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
                            Text(
                                text = "Revision History",
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (revisions.isEmpty()) {
                                Text(
                                    text = "No revisions recorded yet.",
                                    style = MaterialTheme.typography.bodySmall
                                )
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
                                                    onClick = { onRestoreRevision(rev) },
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

                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detail_delete_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Delete Entry", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun shareArchiveEntry(
    context: Context,
    entry: ArchiveEntryEntity,
    currentTitle: String,
    currentContent: String,
    fileVaultManager: FileVaultManager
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
            context.startActivity(Intent.createChooser(sendIntent, "Share via OmniSave"))
            return
        }
    }

    val payload = buildString {
        if (currentTitle.isNotBlank()) appendLine(currentTitle)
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
    context.startActivity(Intent.createChooser(sendIntent, "Share via OmniSave"))
}
