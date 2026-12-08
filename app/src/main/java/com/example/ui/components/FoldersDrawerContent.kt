package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.ui.theme.LocalOmniSaveBoardPalette

@Composable
fun FoldersDrawerContent(
    folders: List<FolderEntity>,
    entries: List<ArchiveEntryEntity>,
    merges: List<ProjectMergeEntity>,
    selectedFolderId: Long?,
    onSelectFolder: (Long?) -> Unit,
    onCreateFolderClick: () -> Unit,
    onDeleteFolder: (FolderEntity) -> Unit,
    onMergeFolders: (Long, Long) -> Unit,
    onUnmergeFolders: (Long) -> Unit,
    onCloseDrawer: () -> Unit
) {
    val palette = LocalOmniSaveBoardPalette.current
    var showMergePanel by remember { mutableStateOf(false) }
    var mergeFolderA by remember(folders) { mutableStateOf(folders.firstOrNull()) }
    var mergeFolderB by remember(folders) { mutableStateOf(folders.getOrNull(1)) }
    var folderADropdown by remember { mutableStateOf(false) }
    var folderBDropdown by remember { mutableStateOf(false) }

    ModalDrawerSheet(
        modifier = Modifier.width(310.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Folders & Projects",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier.testTag("close_folders_drawer_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close folders drawer")
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCreateFolderClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("drawer_new_folder_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Folder", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showMergePanel = !showMergePanel },
                    enabled = folders.size >= 2,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("drawer_merge_projects_toggle")
                ) {
                    Icon(Icons.Filled.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Merge", maxLines = 1)
                }
            }

            if (showMergePanel && folders.size >= 2) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = palette.threadColor.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, palette.threadColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Merge Projects (Red Thread)",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.threadColor
                        )
                        Text(
                            text = "Link two folders so their pinned items connect with visual red threads on the board.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Picker A
                        Box {
                            OutlinedButton(
                                onClick = { folderADropdown = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(mergeFolderA?.name ?: "Select Folder A", maxLines = 1)
                            }
                            DropdownMenu(
                                expanded = folderADropdown,
                                onDismissRequest = { folderADropdown = false }
                            ) {
                                folders.forEach { f ->
                                    DropdownMenuItem(
                                        text = { Text(f.name) },
                                        onClick = {
                                            mergeFolderA = f
                                            folderADropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        // Picker B
                        Box {
                            OutlinedButton(
                                onClick = { folderBDropdown = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(mergeFolderB?.name ?: "Select Folder B", maxLines = 1)
                            }
                            DropdownMenu(
                                expanded = folderBDropdown,
                                onDismissRequest = { folderBDropdown = false }
                            ) {
                                folders.forEach { f ->
                                    DropdownMenuItem(
                                        text = { Text(f.name) },
                                        onClick = {
                                            mergeFolderB = f
                                            folderBDropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        val canMerge = mergeFolderA != null && mergeFolderB != null &&
                            mergeFolderA?.id != mergeFolderB?.id
                        Button(
                            onClick = {
                                val a = mergeFolderA ?: return@Button
                                val b = mergeFolderB ?: return@Button
                                onMergeFolders(a.id, b.id)
                            },
                            enabled = canMerge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_merge_projects_btn")
                        ) {
                            Text("Link with Red Thread")
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    DrawerFolderRow(
                        name = "All Items",
                        count = entries.size,
                        color = MaterialTheme.colorScheme.primary,
                        isSelected = selectedFolderId == null,
                        onClick = {
                            onSelectFolder(null)
                            onCloseDrawer()
                        },
                        onDelete = null
                    )
                }
                item {
                    DrawerFolderRow(
                        name = "Unfiled",
                        count = entries.count { it.folderId == null },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        isSelected = selectedFolderId == -1L,
                        onClick = {
                            onSelectFolder(-1L)
                            onCloseDrawer()
                        },
                        onDelete = null
                    )
                }

                items(folders, key = { it.id }) { folder ->
                    val count = entries.count { it.folderId == folder.id }
                    DrawerFolderRow(
                        name = folder.name,
                        count = count,
                        color = Color(folder.colorHex),
                        isSelected = selectedFolderId == folder.id,
                        onClick = {
                            onSelectFolder(folder.id)
                            onCloseDrawer()
                        },
                        onDelete = { onDeleteFolder(folder) }
                    )
                }

                if (merges.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Linked Red-Thread Projects",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.threadColor
                        )
                        Spacer(Modifier.height(6.dp))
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
    }
}

@Composable
private fun DrawerFolderRow(
    name: String,
    count: Int,
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isSelected) color.copy(alpha = 0.14f) else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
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
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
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
