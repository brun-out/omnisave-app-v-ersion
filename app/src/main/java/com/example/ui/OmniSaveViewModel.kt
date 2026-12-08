package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.OmniSaveRepository
import com.example.data.local.ArchiveEntryEntity
import com.example.data.local.EntryRevisionEntity
import com.example.data.local.FolderEntity
import com.example.data.local.OmniSaveDatabase
import com.example.data.local.ProjectMergeEntity
import com.example.data.model.AccentPalette
import com.example.data.model.BoardThemeMode
import com.example.data.model.EntryType
import com.example.data.model.WorkspacePreferences
import com.example.data.preferences.WorkspacePreferencesStore
import com.example.service.FileVaultManager
import com.example.service.OcrTaggingEngine
import com.example.service.OgMetadataFetcher
import com.example.service.ZipBackupExporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class EntryFilterChip(val label: String, val entryType: EntryType? = null) {
    ALL("All"),
    STARRED("Starred"),
    NOTE("Notes", EntryType.NOTE),
    AI_CHAT("AI Chats", EntryType.AI_CHAT),
    PROMPT("Prompts", EntryType.PROMPT),
    LINK("Links", EntryType.LINK),
    IMAGE("Images", EntryType.IMAGE),
    PDF("PDFs", EntryType.PDF),
    MARKDOWN("Markdown", EntryType.MARKDOWN),
    DOCUMENT("Docs", EntryType.DOCUMENT)
}

data class OmniSaveUiState(
    val entries: List<ArchiveEntryEntity> = emptyList(),
    val filteredEntries: List<ArchiveEntryEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val merges: List<ProjectMergeEntity> = emptyList(),
    val allUsedTags: List<String> = emptyList(),
    val preferences: WorkspacePreferences = WorkspacePreferences(),
    val searchQuery: String = "",
    val activeTypeFilter: EntryFilterChip = EntryFilterChip.ALL,
    val selectedFolderId: Long? = null, // null = All, -1L = Unfiled
    val showPinnedOnly: Boolean = true,
    val selectedEntryForDetail: ArchiveEntryEntity? = null,
    val statusMessage: String? = null,
    val isExportingZip: Boolean = false
)

class OmniSaveViewModel(application: Application) : AndroidViewModel(application) {

    private val database = OmniSaveDatabase.getInstance(application)
    private val prefsStore = WorkspacePreferencesStore(application)
    val fileVaultManager = FileVaultManager(application)
    private val ogFetcher = OgMetadataFetcher()
    private val ocrEngine = OcrTaggingEngine(application, fileVaultManager)
    private val zipExporter = ZipBackupExporter(application)

    private val repository = OmniSaveRepository(
        database = database,
        prefsStore = prefsStore,
        fileVaultManager = fileVaultManager,
        ogFetcher = ogFetcher,
        ocrEngine = ocrEngine,
        zipExporter = zipExporter
    )

    private val searchQueryFlow = MutableStateFlow("")
    private val activeFilterChipFlow = MutableStateFlow(EntryFilterChip.ALL)
    private val selectedFolderIdFlow = MutableStateFlow<Long?>(null)
    private val showPinnedOnlyFlow = MutableStateFlow(true)
    private val selectedDetailEntryIdFlow = MutableStateFlow<Long?>(null)
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val isExportingZipFlow = MutableStateFlow(false)

    private data class FilterInputs(
        val query: String,
        val chip: EntryFilterChip,
        val folderId: Long?,
        val pinnedOnly: Boolean,
        val detailId: Long?,
        val statusMsg: String?,
        val exporting: Boolean
    )

    private val searchAndFilterFlow = combine(
        searchQueryFlow,
        activeFilterChipFlow,
        selectedFolderIdFlow,
        showPinnedOnlyFlow
    ) { query, chip, folderId, pinnedOnly ->
        Triple(query, chip, folderId to pinnedOnly)
    }

    private val filterInputsFlow = combine(
        searchAndFilterFlow,
        selectedDetailEntryIdFlow,
        statusMessageFlow,
        isExportingZipFlow
    ) { firstGroup, detailId, statusMsg, exporting ->
        FilterInputs(
            query = firstGroup.first,
            chip = firstGroup.second,
            folderId = firstGroup.third.first,
            pinnedOnly = firstGroup.third.second,
            detailId = detailId,
            statusMsg = statusMsg,
            exporting = exporting
        )
    }

