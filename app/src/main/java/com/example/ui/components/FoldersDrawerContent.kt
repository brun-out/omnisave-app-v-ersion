package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ArchiveEntryEntity
import com.example.data.local.FolderEntity
import com.example.data.local.ProjectMergeEntity
import com.example.data.model.DrawerSection
import com.example.ui.DrawerSectionCounts
import com.example.ui.theme.FolderSwatchColors
import com.example.ui.theme.LocalOmniSaveBoardPalette

@Composable
fun FoldersDrawerContent(
    folders: List<FolderEntity>,
    entries: List<ArchiveEntryEntity>,
    merges: List<ProjectMergeEntity>,
    activeSection: DrawerSection,
    sectionCounts: DrawerSectionCounts,
    selectedFolderId: Long?,
    onSelectSection: (DrawerSection) -> Unit,
    onSelectFolder: (Long?) -> Unit,
    onCreateFolder: (String, Long) -> Unit,
    onRenameFolder: (FolderEntity, String) -> Unit,
    onDeleteFolder: (FolderEntity) -> Unit,
    onUnmergeFolders: (Long) -> Unit,
    onOpenMergeFoldersDialog: () -> Unit,
    onImportNotesClick: () -> Unit,
    onExportZipClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val palette = LocalOmniSaveBoardPalette.current
    var foldersExpanded by remember { mutableStateOf(true) }
    var showInlineFolderComposer by remember { mutableStateOf(false) }
    var inlineFolderName by remember { mutableStateOf("") }
    var inlineFolderColor by remember { mutableStateOf(FolderSwatchColors.first()) }
    var renamingFolderId by remember { mutableStateOf<Long?>(null) }
    var renameInputText by remember { mutableStateOf("") }

    ModalDrawerSheet(
        modifier = Modifier
            .width(320.dp)
            .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)),
        drawerContainerColor = palette.surfaceGlassColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // Drawer Header: Dynamic Floppy Brand Logo + Folder Icon + Close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OmniSaveBrandSticker(
                    modifier = Modifier.weight(1f),
                    showFolderBadge = true
                )
                IconButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier.testTag("close_folders_drawer_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close navigation menu")
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = palette.hairlineBorderColor)
            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Primary Notesnook-Inspired Navigation Sections with Live Counts
                item {
                    DrawerNavSectionItem(
                        icon = Icons.AutoMirrored.Filled.StickyNote2,
                        label = DrawerSection.NOTES.label,
                        count = sectionCounts.notes,
                        selected = activeSection == DrawerSection.NOTES && selectedFolderId == null,
                        tag = "drawer_nav_notes",
                        onClick = {
                            onSelectSection(DrawerSection.NOTES)
                            onSelectFolder(null)
                            onCloseDrawer()
                        }
                    )
                }
                item {
                    DrawerNavSectionItem(
                        icon = Icons.Filled.Star,
                        label = DrawerSection.FAVORITES.label,
                        count = sectionCounts.favorites,
                        selected = activeSection == DrawerSection.FAVORITES,
                        tag = "drawer_nav_favorites",
                        onClick = {
                            onSelectSection(DrawerSection.FAVORITES)
                            onCloseDrawer()
                        }
                    )
                }
                item {
                    DrawerNavSectionItem(
                        icon = Icons.Filled.Notifications,
                        label = DrawerSection.REMINDERS.label,
                        count = sectionCounts.reminders,
                        selected = activeSection == DrawerSection.REMINDERS,
                        tag = "drawer_nav_reminders",
                        onClick = {
                            onSelectSection(DrawerSection.REMINDERS)
                            onCloseDrawer()
                        }
                    )
                }
                item {
                    DrawerNavSectionItem(
                        icon = Icons.Filled.Public,
                        label = DrawerSection.MONOGRAPHS.label,
                        count = sectionCounts.monographs,
                        selected = activeSection == DrawerSection.MONOGRAPHS,
                        tag = "drawer_nav_monographs",
                        onClick = {
                            onSelectSection(DrawerSection.MONOGRAPHS)
                            onCloseDrawer()
                        }
                    )
                }
                item {
                    DrawerNavSectionItem(
                        icon = Icons.Filled.Archive,
                        label = DrawerSection.ARCHIVE.label,
                        count = sectionCounts.archive,
                        selected = activeSection == DrawerSection.ARCHIVE,
                        tag = "drawer_nav_archive",
                        onClick = {
                            onSelectSection(DrawerSection.ARCHIVE)
                            onCloseDrawer()
                        }
                    )
                }
                item {
                    DrawerNavSectionItem(
                        icon = Icons.Filled.DeleteOutline,
                        label = DrawerSection.TRASH.label,
                        count = sectionCounts.trash,
                        selected = activeSection == DrawerSection.TRASH,
                        tag = "drawer_nav_trash",
                        onClick = {
                            onSelectSection(DrawerSection.TRASH)
                            onCloseDrawer()
                        }
                    )
                }

                // Phase 2: 'Add Folder' and 'Merge Folders' directly below Trash
                item {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = palette.hairlineBorderColor)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                foldersExpanded = true
                                showInlineFolderComposer = !showInlineFolderComposer
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("drawer_inline_add_folder_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Folder", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                onCloseDrawer()
                                onOpenMergeFoldersDialog()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("drawer_merge_projects_toggle")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Merge Folders", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // Inline Folder Creation Composer when 'Add Folder' is toggled
                if (showInlineFolderComposer) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(12.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = inlineFolderName,
                                    onValueChange = { inlineFolderName = it },
                                    placeholder = { Text("Folder name (UTF-8 / বাংলা)...") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("drawer_inline_folder_name_input")
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FolderSwatchColors.forEach { hex ->
                                        val selected = hex == inlineFolderColor
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color(hex))
                                                .border(
                                                    width = if (selected) 2.dp else 1.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White,
                                                    shape = CircleShape
                                                )
                                                .clickable { inlineFolderColor = hex },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = {
                                        showInlineFolderComposer = false
                                        inlineFolderName = ""
                                    }) {
                                        Text("Cancel")
                                    }
                                    Button(
                                        onClick = {
                                            val clean = inlineFolderName.trim()
                                            if (clean.isNotEmpty()) {
                                                onCreateFolder(clean, inlineFolderColor)
                                                inlineFolderName = ""
                                                showInlineFolderComposer = false
                                            }
                                        },
                                        enabled = inlineFolderName.isNotBlank(),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("drawer_inline_folder_save_btn")
                                    ) {
                                        Text("Create")
                                    }
                                }
                            }
                        }
                    }
                }

                // Main Folder List placed directly beneath 'Add Folder' & 'Merge Folders'
                item {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { foldersExpanded = !foldersExpanded }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .testTag("drawer_folders_expand_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Folder,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Folders (${folders.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(
                            imageVector = if (foldersExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (foldersExpanded) "Collapse folders" else "Expand folders",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (foldersExpanded) {
                    item {
                        DrawerFolderRow(
                            name = "Unfiled",
                            count = entries.count { !it.isTrashed && !it.isArchived && it.folderId == null },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            isSelected = activeSection == DrawerSection.NOTES && selectedFolderId == -1L,
                            onClick = {
                                onSelectSection(DrawerSection.NOTES)
                                onSelectFolder(-1L)
                                onCloseDrawer()
                            },
                            onRenameClick = null,
                            onDelete = null
                        )
                    }

                    items(folders, key = { it.id }) { folder ->
                        val count = entries.count { !it.isTrashed && !it.isArchived && it.folderId == folder.id }
                        if (renamingFolderId == folder.id) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = renameInputText,
                                    onValueChange = { renameInputText = it },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("drawer_rename_folder_input")
                                )
                                IconButton(
                                    onClick = {
                                        if (renameInputText.isNotBlank()) {
                                            onRenameFolder(folder, renameInputText.trim())
                                        }
                                        renamingFolderId = null
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = "Save folder name", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = { renamingFolderId = null },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Cancel rename")
                                }
                            }
                        } else {
                            DrawerFolderRow(
                                name = folder.name,
                                count = count,
                                color = Color(folder.colorHex),
                                isSelected = activeSection == DrawerSection.NOTES && selectedFolderId == folder.id,
                                onClick = {
                                    onSelectSection(DrawerSection.NOTES)
                                    onSelectFolder(folder.id)
                                    onCloseDrawer()
                                },
                                onRenameClick = {
                                    renamingFolderId = folder.id
                                    renameInputText = folder.name
                                },
                                onDelete = { onDeleteFolder(folder) }
                            )
                        }
                    }

                    if (merges.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Linked Red-Thread Projects",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.threadColor
                            )
                        }
                        items(merges, key = { it.id }) { merge ->
                            val nameA = folders.firstOrNull { it.id == merge.folderAId }?.name ?: "?"
                            val nameB = folders.firstOrNull { it.id == merge.folderBId }?.name ?: "?"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.threadColor.copy(alpha = 0.08f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$nameA ↔ $nameB",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onUnmergeFolders(merge.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LinkOff,
                                        contentDescription = "Unlink merged folders",
                                        tint = palette.threadColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = palette.hairlineBorderColor)
            Spacer(Modifier.height(8.dp))

            // Footer Actions: Import, Export (.zip) & Settings
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onCloseDrawer()
                            onImportNotesClick()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drawer_import_notes_btn")
                    ) {
                        Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            onCloseDrawer()
                            onExportZipClick()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drawer_export_zip_btn")
                    ) {
                        Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export", maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = {
                        onCloseDrawer()
                        onOpenSettingsClick()
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_settings_btn")
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Workspace Settings", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun DrawerNavSectionItem(
    icon: ImageVector,
    label: String,
    count: Int,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    if (selected) accent.copy(alpha = 0.22f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                )
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DrawerFolderRow(
    name: String,
    count: Int,
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRenameClick: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isSelected) color.copy(alpha = 0.16f) else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Icon(
                imageVector = if (isSelected) Icons.Filled.FolderOpen else Icons.Filled.Folder,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onRenameClick != null) {
                IconButton(
                    onClick = onRenameClick,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Rename folder $name",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete folder $name",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
