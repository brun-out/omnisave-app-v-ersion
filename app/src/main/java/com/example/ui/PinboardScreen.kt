package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DrawerSection
import com.example.data.model.EntryType
import com.example.service.SmartLaunchResult
import com.example.service.SmartLinkLauncher
import com.example.ui.components.AddEntryModal
import com.example.ui.components.ConfigureAppLockDialog
import com.example.ui.components.EntryDetailDialog
import com.example.ui.components.FolderMergeDialog
import com.example.ui.components.FoldersDrawerContent
import com.example.ui.components.MonographPreviewDialog
import com.example.ui.components.MonographSignInPromptDialog
import com.example.ui.components.MonographUpdatePasswordDialog
import com.example.ui.components.NewFolderDialog
import com.example.ui.components.OmniSaveLogoMark
import com.example.ui.components.PinboardBackgroundLayer
import com.example.ui.components.PinnedArchiveCard
import com.example.ui.components.RedThreadOverlay
import com.example.ui.components.RemoteMonographPreviewDialog
import com.example.ui.components.UnlockEntryDialog
import com.example.ui.theme.LocalOmniSaveBoardPalette
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PinboardScreen(
    state: OmniSaveUiState,
    viewModel: OmniSaveViewModel,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val suppressPickerLock = com.example.ui.components.LocalPickerLockSuppressor.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showMergeFoldersDialog by remember { mutableStateOf(false) }
    var showCreateTagDialog by remember { mutableStateOf(false) }
    var newTagInput by remember { mutableStateOf("") }
    var tagPendingDelete by remember { mutableStateOf<String?>(null) }
    var showAddEntryModal by remember { mutableStateOf(false) }
    var addEntryInitialType by remember { mutableStateOf(EntryType.NOTE) }

    val noteImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importNotesFromUris(uris)
    }

    val zipBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.exportBackupZip(uri)
    }

    LaunchedEffect(state.statusMessage, state.selectedEntryForDetail == null) {
        if (state.selectedEntryForDetail == null) {
            val msg = state.statusMessage
            if (!msg.isNullOrBlank()) {
                snackbarHostState.showSnackbar(msg)
                viewModel.clearStatusMessage()
            }
        }
    }

    val openUrlSmart: (String) -> Unit = { url ->
        when (val result = SmartLinkLauncher.openLink(context, url, state.preferences.preferNativeApps)) {
            is SmartLaunchResult.Failed -> viewModel.postStatusMessage(result.reason)
            else -> Unit
        }
    }

    val cardPinPositionsRoot = remember { mutableStateMapOf<Long, Offset>() }
    var boardOriginRoot by remember { mutableStateOf(Offset.Zero) }
    val staggeredGridState = rememberLazyStaggeredGridState()

    LaunchedEffect(state.entries) {
        val activePinnedIds = state.entries
            .asSequence()
            .filter { it.isPinned && !it.isTrashed && !it.isArchived }
            .map { it.id }
            .toSet()
        cardPinPositionsRoot.keys.retainAll(activePinnedIds)
    }

    val mergedFolderIds = remember(state.merges) {
        state.merges.flatMap { listOf(it.folderAId, it.folderBId) }.toSet()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            FoldersDrawerContent(
                folders = state.folders,
                entries = state.entries,
                merges = state.merges,
                activeSection = state.activeSection,
                sectionCounts = state.sectionCounts,
                selectedFolderId = state.selectedFolderId,
                onSelectSection = { viewModel.selectDrawerSection(it) },
                onSelectFolder = { viewModel.setSelectedFolderId(it) },
                onCreateFolder = { name, colorHex -> viewModel.createFolder(name, colorHex) },
                onRenameFolder = { folder, newName -> viewModel.renameFolder(folder, newName) },
                onDeleteFolder = { viewModel.deleteFolder(it) },
                onUnmergeFolders = { viewModel.unmergeFolders(it) },
                onOpenMergeFoldersDialog = { showMergeFoldersDialog = true },
                onImportNotesClick = {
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
                onExportZipClick = {
                    suppressPickerLock()
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                    zipBackupLauncher.launch("OmniSave_Backup_$stamp.zip")
                },
                onOpenSettingsClick = onOpenSettings,
                onCloseDrawer = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        Scaffold(
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 86.dp)
                )
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                PinboardBackgroundLayer(
                    preferences = state.preferences,
                    fileVaultManager = viewModel.fileVaultManager
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    val boardPalette = LocalOmniSaveBoardPalette.current

                    // Phase 1 Minimalist Home Header: ONLY Search Bar (with embedded Drawer Menu button) + Tag Filter Pills
                    Surface(
                        color = boardPalette.surfaceGlassColor,
                        tonalElevation = if (boardPalette.isPureBlackOled || boardPalette.isWallpaperDarkGlass) 0.dp else 3.dp,
                        shadowElevation = if (boardPalette.isPureBlackOled || boardPalette.isWallpaperDarkGlass) 0.dp else 3.dp,
                        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = boardPalette.hairlineBorderColor,
                            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = state.searchQuery,
                                onValueChange = { viewModel.setSearchQuery(it) },
                                placeholder = {
                                    Text(
                                        text = if (state.activeSection == DrawerSection.NOTES) {
                                            "Search notes, tables, tags, বাংলা..."
                                        } else {
                                            "Search ${state.activeSection.label.lowercase()}..."
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("top_menu_drawer_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Menu,
                                            contentDescription = "Open navigation menu",
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                },
                                trailingIcon = {
                                    if (state.searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { viewModel.setSearchQuery("") },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(28.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.44f),
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = boardPalette.hairlineBorderColor
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("global_search_input")
                            )

                            // Tag Filter Pills Row (+ optional active section/folder pill when viewing non-default view)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .testTag("home_tag_filter_row"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TagFilterPill(
                                    label = "All",
                                    selected = state.selectedTag == null,
                                    onClick = { viewModel.setSelectedTag(null) },
                                    testTag = "tag_pill_all"
                                )

                                // Manual Tag Creation "+" icon colored dynamically in active theme (e.g. Halo Blue)
                                Surface(
                                    onClick = {
                                        newTagInput = ""
                                        showCreateTagDialog = true
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .minimumInteractiveComponentSize()
                                        .border(
                                            width = 1.5.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = CircleShape
                                        )
                                        .testTag("add_manual_tag_btn")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "Create new tag",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                if (state.activeSection != DrawerSection.NOTES) {
                                    ActiveScopeDismissiblePill(
                                        label = state.activeSection.label,
                                        onClear = { viewModel.selectDrawerSection(DrawerSection.NOTES) }
                                    )
                                }

                                if (state.activeSection == DrawerSection.TRASH && state.filteredEntries.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.errorContainer)
                                            .clickable { viewModel.emptyTrash() }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                            .testTag("empty_trash_btn"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteSweep,
                                            contentDescription = "Empty Trash",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Empty Trash",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }

                                val selectedFolderName = when (state.selectedFolderId) {
                                    null -> null
                                    -1L -> "Unfiled"
                                    else -> state.folders.firstOrNull { it.id == state.selectedFolderId }?.name
                                }
                                if (!selectedFolderName.isNullOrBlank()) {
                                    ActiveScopeDismissiblePill(
                                        label = selectedFolderName,
                                        onClear = { viewModel.setSelectedFolderId(null) }
                                    )
                                }

                                state.allUsedTags.forEach { tag ->
                                    val isSelected = state.selectedTag.equals(tag, ignoreCase = true)
                                    TagFilterPill(
                                        label = "#$tag",
                                        selected = isSelected,
                                        onClick = { viewModel.toggleTagFilter(tag) },
                                        testTag = "tag_pill_$tag",
                                        onDelete = { tagPendingDelete = tag },
                                        deleteTestTag = "delete_tag_btn_$tag"
                                    )
                                }
                            }
                        }
                    }

                    // Pinboard Preview Area + Red Thread Overlay
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                boardOriginRoot = coords.positionInRoot()
                            }
                    ) {
                        val columns = when {
                            maxWidth >= 900.dp -> 4
                            maxWidth >= 600.dp -> 3
                            else -> 2
                        }

                        if (state.filteredEntries.isEmpty()) {
                            PinboardEmptyState(
                                activeSection = state.activeSection,
                                hasAnyEntries = state.entries.isNotEmpty(),
                                onQuickAdd = { type ->
                                    addEntryInitialType = type
                                    showAddEntryModal = true
                                },
                                onResetFilters = {
                                    viewModel.setSearchQuery("")
                                    viewModel.setSelectedTag(null)
                                    viewModel.setActiveTypeFilter(EntryFilterChip.ALL)
                                    viewModel.setSelectedFolderId(null)
                                    viewModel.setShowPinnedOnly(false)
                                    viewModel.selectDrawerSection(DrawerSection.NOTES)
                                }
                            )
                        } else {
                            val visibleIds = remember(staggeredGridState.layoutInfo.visibleItemsInfo) {
                                staggeredGridState.layoutInfo.visibleItemsInfo
                                    .mapNotNull { it.key as? Long }
                                    .toSet()
                            }
                            val visiblePinEntries = remember(state.filteredEntries, visibleIds) {
                                state.filteredEntries.filter { it.id in visibleIds }
                            }

                            Box(modifier = Modifier.fillMaxSize()) {
                                LazyVerticalStaggeredGrid(
                                    columns = StaggeredGridCells.Fixed(columns),
                                    state = staggeredGridState,
                                    contentPadding = PaddingValues(
                                        start = 12.dp,
                                        end = 12.dp,
                                        top = 14.dp,
                                        bottom = 96.dp
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalItemSpacing = 16.dp,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("pinboard_staggered_grid")
                                ) {
                                    items(
                                        items = state.filteredEntries,
                                        key = { it.id }
                                    ) { entry ->
                                        val folder = entry.folderId?.let { fid ->
                                            state.folders.firstOrNull { it.id == fid }
                                        }
                                        val entryType = EntryType.fromName(entry.type)
                                        val isThreadConnected = entry.isPinned &&
                                            !entry.isTrashed &&
                                            !entry.isArchived &&
                                            entry.folderId != null &&
                                            entry.folderId in mergedFolderIds
                                        val isEntryUnlocked = entry.id in state.unlockedEntryIds

                                        PinnedArchiveCard(
                                            entry = entry,
                                            folder = folder,
                                            isConnectedByThread = isThreadConnected,
                                            isEntryUnlockedInSession = isEntryUnlocked,
                                            fileVaultManager = viewModel.fileVaultManager,
                                            onCardClick = {
                                                if (entry.isLocked && !isEntryUnlocked) {
                                                    viewModel.openEntryOrPromptUnlock(entry)
                                                } else if (state.activeSection == DrawerSection.MONOGRAPHS && !entry.monographUrl.isNullOrBlank()) {
                                                    viewModel.openMonographPreview(entry.id)
                                                } else if (entryType == EntryType.LINK && !entry.url.isNullOrBlank()) {
                                                    openUrlSmart(entry.url)
                                                } else {
                                                    viewModel.openEntryOrPromptUnlock(entry)
                                                }
                                            },
                                            onInspectClick = { viewModel.openEntryOrPromptUnlock(entry) },
                                            onTogglePin = { viewModel.togglePin(entry) },
                                            onToggleStar = { viewModel.toggleStar(entry) },
                                            onRestoreFromTrash = if (entry.isTrashed) {
                                                { viewModel.restoreFromTrash(entry) }
                                            } else null,
                                            onDeleteForever = if (entry.isTrashed) {
                                                { viewModel.deleteEntryPermanently(entry) }
                                            } else null,
                                            onDragOffsetCommit = { ox, oy ->
                                                viewModel.updateEntryOffset(entry.id, ox, oy)
                                            },
                                            onPinPositionMeasured = { id, pos ->
                                                cardPinPositionsRoot[id] = pos
                                            }
                                        )
                                    }
                                }

                                if (state.activeSection == DrawerSection.NOTES) {
                                    RedThreadOverlay(
                                        entries = visiblePinEntries,
                                        merges = state.merges,
                                        cardPinPositionsRoot = cardPinPositionsRoot,
                                        overlayRootOrigin = boardOriginRoot,
                                        modifier = Modifier.matchParentSize()
                                    )
                                }
                            }
                        }
                    }
                }

                // Fixed Floating Circular "+" Add Button anchored at Bottom-Center in active theme color
                FloatingActionButton(
                    onClick = {
                        addEntryInitialType = EntryType.NOTE
                        showAddEntryModal = true
                    },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 18.dp)
                        .size(58.dp)
                        .testTag("fab_add_entry_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Create new entry",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }

    if (showCreateTagDialog) {
        AlertDialog(
            onDismissRequest = { showCreateTagDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Tag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Create New Tag") },
            text = {
                val sanitizedPreview = newTagInput.trim().removePrefix("#").replace(",", " ").trim()
                OutlinedTextField(
                    value = newTagInput,
                    onValueChange = { newTagInput = it },
                    singleLine = true,
                    label = { Text("Tag name") },
                    placeholder = { Text("e.g. research, বাংলা, halo") },
                    prefix = { Text("#") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (sanitizedPreview.isNotBlank()) {
                                viewModel.createManualTag(sanitizedPreview)
                                showCreateTagDialog = false
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_tag_name_input")
                )
            },
            confirmButton = {
                val canSave = newTagInput.trim().removePrefix("#").replace(",", " ").trim().isNotBlank()
                Button(
                    onClick = {
                        viewModel.createManualTag(newTagInput)
                        showCreateTagDialog = false
                    },
                    enabled = canSave,
                    modifier = Modifier.testTag("confirm_create_manual_tag_btn")
                ) {
                    Text("Add Tag")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateTagDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    tagPendingDelete?.let { pendingTag ->
        AlertDialog(
            onDismissRequest = { tagPendingDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete Tag") },
            text = {
                Text("Delete \"#$pendingTag\"? It will be removed from the tag bar and from all notes.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteManualTag(pendingTag)
                        tagPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_manual_tag_btn")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { tagPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showNewFolderDialog) {
        NewFolderDialog(
            onDismiss = { showNewFolderDialog = false },
            onCreate = { name, colorHex -> viewModel.createFolder(name, colorHex) }
        )
    }

    if (showMergeFoldersDialog) {
        FolderMergeDialog(
            folders = state.folders,
            entries = state.entries,
            merges = state.merges,
            onDismiss = { showMergeFoldersDialog = false },
            onCombineMultipleFolders = { selectedIds, targetId, newName, newColor, deleteSources ->
                viewModel.combineMultipleFolders(
                    selectedFolderIds = selectedIds,
                    targetFolderId = targetId,
                    newMergedFolderName = newName,
                    newMergedFolderColorHex = newColor,
                    deleteSourcesAfterMerge = deleteSources
                )
            },
            onLinkMultipleFolders = { ids -> viewModel.linkMultipleFolders(ids) },
            onUnlinkRedThread = { mergeId -> viewModel.unmergeFolders(mergeId) },
            onOpenNewFolder = { showNewFolderDialog = true }
        )
    }

    if (showAddEntryModal) {
        AddEntryModal(
            folders = state.folders,
            initialEntryType = addEntryInitialType,
            initialFolderId = state.selectedFolderId?.takeIf { it > 0L },
            availableTags = state.allUsedTags,
            onDismiss = { showAddEntryModal = false },
            onSave = { type, title, content, rawUrl, uri, folderId, tags, pin, star, colorIdx ->
                viewModel.createEntry(
                    type = type,
                    title = title,
                    content = content,
                    rawUrl = rawUrl,
                    importedUri = uri,
                    manualFolderId = folderId,
                    manualTags = tags,
                    pinToBoard = pin,
                    starItem = star,
                    noteColorIndex = colorIdx
                )
            }
        )
    }

    state.pendingUnlockEntry?.let { lockedEntry ->
        UnlockEntryDialog(
            entryTitle = lockedEntry.title,
            authType = state.preferences.appLockAuthType,
            pinLength = state.preferences.appLockPinLength,
            lockoutRemainingSeconds = state.lockoutRemainingSeconds,
            cooldownEnabled = state.preferences.appLockCooldownEnabled,
            onDismiss = { viewModel.dismissUnlockEntryPrompt() },
            onUnlockAttempt = { secret, onResult ->
                viewModel.unlockPendingEntry(secret, onResult)
            }
        )
    }

    if (state.pendingLockSetupEntryId != null) {
        ConfigureAppLockDialog(
            isUpdatingExisting = false,
            initialAuthType = state.preferences.appLockAuthType,
            initialPinLength = state.preferences.appLockPinLength,
            subtitleOverride = "Set a PIN or password first so OmniSave can lock this note.",
            onDismiss = { viewModel.dismissLockSetupPrompt() },
            onConfirmCredential = { secret, authType ->
                viewModel.setAppLockCredential(secret, authType)
            }
        )
    }

    state.previewingMonographEntry?.let { monoEntry ->
        MonographPreviewDialog(
            entry = monoEntry,
            onVerifyPassword = { candidate -> viewModel.verifyMonographPassword(monoEntry, candidate) },
            onCheckExpired = { viewModel.checkAndExpireMonographIfNeeded(monoEntry) },
            onDismiss = { viewModel.closeMonographPreview() }
        )
    }

    state.selectedEntryForDetail?.let { detailEntry ->
        EntryDetailDialog(
            entry = detailEntry,
            folders = state.folders,
            revisionsFlow = viewModel.observeRevisions(detailEntry.id),
            fileVaultManager = viewModel.fileVaultManager,
            statusMessage = state.statusMessage,
            onClearStatusMessage = { viewModel.clearStatusMessage() },
            onClose = { viewModel.closeEntryDetail() },
            onSaveEdit = { newTitle, newContent, newTags, newFolderId ->
                viewModel.updateEntryWithRevision(
                    entryId = detailEntry.id,
                    newTitle = newTitle,
                    newContent = newContent,
                    newTags = newTags,
                    newFolderId = newFolderId
                )
            },
            onRestoreRevision = { rev -> viewModel.restoreRevision(rev) },
            onTogglePin = { viewModel.togglePin(detailEntry) },
            onToggleStar = { viewModel.toggleStar(detailEntry) },
            onToggleLock = { viewModel.toggleEntryLocked(detailEntry) },
            onSetReminder = { reminderAt -> viewModel.setReminder(detailEntry.id, reminderAt) },
            onPublishMonograph = { pwdEnabled, pwd, mode ->
                viewModel.publishMonograph(detailEntry.id, pwdEnabled, pwd, mode)
            },
            onUpdateMonograph = { newTitle, newContent, newTags, newFolderId ->
                viewModel.saveEditAndUpdateMonograph(
                    entryId = detailEntry.id,
                    newTitle = newTitle,
                    newContent = newContent,
                    newTags = newTags,
                    newFolderId = newFolderId
                )
            },
            onUnpublishMonograph = { viewModel.unpublishMonograph(detailEntry.id) },
            onPreviewMonograph = { viewModel.openMonographPreview(detailEntry.id) },
            onToggleArchive = { viewModel.setArchived(detailEntry, !detailEntry.isArchived) },
            onMoveToTrash = { viewModel.moveToTrash(detailEntry) },
            onRestoreFromTrash = { viewModel.restoreFromTrash(detailEntry) },
            onDeleteForever = { viewModel.deleteEntryPermanently(detailEntry) },
            onOpenUrlInNewWindow = openUrlSmart,
            onRefreshLinkPreview = { viewModel.refreshLinkMetadata(detailEntry.id) },
            onMessage = { viewModel.postStatusMessage(it) },
            isPublishingMonograph = state.isPublishingMonograph
        )
    }

    if (state.pendingMonographSignInAction != null) {
        MonographSignInPromptDialog(
            currentSignedInEmail = state.cloudAuthUser?.email,
            onAuthSuccess = { viewModel.completePendingMonographSignIn() },
            onAuthError = { msg -> viewModel.postStatusMessage(msg) },
            onDismiss = { viewModel.dismissPendingMonographSignIn() }
        )
    }

    if (state.pendingMonographPasswordAction != null) {
        MonographUpdatePasswordDialog(
            onConfirmPassword = { pwd -> viewModel.submitPendingMonographPassword(pwd) },
            onDismiss = { viewModel.dismissPendingMonographPassword() }
        )
    }

    state.remoteMonographPreview?.let { remoteState ->
        RemoteMonographPreviewDialog(
            previewState = remoteState,
            onDismiss = { consumeAfterView -> viewModel.closeRemoteMonographPreview(consumeAfterView) }
        )
    }
}

@Composable
private fun TagFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    onDelete: (() -> Unit)? = null,
    deleteTestTag: String? = null
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }

    Row(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(containerColor)
            .border(width = 1.dp, color = borderColor, shape = CircleShape)
            .clickable(onClick = onClick)
            .padding(
                start = 12.dp,
                end = if (onDelete != null) 2.dp else 12.dp
            )
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (!label.startsWith("#") && selected) {
            Icon(
                imageVector = Icons.Filled.Tag,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (onDelete != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(onClick = onDelete)
                    .padding(6.dp)
                    .let { mod ->
                        if (!deleteTestTag.isNullOrBlank()) mod.testTag(deleteTestTag) else mod
                    }
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete tag $label",
                    tint = contentColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveScopeDismissiblePill(
    label: String,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f), CircleShape)
            .clickable(onClick = onClear)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Clear filter $label",
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun PinboardEmptyState(
    activeSection: DrawerSection,
    hasAnyEntries: Boolean,
    onQuickAdd: (EntryType) -> Unit,
    onResetFilters: () -> Unit
) {
    val palette = LocalOmniSaveBoardPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = palette.surfaceGlassColor,
            shape = RoundedCornerShape(18.dp),
            tonalElevation = if (palette.isPureBlackOled || palette.isWallpaperDarkGlass) 0.dp else 4.dp,
            shadowElevation = if (palette.isPureBlackOled || palette.isWallpaperDarkGlass) 0.dp else 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OmniSaveLogoMark(size = 52.dp)
                Text(
                    text = when {
                        activeSection != DrawerSection.NOTES -> "No entries in ${activeSection.label}"
                        hasAnyEntries -> "No items match your active filters"
                        else -> "Your OmniSave Pinboard is ready"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        activeSection != DrawerSection.NOTES ->
                            "Entries added or moved to ${activeSection.label} will appear here automatically."
                        hasAnyEntries ->
                            "Try clearing your search or selecting All tags to view all active items."
                        else ->
                            "Tap + to capture sticky notes, Markdown tables, PDFs, Word docs, links, or বাংলা notes."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hasAnyEntries || activeSection != DrawerSection.NOTES) {
                    Button(onClick = onResetFilters) {
                        Text("Return to Notes Pinboard")
                    }
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { onQuickAdd(EntryType.NOTE) }) {
                            Text("+ Sticky Note")
                        }
                        OutlinedButton(onClick = { onQuickAdd(EntryType.MARKDOWN) }) {
                            Text("+ Markdown Table")
                        }
                        OutlinedButton(onClick = { onQuickAdd(EntryType.LINK) }) {
                            Text("+ Link Card")
                        }
                        OutlinedButton(onClick = { onQuickAdd(EntryType.PDF) }) {
                            Text("+ PDF / Doc")
                        }
                    }
                }
            }
        }
    }
}