    val uiState: StateFlow<OmniSaveUiState> = combine(
        repository.entriesFlow,
        repository.foldersFlow,
        repository.mergesFlow,
        repository.preferencesFlow,
        filterInputsFlow
    ) { entries, folders, merges, prefs, filters ->
        val usedTags = entries
            .flatMap { it.tagsCsv.split(",") }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()

        val q = filters.query.trim().lowercase()
        val filtered = entries.filter { entry ->
            val matchesPin = if (filters.pinnedOnly) entry.isPinned else true
            val matchesFolder = when (filters.folderId) {
                null -> true
                -1L -> entry.folderId == null
                else -> entry.folderId == filters.folderId
            }
            val matchesChip = when (filters.chip) {
                EntryFilterChip.ALL -> true
                EntryFilterChip.STARRED -> entry.isStarred
                else -> entry.type == filters.chip.entryType?.name
            }
            val matchesQuery = if (q.isEmpty()) {
                true
            } else {
                entry.title.lowercase().contains(q) ||
                    entry.content.lowercase().contains(q) ||
                    entry.tagsCsv.lowercase().contains(q) ||
                    entry.ocrExtractedText.lowercase().contains(q) ||
                    (entry.ogTitle?.lowercase()?.contains(q) == true) ||
                    (entry.ogDescription?.lowercase()?.contains(q) == true) ||
                    (entry.url?.lowercase()?.contains(q) == true)
            }
            matchesPin && matchesFolder && matchesChip && matchesQuery
        }

        val detailEntry = filters.detailId?.let { id -> entries.firstOrNull { it.id == id } }

        OmniSaveUiState(
            entries = entries,
            filteredEntries = filtered,
            folders = folders,
            merges = merges,
            allUsedTags = usedTags,
            preferences = prefs,
            searchQuery = filters.query,
            activeTypeFilter = filters.chip,
            selectedFolderId = filters.folderId,
            showPinnedOnly = filters.pinnedOnly,
            selectedEntryForDetail = detailEntry,
            statusMessage = filters.statusMsg,
            isExportingZip = filters.exporting
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = OmniSaveUiState()
    )

    fun observeRevisions(entryId: Long): Flow<List<EntryRevisionEntity>> =
        repository.observeRevisions(entryId)

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun setActiveTypeFilter(chip: EntryFilterChip) {
        activeFilterChipFlow.value = chip
    }

    fun setSelectedFolderId(folderId: Long?) {
        selectedFolderIdFlow.value = folderId
    }

    fun setShowPinnedOnly(pinnedOnly: Boolean) {
        showPinnedOnlyFlow.value = pinnedOnly
    }

    fun openEntryDetail(entryId: Long) {
        selectedDetailEntryIdFlow.value = entryId
    }

    fun closeEntryDetail() {
        selectedDetailEntryIdFlow.value = null
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    fun postStatusMessage(msg: String) {
        statusMessageFlow.value = msg
    }

    fun suggestTagsForInput(
        currentInput: String,
        selectedFolderId: Long?,
        entryType: EntryType
    ): List<String> {
        val state = uiState.value
        val folder = selectedFolderId?.let { id -> state.folders.firstOrNull { it.id == id } }
        return ocrEngine.suggestContextTags(
            currentInput = currentInput,
            existingUsedTags = state.allUsedTags,
            selectedFolder = folder,
            entryType = entryType
        )
    }

    fun createFolder(name: String, colorHex: Long) {
        viewModelScope.launch {
            val id = repository.createFolder(name, colorHex)
            if (id > 0) {
                statusMessageFlow.value = "Folder \"$name\" created"
            }
        }
    }

    fun deleteFolder(folder: FolderEntity) {
        viewModelScope.launch {
            if (selectedFolderIdFlow.value == folder.id) {
                selectedFolderIdFlow.value = null
            }
            repository.deleteFolder(folder.id)
            statusMessageFlow.value = "Deleted folder \"${folder.name}\""
        }
    }

    fun mergeFolders(folderAId: Long, folderBId: Long) {
        viewModelScope.launch {
            repository.mergeFolders(folderAId, folderBId)
            statusMessageFlow.value = "Projects linked with red thread"
        }
    }

    fun unmergeFolders(mergeId: Long) {
        viewModelScope.launch {
            repository.unmergeFolders(mergeId)
            statusMessageFlow.value = "Project thread unlinked"
        }
    }

    fun createEntry(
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
    ) {
        viewModelScope.launch {
            repository.createEntry(
                type = type,
                title = title,
                content = content,
                rawUrl = rawUrl,
                importedUri = importedUri,
                manualFolderId = manualFolderId,
                manualTags = manualTags,
                pinToBoard = pinToBoard,
                starItem = starItem,
                noteColorIndex = noteColorIndex
            )
            statusMessageFlow.value = "Saved ${type.displayLabel} to OmniSave"
        }
    }

    fun updateEntryWithRevision(
        entryId: Long,
        newTitle: String,
        newContent: String,
        newTags: List<String>,
        newFolderId: Long?,
        summary: String = "Updated note"
    ) {
        viewModelScope.launch {
            repository.updateEntryWithRevision(
                entryId = entryId,
                newTitle = newTitle,
                newContent = newContent,
                newTags = newTags,
                newFolderId = newFolderId,
                revisionSummary = summary
            )
            statusMessageFlow.value = "Saved new version"
        }
    }

    fun restoreRevision(revision: EntryRevisionEntity) {
        viewModelScope.launch {
            repository.restoreRevision(revision)
            statusMessageFlow.value = "Restored v${revision.versionNumber}"
        }
    }

    fun togglePin(entry: ArchiveEntryEntity) {
        viewModelScope.launch {
            repository.togglePin(entry)
        }
    }

    fun toggleStar(entry: ArchiveEntryEntity) {
        viewModelScope.launch {
            repository.toggleStar(entry)
        }
    }

    fun updateEntryOffset(entryId: Long, offsetX: Float, offsetY: Float) {
        viewModelScope.launch {
            repository.updateEntryOffset(entryId, offsetX, offsetY)
        }
    }

    fun tidyPinboard() {
        viewModelScope.launch {
            repository.tidyPinboard()
            statusMessageFlow.value = "Pinboard tidied"
        }
    }

    fun deleteEntry(entry: ArchiveEntryEntity) {
        viewModelScope.launch {
            if (selectedDetailEntryIdFlow.value == entry.id) {
                selectedDetailEntryIdFlow.value = null
            }
            repository.deleteEntry(entry)
            statusMessageFlow.value = "Entry deleted"
        }
    }

    fun refreshLinkMetadata(entryId: Long) {
        viewModelScope.launch {
            statusMessageFlow.value = "Refreshing oEmbed / Open Graph preview..."
            val ok = repository.refreshLinkMetadata(entryId)
            statusMessageFlow.value = if (ok) "Link preview updated" else "Could not refresh link"
        }
    }

    fun setThemeMode(mode: BoardThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch {
            repository.setAccentPalette(palette)
        }
    }

    fun setPureBlackOled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPureBlackOled(enabled)
            if (enabled) {
                repository.setThemeMode(BoardThemeMode.HIGH_CONTRAST_DARK)
            }
        }
    }

    fun setPreferNativeApps(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPreferNativeApps(enabled)
        }
    }

    fun importWallpaper(uri: Uri) {
        viewModelScope.launch {
            val ok = repository.importAndSetWallpaper(uri)
            statusMessageFlow.value = if (ok) "Custom wallpaper applied" else "Could not load wallpaper"
        }
    }

    fun clearWallpaper() {
        viewModelScope.launch {
            repository.clearCustomWallpaper()
            statusMessageFlow.value = "Wallpaper cleared"
        }
    }

    fun setAutoOcrEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoOcrEnabled(enabled)
        }
    }

    fun setAutoCategorizeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoCategorizeEnabled(enabled)
        }
    }

    fun exportBackupZip(destinationUri: Uri) {
        viewModelScope.launch {
            isExportingZipFlow.value = true
            val result = repository.exportFullBackupZip(destinationUri)
            isExportingZipFlow.value = false
            result.onSuccess { summary ->
                statusMessageFlow.value =
                    "ZIP backup saved (${summary.entryCount} entries, ${summary.fileCount} files)"
            }.onFailure { err ->
                statusMessageFlow.value = "Backup failed: ${err.message ?: "Unknown error"}"
            }
        }
    }
}
