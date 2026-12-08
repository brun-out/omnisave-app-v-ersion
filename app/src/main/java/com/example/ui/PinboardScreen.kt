package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ArchiveEntryEntity
import com.example.data.model.EntryType
import com.example.service.SmartLaunchResult
import com.example.service.SmartLinkLauncher
import com.example.ui.components.AddEntryModal
import com.example.ui.components.EntryDetailDialog
import com.example.ui.components.FoldersDrawerContent
import com.example.ui.components.NewFolderDialog
import com.example.ui.components.OmniSaveBrandSticker
import com.example.ui.components.PinboardBackgroundLayer
import com.example.ui.components.PinnedArchiveCard
import com.example.ui.components.RedThreadOverlay
import com.example.ui.components.ThemePopoverDropdown
import com.example.ui.theme.LocalOmniSaveBoardPalette
import kotlinx.coroutines.launch

@Composable
fun PinboardScreen(
    state: OmniSaveUiState,
    viewModel: OmniSaveViewModel,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showAddEntryModal by remember { mutableStateOf(false) }
    var addEntryInitialType by remember { mutableStateOf(EntryType.NOTE) }
    var showThemePopover by remember { mutableStateOf(false) }

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importWallpaper(uri)
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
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
                selectedFolderId = state.selectedFolderId,
                onSelectFolder = { viewModel.setSelectedFolderId(it) },
                onCreateFolderClick = { showNewFolderDialog = true },
                onDeleteFolder = { viewModel.deleteFolder(it) },
                onMergeFolders = { a, b -> viewModel.mergeFolders(a, b) },
                onUnmergeFolders = { viewModel.unmergeFolders(it) },
                onCloseDrawer = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Full-bleed Pinboard Atmosphere Layer
                PinboardBackgroundLayer(preferences = state.preferences)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // Top Header Bar: Mihon-inspired surface contrast + Floppy Logo + Actions
                    val boardPalette = LocalOmniSaveBoardPalette.current
                    Surface(
                        color = if (boardPalette.isPureBlackOled) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                        },
                        tonalElevation = if (boardPalette.isPureBlackOled) 0.dp else 4.dp,
                        shadowElevation = if (boardPalette.isPureBlackOled) 0.dp else 4.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                OmniSaveBrandSticker()

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    // Grouped: New Folder (+) right next to + Add Entry
                                    OutlinedButton(
                                        onClick = { showNewFolderDialog = true },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .height(38.dp)
                                            .testTag("top_new_folder_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CreateNewFolder,
                                            contentDescription = "New Folder",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("+", fontWeight = FontWeight.Bold)
                                    }

                                    Button(
                                        onClick = {
                                            addEntryInitialType = EntryType.NOTE
                                            showAddEntryModal = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .height(38.dp)
                                            .testTag("top_add_entry_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add Entry", maxLines = 1)
                                    }

                                    Box {
                                        IconButton(
                                            onClick = { showThemePopover = true },
                                            modifier = Modifier
                                                .size(38.dp)
                                                .testTag("top_theme_popover_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Palette,
                                                contentDescription = "Theme & pinboard background"
                                            )
                                        }
                                        ThemePopoverDropdown(
                                            expanded = showThemePopover,
                                            preferences = state.preferences,
                                            onDismiss = { showThemePopover = false },
                                            onSelectThemeMode = { viewModel.setThemeMode(it) },
                                            onSelectAccentPalette = { viewModel.setAccentPalette(it) },
                                            onTogglePureBlackOled = { viewModel.setPureBlackOled(it) },
                                            onPickCustomWallpaper = {
                                                wallpaperPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onClearCustomWallpaper = { viewModel.clearWallpaper() }
                                        )
                                    }

                                    IconButton(
                                        onClick = onOpenSettings,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .testTag("top_settings_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Settings,
                                            contentDescription = "Workspace Settings"
                                        )
                                    }
                                }
                            }

                            // Global Instant Search Bar (Mihon Pill Surface)
                            OutlinedTextField(
                                value = state.searchQuery,
                                onValueChange = { viewModel.setSearchQuery(it) },
                                placeholder = { Text("Search notes, OCR text, tags, URLs, বাংলা...") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Search, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (state.searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("global_search_input")
                            )

                            // Upper-left bar: Left slide-out Folders drawer trigger beside Tidy Pinboard + Pinned/All toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("upper_left_folders_drawer_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FolderOpen,
                                            contentDescription = "Open Folders drawer",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Folders (${state.folders.size})", style = MaterialTheme.typography.labelMedium)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            viewModel.tidyPinboard()
                                            scope.launch { staggeredGridState.animateScrollToItem(0) }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("tidy_pinboard_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoFixHigh,
                                            contentDescription = "Tidy Pinboard",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Tidy Pinboard", style = MaterialTheme.typography.labelMedium)
                                    }
                                }

                                TextButton(
                                    onClick = { viewModel.setShowPinnedOnly(!state.showPinnedOnly) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("toggle_pinned_archive_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (state.showPinnedOnly) "Pinned Only" else "All Archive",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }

                            // Horizontal Folder Slider (handles overflowing folders smoothly)
                            if (state.folders.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FolderSliderPill(
                                        label = "All",
                                        color = MaterialTheme.colorScheme.primary,
                                        selected = state.selectedFolderId == null,
                                        onClick = { viewModel.setSelectedFolderId(null) }
                                    )
                                    state.folders.forEach { folder ->
                                        FolderSliderPill(
                                            label = folder.name,
                                            color = Color(folder.colorHex),
                                            selected = state.selectedFolderId == folder.id,
                                            onClick = {
                                                viewModel.setSelectedFolderId(
                                                    if (state.selectedFolderId == folder.id) null else folder.id
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            // Quick Filter Chips by File Type
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                EntryFilterChip.entries.forEach { chip ->
                                    FilterChip(
                                        selected = state.activeTypeFilter == chip,
                                        onClick = { viewModel.setActiveTypeFilter(chip) },
                                        shape = CircleShape,
                                        label = { Text(chip.label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.height(30.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Main Visual Pinboard Area + Red Thread Canvas Overlay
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
                                hasAnyEntries = state.entries.isNotEmpty(),
                                onQuickAdd = { type ->
                                    addEntryInitialType = type
                                    showAddEntryModal = true
                                },
                                onResetFilters = {
                                    viewModel.setSearchQuery("")
                                    viewModel.setActiveTypeFilter(EntryFilterChip.ALL)
                                    viewModel.setSelectedFolderId(null)
                                    viewModel.setShowPinnedOnly(false)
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
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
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
                                            entry.folderId != null &&
                                            entry.folderId in mergedFolderIds

                                        PinnedArchiveCard(
                                            entry = entry,
                                            folder = folder,
                                            isConnectedByThread = isThreadConnected,
                                            fileVaultManager = viewModel.fileVaultManager,
                                            onCardClick = {
                                                if (entryType == EntryType.LINK && !entry.url.isNullOrBlank()) {
                                                    openUrlSmart(entry.url)
                                                } else {
                                                    viewModel.openEntryDetail(entry.id)
                                                }
                                            },
                                            onInspectClick = { viewModel.openEntryDetail(entry.id) },
                                            onTogglePin = { viewModel.togglePin(entry) },
                                            onToggleStar = { viewModel.toggleStar(entry) },
                                            onDragOffsetCommit = { ox, oy ->
                                                viewModel.updateEntryOffset(entry.id, ox, oy)
                                            },
                                            onPinPositionMeasured = { id, pos ->
                                                cardPinPositionsRoot[id] = pos
                                            }
                                        )
                                    }
                                }

                                // Visual Red Threads connecting visible pinned items from merged project folders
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
        }
    }

    if (showNewFolderDialog) {
        NewFolderDialog(
            onDismiss = { showNewFolderDialog = false },
            onCreate = { name, colorHex -> viewModel.createFolder(name, colorHex) }
        )
    }

    if (showAddEntryModal) {
        AddEntryModal(
            folders = state.folders,
            initialEntryType = addEntryInitialType,
            initialFolderId = state.selectedFolderId?.takeIf { it > 0L },
            suggestTags = { currentInput, folderId, type ->
                viewModel.suggestTagsForInput(currentInput, folderId, type)
            },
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

    state.selectedEntryForDetail?.let { detailEntry ->
        EntryDetailDialog(
            entry = detailEntry,
            folders = state.folders,
            revisionsFlow = viewModel.observeRevisions(detailEntry.id),
            fileVaultManager = viewModel.fileVaultManager,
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
            onDelete = { viewModel.deleteEntry(detailEntry) },
            onOpenUrlInNewWindow = openUrlSmart,
            onRefreshLinkPreview = { viewModel.refreshLinkMetadata(detailEntry.id) },
            onMessage = { viewModel.postStatusMessage(it) }
        )
    }
}

@Composable
private fun FolderSliderPill(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (selected) color.copy(alpha = 0.2f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            )
            .border(
                width = 1.dp,
                color = if (selected) color else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Icon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PinboardEmptyState(
    hasAnyEntries: Boolean,
    onQuickAdd: (EntryType) -> Unit,
    onResetFilters: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (hasAnyEntries) "No items match your active filters" else "Your OmniSave Pinboard is ready",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = if (hasAnyEntries) {
                        "Try clearing your search or switching to All Archive to view unpinned entries."
                    } else {
                        "Pin AI chats, custom prompts, YouTube/web links, images, PDFs, or UTF-8 Markdown notes (English & বাংলা)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hasAnyEntries) {
                    Button(onClick = onResetFilters) {
                        Text("Show All Archive Items")
                    }
                } else {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { onQuickAdd(EntryType.NOTE) }) {
                            Text("+ Sticky Note")
                        }
                        OutlinedButton(onClick = { onQuickAdd(EntryType.AI_CHAT) }) {
                            Text("+ AI Chat")
                        }
                        OutlinedButton(onClick = { onQuickAdd(EntryType.LINK) }) {
                            Text("+ Link Card")
                        }
                        OutlinedButton(onClick = { onQuickAdd(EntryType.IMAGE) }) {
                            Text("+ Image OCR")
                        }
                        OutlinedButton(onClick = { onQuickAdd(EntryType.PDF) }) {
                            Text("+ PDF")
                        }
                    }
                }
            }
        }
    }
}
