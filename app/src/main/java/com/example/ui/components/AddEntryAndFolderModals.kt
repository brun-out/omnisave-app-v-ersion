package com.example.ui.components

import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ArchiveEntryEntity
import com.example.data.local.FolderEntity
import com.example.data.local.ProjectMergeEntity
import com.example.data.model.EntryType
import com.example.ui.theme.FolderSwatchColors
import com.example.ui.theme.LocalOmniSaveBoardPalette

@Composable
fun NewFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Long) -> Unit
) {
    var folderName by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(FolderSwatchColors.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Project Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name (UTF-8 / বাংলা / English)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_folder_name_input")
                )
                Text("Folder Badge Color", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FolderSwatchColors.forEach { hex ->
                        val isPicked = hex == selectedColor
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (isPicked) 2.5.dp else 1.dp,
                                    color = if (isPicked) MaterialTheme.colorScheme.onSurface else Color.White,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPicked) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected color",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (folderName.isNotBlank()) {
                        onCreate(folderName.trim(), selectedColor)
                        onDismiss()
                    }
                },
                enabled = folderName.isNotBlank(),
                modifier = Modifier.testTag("create_folder_confirm_btn")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEntryModal(
    folders: List<FolderEntity>,
    initialEntryType: EntryType = EntryType.NOTE,
    initialFolderId: Long? = null,
    suggestTags: (currentInput: String, folderId: Long?, type: EntryType) -> List<String>,
    onDismiss: () -> Unit,
    onSave: (
        type: EntryType,
        title: String,
        content: String,
        rawUrl: String?,
        importedUri: Uri?,
        manualFolderId: Long?,
        manualTags: List<String>,
        pinToBoard: Boolean,
        starItem: Boolean,
        noteColorIndex: Int
    ) -> Unit
) {
    val palette = LocalOmniSaveBoardPalette.current
    val suppressPickerLock = LocalPickerLockSuppressor.current
    var selectedType by remember { mutableStateOf(initialEntryType) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    // Always interactive folder selector: null = Auto-categorize, Long = Explicit override
    var selectedFolderId by remember { mutableStateOf(initialFolderId) }
    var folderMenuExpanded by remember { mutableStateOf(false) }

    var tagsInput by remember { mutableStateOf("") }
    var pinToBoard by remember { mutableStateOf(true) }
    var starItem by remember { mutableStateOf(false) }
    var noteColorIndex by remember { mutableIntStateOf(0) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
        }
    }

    val dynamicSuggestions = remember(tagsInput, selectedFolderId, selectedType) {
        suggestTags(tagsInput, selectedFolderId, selectedType)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to OmniSave") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Entry type selector
                Text("Entry Type", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EntryType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = {
                                selectedType = t
                                if (t != EntryType.IMAGE && t != EntryType.PDF &&
                                    t != EntryType.MARKDOWN && t != EntryType.DOCUMENT
                                ) {
                                    pickedUri = null
                                }
                            },
                            label = { Text(t.displayLabel) }
                        )
                    }
                }

                // Title
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (optional for links/files)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_entry_title_input")
                )

                // URL input for LINK
                if (selectedType == EntryType.LINK) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("URL (YouTube, Pinterest, or Website)") },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_entry_url_input")
                    )
                }

                // File picker for IMAGE / PDF / MARKDOWN / DOCUMENT
                if (selectedType == EntryType.IMAGE) {
                    OutlinedButton(
                        onClick = {
                            suppressPickerLock()
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_image_btn")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (pickedUri != null) "Image Selected (Change)" else "Select Image (Photo Picker)")
                    }
                } else if (selectedType == EntryType.PDF || selectedType == EntryType.MARKDOWN || selectedType == EntryType.DOCUMENT) {
                    val mimeFilter = when (selectedType) {
                        EntryType.PDF -> arrayOf("application/pdf")
                        EntryType.MARKDOWN -> arrayOf("text/markdown", "text/plain", "*/*")
                        else -> arrayOf(
                            "text/plain",
                            "text/markdown",
                            "application/pdf",
                            "application/msword",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            "*/*"
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            suppressPickerLock()
                            documentPicker.launch(mimeFilter)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_document_btn")
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (pickedUri != null) "File Attached (Change)"
                            else "Import ${selectedType.displayLabel} File"
                        )
                    }
                }

                // Content / Note / AI Chat / Prompt / Markdown body
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = {
                        Text(
                            when (selectedType) {
                                EntryType.AI_CHAT -> "AI Conversation Transcript"
                                EntryType.PROMPT -> "Custom Prompt Template"
                                EntryType.MARKDOWN -> "Markdown Content (UTF-8)"
                                EntryType.LINK -> "Personal Notes on Link (optional)"
                                else -> "Notes / Context (supports বাংলা & English)"
                            }
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_entry_content_input")
                )

                // Always-interactive Folder selector
                Text(
                    text = "Folder (Manual selection overrides Auto-Categorize)",
                    style = MaterialTheme.typography.labelMedium
                )
                Box {
                    val currentFolderName = selectedFolderId?.let { id ->
                        folders.firstOrNull { it.id == id }?.name
                    } ?: "Auto-Categorize"
                    OutlinedButton(
                        onClick = { folderMenuExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_entry_folder_selector")
                    ) {
                        Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(currentFolderName, modifier = Modifier.weight(1f))
                    }
                    DropdownMenu(
                        expanded = folderMenuExpanded,
                        onDismissRequest = { folderMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Auto-Categorize") },
                            onClick = {
                                selectedFolderId = null
                                folderMenuExpanded = false
                            }
                        )
                        folders.forEach { folder ->
                            DropdownMenuItem(
                                text = { Text(folder.name) },
                                onClick = {
                                    selectedFolderId = folder.id
                                    folderMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // Tags input + dynamic matching & context-aware suggestions
                OutlinedTextField(
                    value = tagsInput,
                    onValueChange = { tagsInput = it },
                    label = { Text("Tags (comma-separated)") },
                    placeholder = { Text("research, prompt, বাংলা") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_entry_tags_input")
                )

                if (dynamicSuggestions.isNotEmpty()) {
                    Text(
                        text = "Suggested Tags",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        dynamicSuggestions.forEach { suggestion ->
                            AssistChip(
                                onClick = {
                                    val existing = tagsInput
                                        .split(",")
                                        .dropLast(if (tagsInput.endsWith(",")) 0 else 1)
                                        .map { it.trim() }
                                        .filter { it.isNotBlank() }
                                    val merged = if (tagsInput.contains(",") && !tagsInput.endsWith(",")) {
                                        (existing + suggestion).distinctBy { it.lowercase() }
                                    } else {
                                        (tagsInput.split(",").map { it.trim() }.filter { it.isNotBlank() } + suggestion)
                                            .distinctBy { it.lowercase() }
                                    }
                                    tagsInput = merged.joinToString(", ") + ", "
                                },
                                label = { Text("#$suggestion") }
                            )
                        }
                    }
                }

                // Sticky paper tint
                Text("Sticky Note Color", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    palette.stickyColors.forEachIndexed { idx, tint ->
                        val picked = idx == noteColorIndex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(tint)
                                .border(
                                    width = if (picked) 2.5.dp else 1.dp,
                                    color = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { noteColorIndex = idx }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pin to Pinboard", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = pinToBoard, onCheckedChange = { pinToBoard = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Star as Favorite", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = starItem, onCheckedChange = { starItem = it })
                }
            }
        },
        confirmButton = {
            val canSave = when (selectedType) {
                EntryType.LINK -> urlInput.isNotBlank()
                EntryType.IMAGE, EntryType.PDF -> pickedUri != null || title.isNotBlank()
                else -> title.isNotBlank() || content.isNotBlank() || pickedUri != null
            }
            Button(
                onClick = {
                    val tags = tagsInput.split(",")
                        .map { it.trim().removePrefix("#") }
                        .filter { it.isNotBlank() }
                    onSave(
                        selectedType,
                        title,
                        content,
                        urlInput.takeIf { it.isNotBlank() },
                        pickedUri,
                        selectedFolderId,
                        tags,
                        pinToBoard,
                        starItem,
                        noteColorIndex
                    )
                    onDismiss()
                },
                enabled = canSave,
                modifier = Modifier.testTag("save_entry_confirm_btn")
            ) {
                Text("Save Entry")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun FolderMergeDialog(
    folders: List<FolderEntity>,
    entries: List<ArchiveEntryEntity>,
    merges: List<ProjectMergeEntity>,
    onDismiss: () -> Unit,
    onCombineMultipleFolders: (
        selectedFolderIds: List<Long>,
        targetFolderId: Long?,
        newMergedFolderName: String?,
        newMergedFolderColorHex: Long,
        deleteSourcesAfterMerge: Boolean
    ) -> Unit,
    onLinkMultipleFolders: (folderIds: List<Long>) -> Unit,
    onUnlinkRedThread: (mergeId: Long) -> Unit,
    onOpenNewFolder: () -> Unit
) {
    val palette = LocalOmniSaveBoardPalette.current
    var combineMode by remember { mutableStateOf(true) }
    var selectedIds by remember {
        mutableStateOf(
            folders.take(2).map { it.id }.toSet()
        )
    }
    var createNewTargetFolder by remember { mutableStateOf(false) }
    var newTargetName by remember { mutableStateOf("") }
    var newTargetColor by remember { mutableStateOf(FolderSwatchColors.first()) }
    var chosenExistingTargetId by remember {
        mutableStateOf(folders.firstOrNull()?.id)
    }
    LaunchedEffect(folders) {
        val validIds = folders.map { it.id }.toSet()
        selectedIds = selectedIds.filter { it in validIds }.toSet()
        if (chosenExistingTargetId != null && chosenExistingTargetId !in validIds) {
            chosenExistingTargetId = selectedIds.firstOrNull() ?: folders.firstOrNull()?.id
        }
    }
    var targetMenuExpanded by remember { mutableStateOf(false) }
    var deleteSourcesAfterMerge by remember { mutableStateOf(true) }

    val selectedFolders = remember(folders, selectedIds) {
        folders.filter { it.id in selectedIds }
    }
    val resolvedExistingTarget = remember(selectedFolders, chosenExistingTargetId) {
        selectedFolders.firstOrNull { it.id == chosenExistingTargetId } ?: selectedFolders.firstOrNull()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Merge Multiple Folders") },
        text = {
            if (folders.size < 2) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "You currently have ${folders.size} folder(s). Create at least 2 folders to combine multiple folders or link projects with red threads.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenNewFolder()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("+ Create Folder")
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = combineMode,
                            onClick = { combineMode = true },
                            label = { Text("Combine Notes") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("merge_mode_combine_chip")
                        )
                        FilterChip(
                            selected = !combineMode,
                            onClick = { combineMode = false },
                            label = { Text("Red Thread Link") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("merge_mode_thread_chip")
                        )
                    }

                    Text(
                        text = if (combineMode) {
                            "Select 2 or more folders below to merge all their items into one destination folder."
                        } else {
                            "Select 2 or more folders to visually link their pinned items together with red threads."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Select Folders (${selectedFolders.size} chosen)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { selectedIds = folders.map { it.id }.toSet() },
                                modifier = Modifier.testTag("merge_select_all_btn")
                            ) {
                                Text("All")
                            }
                            TextButton(
                                onClick = { selectedIds = emptySet() },
                                modifier = Modifier.testTag("merge_clear_all_btn")
                            ) {
                                Text("Clear")
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(10.dp))
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            folders.forEach { folder ->
                                val isChecked = folder.id in selectedIds
                                val itemCount = entries.count { !it.isTrashed && it.folderId == folder.id }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedIds = if (isChecked) selectedIds - folder.id else selectedIds + folder.id
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("merge_folder_checkbox_${folder.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + folder.id else selectedIds - folder.id
                                        }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(folder.colorHex))
                                    )
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "$itemCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (combineMode) {
                        HorizontalDivider()
                        Text("Destination Folder", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !createNewTargetFolder,
                                onClick = { createNewTargetFolder = false },
                                label = { Text("Keep Existing") },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = createNewTargetFolder,
                                onClick = { createNewTargetFolder = true },
                                label = { Text("New Folder") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("merge_create_new_target_chip")
                            )
                        }

                        if (createNewTargetFolder) {
                            OutlinedTextField(
                                value = newTargetName,
                                onValueChange = { newTargetName = it },
                                label = { Text("Merged folder name") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("merge_new_folder_name_input")
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FolderSwatchColors.forEach { hex ->
                                    val picked = hex == newTargetColor
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex))
                                            .border(
                                                width = if (picked) 2.dp else 1.dp,
                                                color = if (picked) MaterialTheme.colorScheme.onSurface else Color.White,
                                                shape = CircleShape
                                            )
                                            .clickable { newTargetColor = hex },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (picked) {
                                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        } else if (selectedFolders.isNotEmpty()) {
                            Box {
                                OutlinedButton(
                                    onClick = { targetMenuExpanded = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("merge_target_folder_btn")
                                ) {
                                    resolvedExistingTarget?.let {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(it.colorHex))
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(
                                        text = resolvedExistingTarget?.name ?: "Select Destination",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                DropdownMenu(
                                    expanded = targetMenuExpanded,
                                    onDismissRequest = { targetMenuExpanded = false }
                                ) {
                                    selectedFolders.forEach { folder ->
                                        DropdownMenuItem(
                                            text = { Text(folder.name) },
                                            onClick = {
                                                chosenExistingTargetId = folder.id
                                                targetMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Delete merged source folders",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = deleteSourcesAfterMerge,
                                onCheckedChange = { deleteSourcesAfterMerge = it },
                                modifier = Modifier.testTag("merge_delete_source_switch")
                            )
                        }
                    } else if (merges.isNotEmpty()) {
                        HorizontalDivider()
                        Text(
                            text = "Active Red-Thread Links",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.threadColor
                        )
                        merges.forEach { merge ->
                            val nameA = folders.firstOrNull { it.id == merge.folderAId }?.name ?: "?"
                            val nameB = folders.firstOrNull { it.id == merge.folderBId }?.name ?: "?"
                            Surface(
                                color = palette.threadColor.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "$nameA ↔ $nameB",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onUnlinkRedThread(merge.id) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.LinkOff,
                                            contentDescription = "Unlink",
                                            tint = palette.threadColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (folders.size >= 2) {
                val hasEnoughFolders = selectedFolders.size >= 2
                val validTarget = if (!combineMode) true else if (createNewTargetFolder) newTargetName.isNotBlank() else resolvedExistingTarget != null
                Button(
                    onClick = {
                        val ids = selectedFolders.map { it.id }
                        if (combineMode) {
                            onCombineMultipleFolders(
                                ids,
                                if (createNewTargetFolder) null else resolvedExistingTarget?.id,
                                if (createNewTargetFolder) newTargetName.trim() else null,
                                newTargetColor,
                                deleteSourcesAfterMerge
                            )
                        } else {
                            onLinkMultipleFolders(ids)
                        }
                        onDismiss()
                    },
                    enabled = hasEnoughFolders && validTarget,
                    modifier = Modifier.testTag("confirm_folder_merge_dialog_btn")
                ) {
                    Text(
                        if (combineMode) "Merge ${selectedFolders.size} Folders"
                        else "Link ${selectedFolders.size} Folders"
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
