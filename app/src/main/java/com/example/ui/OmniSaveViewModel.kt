package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MonographPasswordRequiredException
import com.example.data.OmniSaveRepository
import com.example.data.PinVerifyOutcome
import com.example.data.local.ArchiveEntryEntity
import com.example.data.local.EntryRevisionEntity
import com.example.data.local.FolderEntity
import com.example.data.local.OmniSaveDatabase
import com.example.data.local.ProjectMergeEntity
import com.example.data.model.AccentPalette
import com.example.data.model.AppLockAuthType
import com.example.data.model.BoardThemeMode
import com.example.data.model.DrawerSection
import com.example.data.model.EntryType
import com.example.data.model.MonographSelfDestructMode
import com.example.data.model.WorkspacePreferences
import com.example.data.preferences.WorkspacePreferencesStore
import com.example.data.remote.CloudMonograph
import com.example.data.remote.CloudMonographRepository
import com.example.data.remote.MonographAuthPermissionException
import com.example.service.CloudAuthUser
import com.example.service.FileVaultManager
import com.example.service.NoteImportManager
import com.example.service.OcrTaggingEngine
import com.example.service.OgMetadataFetcher
import com.example.service.SecurityLockHelper
import com.example.service.ZipBackupExporter
import com.example.service.authUserFlow
import com.example.service.toCloudAuthUser
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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

data class DrawerSectionCounts(
    val notes: Int = 0,
    val favorites: Int = 0,
    val reminders: Int = 0,
    val monographs: Int = 0,
    val archive: Int = 0,
    val trash: Int = 0
)

sealed interface PendingMonographAction {
    data class Publish(
        val entryId: Long,
        val passwordEnabled: Boolean,
        val rawPassword: String,
        val selfDestructMode: MonographSelfDestructMode
    ) : PendingMonographAction

    data class UpdateEdit(
        val entryId: Long,
        val newTitle: String,
        val newContent: String,
        val newTags: List<String>,
        val newFolderId: Long?
    ) : PendingMonographAction

    data class UpdateSnapshot(val entryId: Long) : PendingMonographAction
    data class Unpublish(val entryId: Long) : PendingMonographAction
}

sealed interface PendingMonographPasswordAction {
    data class UpdateEdit(
        val entryId: Long,
        val newTitle: String,
        val newContent: String,
        val newTags: List<String>,
        val newFolderId: Long?
    ) : PendingMonographPasswordAction

    data class UpdateSnapshot(val entryId: Long) : PendingMonographPasswordAction

    data class PublishSettings(
        val entryId: Long,
        val passwordEnabled: Boolean,
        val selfDestructMode: MonographSelfDestructMode
    ) : PendingMonographPasswordAction
}

data class RemoteMonographPreviewState(
    val monograph: CloudMonograph? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class OmniSaveUiState(
    val entries: List<ArchiveEntryEntity> = emptyList(),
    val filteredEntries: List<ArchiveEntryEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val merges: List<ProjectMergeEntity> = emptyList(),
    val allUsedTags: List<String> = emptyList(),
    val preferences: WorkspacePreferences = WorkspacePreferences(),
    val activeSection: DrawerSection = DrawerSection.NOTES,
    val sectionCounts: DrawerSectionCounts = DrawerSectionCounts(),
    val searchQuery: String = "",
    val activeTypeFilter: EntryFilterChip = EntryFilterChip.ALL,
    val selectedTag: String? = null,
    val selectedFolderId: Long? = null,
    val showPinnedOnly: Boolean = false,
    val selectedEntryForDetail: ArchiveEntryEntity? = null,
    val pendingUnlockEntry: ArchiveEntryEntity? = null,
    val pendingLockSetupEntryId: Long? = null,
    val previewingMonographEntry: ArchiveEntryEntity? = null,
    val unlockedEntryIds: Set<Long> = emptySet(),
    val isVaultLocked: Boolean = false,
    val lockoutRemainingSeconds: Int = 0,
    val statusMessage: String? = null,
    val isExportingZip: Boolean = false,
    val isImportingNotes: Boolean = false,
    val cloudAuthUser: CloudAuthUser? = null,
    val isPublishingMonograph: Boolean = false,
    val pendingMonographSignInAction: PendingMonographAction? = null,
    val pendingMonographPasswordAction: PendingMonographPasswordAction? = null,
    val remoteMonographPreview: RemoteMonographPreviewState? = null,
    val preferencesLoaded: Boolean = false
)

class OmniSaveViewModel(application: Application) : AndroidViewModel(application) {

    private val database = OmniSaveDatabase.getInstance(application)
    private val prefsStore = WorkspacePreferencesStore(application)
    val fileVaultManager = FileVaultManager(application)
    private val ogFetcher = OgMetadataFetcher()
    private val ocrEngine = OcrTaggingEngine(application, fileVaultManager)
    private val zipExporter = ZipBackupExporter(application)
    private val noteImporter = NoteImportManager(application, fileVaultManager)
    private val cloudMonographRepository: CloudMonographRepository? = runCatching {
        if (FirebaseApp.getApps(application).isEmpty()) {
            FirebaseApp.initializeApp(application)
        }
        CloudMonographRepository(application)
    }.getOrNull()

    private val repository = OmniSaveRepository(
        database = database,
        prefsStore = prefsStore,
        fileVaultManager = fileVaultManager,
        ogFetcher = ogFetcher,
        ocrEngine = ocrEngine,
        zipExporter = zipExporter,
        noteImporter = noteImporter,
        cloudMonographRepository = cloudMonographRepository
    )

    private val activeSectionFlow = MutableStateFlow(DrawerSection.NOTES)
    private val searchQueryFlow = MutableStateFlow("")
    private val activeFilterChipFlow = MutableStateFlow(EntryFilterChip.ALL)
    private val selectedTagFlow = MutableStateFlow<String?>(null)
    private val selectedFolderIdFlow = MutableStateFlow<Long?>(null)
    private val showPinnedOnlyFlow = MutableStateFlow(false)
    private val selectedDetailEntryIdFlow = MutableStateFlow<Long?>(null)
    private val pendingUnlockEntryIdFlow = MutableStateFlow<Long?>(null)
    private val pendingLockSetupEntryIdFlow = MutableStateFlow<Long?>(null)
    private val previewingMonographEntryIdFlow = MutableStateFlow<Long?>(null)
    private val unlockedEntryIdsFlow = MutableStateFlow<Set<Long>>(emptySet())
    private val vaultLockedFlow = MutableStateFlow(false)
    private val lockoutRemainingSecondsFlow = MutableStateFlow(0)
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val isExportingZipFlow = MutableStateFlow(false)
    private val isImportingNotesFlow = MutableStateFlow(false)
    private val isPublishingMonographFlow = MutableStateFlow(false)
    private val pendingMonographSignInActionFlow = MutableStateFlow<PendingMonographAction?>(null)
    private val pendingMonographPasswordActionFlow = MutableStateFlow<PendingMonographPasswordAction?>(null)
    private val remoteMonographPreviewFlow = MutableStateFlow<RemoteMonographPreviewState?>(null)
    private val preferencesLoadedFlow = MutableStateFlow(false)
    private val cloudAuthUserFlow: Flow<CloudAuthUser?> = runCatching {
        Firebase.auth.authUserFlow()
    }.getOrElse { flowOf(null) }
    private val monographSessionPasswords = mutableMapOf<Long, String>()

    private var lastBackgroundedAt: Long = 0L
    private var suppressNextBackgroundLock: Boolean = false
    private var pendingIncomingIntent: Intent? = null

    init {
        viewModelScope.launch {
            try {
                val prefs = runCatching { repository.preferencesFlow.first() }.getOrNull()
                if (prefs != null && prefs.appLockEnabled && prefs.appLockOnLaunch) {
                    vaultLockedFlow.value = true
                }
            } finally {
                preferencesLoadedFlow.value = true
            }
            runCatching { repository.migratePlaintextDataToEncrypted() }
            val expiredCount = runCatching { repository.expireDueMonographs() }.getOrDefault(0)
            if (expiredCount > 0) {
                statusMessageFlow.value = "$expiredCount expired Monograph(s) unpublished"
            }
        }
        viewModelScope.launch {
            runCatching {
                repository.preferencesFlow.collectLatest { prefs ->
                    if (!prefs.appLockEnabled || !prefs.appLockCooldownEnabled) {
                        lockoutRemainingSecondsFlow.value = 0
                        return@collectLatest
                    }
                    while (true) {
                        val remaining = SecurityLockHelper.remainingCooldownSeconds(prefs.appLockoutUntilMs)
                        lockoutRemainingSecondsFlow.value = remaining
                        if (remaining <= 0) break
                        delay(500L)
                    }
                }
            }
        }
    }

    private data class NavigationFilterState(
        val activeSection: DrawerSection,
        val query: String,
        val chip: EntryFilterChip,
        val selectedTag: String?,
        val folderId: Long?,
        val pinnedOnly: Boolean
    )

    private data class ModalAndSecurityState(
        val detailId: Long?,
        val pendingUnlockId: Long?,
        val pendingLockSetupId: Long?,
        val previewMonographId: Long?,
        val unlockedIds: Set<Long>,
        val isVaultLocked: Boolean,
        val lockoutSeconds: Int,
        val statusMsg: String?,
        val isExporting: Boolean,
        val isImporting: Boolean
    )

    private val navigationFilterFlow = combine(
        combine(activeSectionFlow, searchQueryFlow, activeFilterChipFlow) { section, query, chip ->
            Triple(section, query, chip)
        },
        combine(selectedTagFlow, selectedFolderIdFlow, showPinnedOnlyFlow) { tag, folderId, pinnedOnly ->
            Triple(tag, folderId, pinnedOnly)
        }
    ) { (section, query, chip), (tag, folderId, pinnedOnly) ->
        NavigationFilterState(
            activeSection = section,
            query = query,
            chip = chip,
            selectedTag = tag,
            folderId = folderId,
            pinnedOnly = pinnedOnly
        )
    }

    private val modalSecurityFlow = combine(
        combine(
            selectedDetailEntryIdFlow,
            pendingUnlockEntryIdFlow,
            pendingLockSetupEntryIdFlow,
            previewingMonographEntryIdFlow,
            unlockedEntryIdsFlow
        ) { detailId, unlockId, lockSetupId, monoId, unlockedIds ->
            listOf(detailId, unlockId, lockSetupId, monoId, unlockedIds)
        },
        combine(
            vaultLockedFlow,
            lockoutRemainingSecondsFlow,
            statusMessageFlow,
            isExportingZipFlow,
            isImportingNotesFlow
        ) { locked, lockoutSecs, msg, exporting, importing ->
            listOf(locked, lockoutSecs, msg, exporting, importing)
        }
    ) { left, right ->
        @Suppress("UNCHECKED_CAST")
        ModalAndSecurityState(
            detailId = left[0] as Long?,
            pendingUnlockId = left[1] as Long?,
            pendingLockSetupId = left[2] as Long?,
            previewMonographId = left[3] as Long?,
            unlockedIds = left[4] as Set<Long>,
            isVaultLocked = right[0] as Boolean,
            lockoutSeconds = right[1] as Int,
            statusMsg = right[2] as String?,
            isExporting = right[3] as Boolean,
            isImporting = right[4] as Boolean
        )
    }

    private data class CloudMonographUiState(
        val authUser: CloudAuthUser?,
        val isPublishing: Boolean,
        val pendingSignInAction: PendingMonographAction?,
        val pendingPasswordAction: PendingMonographPasswordAction?,
        val remotePreview: RemoteMonographPreviewState?
    )

    private val cloudMonographUiFlow = combine(
        cloudAuthUserFlow,
        isPublishingMonographFlow,
        pendingMonographSignInActionFlow,
        pendingMonographPasswordActionFlow,
        remoteMonographPreviewFlow
    ) { authUser, isPublishing, pendingSignIn, pendingPwd, remotePreview ->
        CloudMonographUiState(
            authUser = authUser,
            isPublishing = isPublishing,
            pendingSignInAction = pendingSignIn,
            pendingPasswordAction = pendingPwd,
            remotePreview = remotePreview
        )
    }

    private data class CombinedAuxUiState(
        val nav: NavigationFilterState,
        val modal: ModalAndSecurityState,
        val cloud: CloudMonographUiState,
        val preferencesLoaded: Boolean
    )

    val uiState: StateFlow<OmniSaveUiState> = combine(
        repository.entriesFlow,
        repository.foldersFlow,
        repository.mergesFlow,
        repository.preferencesFlow,
        combine(
            navigationFilterFlow,
            modalSecurityFlow,
            cloudMonographUiFlow,
            preferencesLoadedFlow
        ) { nav, modal, cloud, prefsLoaded ->
            CombinedAuxUiState(nav, modal, cloud, prefsLoaded)
        }
    ) { entries, folders, merges, prefs, aux ->
        val nav = aux.nav
        val modal = aux.modal
        val cloud = aux.cloud
        val prefsLoaded = aux.preferencesLoaded
        val usedTags = (
            prefs.customTags +
                entries
                    .filter { !it.isTrashed }
                    .flatMap { it.tagsCsv.split(",") }
            )
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()

        val counts = DrawerSectionCounts(
            notes = entries.count { !it.isTrashed && !it.isArchived },
            favorites = entries.count { !it.isTrashed && !it.isArchived && (it.isStarred || it.isPinned) },
            reminders = entries.count { !it.isTrashed && it.reminderAt != null },
            monographs = entries.count { !it.isTrashed && !it.monographUrl.isNullOrBlank() },
            archive = entries.count { !it.isTrashed && it.isArchived },
            trash = entries.count { it.isTrashed }
        )

        val q = nav.query.trim().lowercase()
        val filtered = entries.filter { entry ->
            val matchesSection = when (nav.activeSection) {
                DrawerSection.NOTES -> !entry.isTrashed && !entry.isArchived &&
                    (if (nav.pinnedOnly) entry.isPinned else true)
                DrawerSection.FAVORITES -> !entry.isTrashed && !entry.isArchived &&
                    (entry.isStarred || entry.isPinned)
                DrawerSection.REMINDERS -> !entry.isTrashed && entry.reminderAt != null
                DrawerSection.MONOGRAPHS -> !entry.isTrashed && !entry.monographUrl.isNullOrBlank()
                DrawerSection.ARCHIVE -> !entry.isTrashed && entry.isArchived
                DrawerSection.TRASH -> entry.isTrashed
            }

            val matchesFolder = when (nav.folderId) {
                null -> true
                -1L -> entry.folderId == null
                else -> entry.folderId == nav.folderId
            }

            val matchesChip = when (nav.chip) {
                EntryFilterChip.ALL -> true
                EntryFilterChip.STARRED -> entry.isStarred
                else -> entry.type == nav.chip.entryType?.name
            }

            val matchesTag = nav.selectedTag.isNullOrBlank() || entry.tagsCsv
                .split(",")
                .any { it.trim().equals(nav.selectedTag, ignoreCase = true) }

            val isLockedMasked = entry.isLocked && entry.id !in modal.unlockedIds
            val matchesQuery = if (q.isEmpty()) {
                true
            } else if (isLockedMasked) {
                entry.title.lowercase().contains(q)
            } else {
                entry.title.lowercase().contains(q) ||
                    entry.content.lowercase().contains(q) ||
                    entry.tagsCsv.lowercase().contains(q) ||
                    entry.ocrExtractedText.lowercase().contains(q) ||
                    (entry.ogTitle?.lowercase()?.contains(q) == true) ||
                    (entry.ogDescription?.lowercase()?.contains(q) == true) ||
                    (entry.url?.lowercase()?.contains(q) == true)
            }

            matchesSection && matchesFolder && matchesChip && matchesTag && matchesQuery
        }

        OmniSaveUiState(
            entries = entries,
            filteredEntries = filtered,
            folders = folders,
            merges = merges,
            allUsedTags = usedTags,
            preferences = prefs,
            activeSection = nav.activeSection,
            sectionCounts = counts,
            searchQuery = nav.query,
            activeTypeFilter = nav.chip,
            selectedTag = nav.selectedTag,
            selectedFolderId = nav.folderId,
            showPinnedOnly = nav.pinnedOnly,
            selectedEntryForDetail = modal.detailId?.let { id -> entries.firstOrNull { it.id == id } },
            pendingUnlockEntry = modal.pendingUnlockId?.let { id -> entries.firstOrNull { it.id == id } },
            pendingLockSetupEntryId = modal.pendingLockSetupId,
            previewingMonographEntry = modal.previewMonographId?.let { id -> entries.firstOrNull { it.id == id } },
            unlockedEntryIds = modal.unlockedIds,
            isVaultLocked = modal.isVaultLocked,
            lockoutRemainingSeconds = modal.lockoutSeconds,
            statusMessage = modal.statusMsg,
            isExportingZip = modal.isExporting,
            isImportingNotes = modal.isImporting,
            cloudAuthUser = cloud.authUser,
            isPublishingMonograph = cloud.isPublishing,
            pendingMonographSignInAction = cloud.pendingSignInAction,
            pendingMonographPasswordAction = cloud.pendingPasswordAction,
            remoteMonographPreview = cloud.remotePreview,
            preferencesLoaded = prefsLoaded
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = OmniSaveUiState()
    )

    fun observeRevisions(entryId: Long): Flow<List<EntryRevisionEntity>> =
        repository.observeRevisions(entryId)

    fun selectDrawerSection(section: DrawerSection) {
        activeSectionFlow.value = section
        if (section != DrawerSection.NOTES) {
            selectedFolderIdFlow.value = null
        }
    }

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun setActiveTypeFilter(chip: EntryFilterChip) {
        activeFilterChipFlow.value = chip
    }

    fun setSelectedTag(tag: String?) {
        selectedTagFlow.value = tag
    }

    fun toggleTagFilter(tag: String) {
        selectedTagFlow.value = if (selectedTagFlow.value.equals(tag, ignoreCase = true)) null else tag
    }

    fun createManualTag(rawTag: String) {
        val clean = rawTag.trim().removePrefix("#").replace(",", " ").trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val added = repository.addCustomTag(clean)
            if (added != null) {
                statusMessageFlow.value = "Tag #$added added"
            }
        }
    }

    fun deleteManualTag(rawTag: String) {
        val clean = rawTag.trim().removePrefix("#").trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            if (selectedTagFlow.value.equals(clean, ignoreCase = true)) {
                selectedTagFlow.value = null
            }
            repository.deleteTagFromWorkspace(clean)
            statusMessageFlow.value = "Tag #$clean deleted"
        }
    }

    fun setSelectedFolderId(folderId: Long?) {
        selectedFolderIdFlow.value = folderId
        if (folderId != null && activeSectionFlow.value != DrawerSection.NOTES) {
            activeSectionFlow.value = DrawerSection.NOTES
        }
    }

    fun setShowPinnedOnly(pinnedOnly: Boolean) {
        showPinnedOnlyFlow.value = pinnedOnly
    }

    fun openEntryOrPromptUnlock(entry: ArchiveEntryEntity) {
        val appLockEnabled = uiState.value.preferences.appLockEnabled
        if (entry.isLocked && appLockEnabled && entry.id !in unlockedEntryIdsFlow.value) {
            pendingUnlockEntryIdFlow.value = entry.id
        } else {
            selectedDetailEntryIdFlow.value = entry.id
        }
    }

    fun dismissUnlockEntryPrompt() {
        pendingUnlockEntryIdFlow.value = null
    }

    fun unlockPendingEntry(pin: String, onResult: (PinVerifyOutcome) -> Unit) {
        val targetId = pendingUnlockEntryIdFlow.value ?: run {
            onResult(PinVerifyOutcome(success = false))
            return
        }
        viewModelScope.launch {
            val outcome = repository.verifyAppLockWithCooldown(pin)
            if (outcome.success) {
                unlockedEntryIdsFlow.value = unlockedEntryIdsFlow.value + targetId
                pendingUnlockEntryIdFlow.value = null
                selectedDetailEntryIdFlow.value = targetId
                lockoutRemainingSecondsFlow.value = 0
            } else if (outcome.lockoutSeconds > 0) {
                lockoutRemainingSecondsFlow.value = outcome.lockoutSeconds
            }
            onResult(outcome)
        }
    }

    fun closeEntryDetail() {
        selectedDetailEntryIdFlow.value = null
    }

    fun unlockVault(pin: String, onResult: (PinVerifyOutcome) -> Unit) {
        viewModelScope.launch {
            val outcome = repository.verifyAppLockWithCooldown(pin)
            if (outcome.success) {
                vaultLockedFlow.value = false
                lockoutRemainingSecondsFlow.value = 0
                pendingIncomingIntent?.let { deferred ->
                    pendingIncomingIntent = null
                    processIncomingIntentImmediate(deferred)
                }
            } else if (outcome.lockoutSeconds > 0) {
                lockoutRemainingSecondsFlow.value = outcome.lockoutSeconds
            }
            onResult(outcome)
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE && action != Intent.ACTION_VIEW) {
            return
        }
        viewModelScope.launch {
            try {
                val prefs = runCatching { repository.preferencesFlow.first() }.getOrNull()
                if (vaultLockedFlow.value || (prefs != null && prefs.appLockEnabled && prefs.appLockOnLaunch && lastBackgroundedAt == 0L)) {
                    pendingIncomingIntent = intent
                } else {
                    processIncomingIntentImmediate(intent)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                statusMessageFlow.value = "Unable to open shared content"
            }
        }
    }

    private fun processIncomingIntentImmediate(intent: Intent) {
        try {
            when (intent.action) {
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
                val streamUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                val mime = intent.type.orEmpty().lowercase()

                if (streamUri != null) {
                    if (mime.startsWith("image/")) {
                        viewModelScope.launch {
                            repository.createEntry(
                                type = EntryType.IMAGE,
                                title = sharedSubject,
                                content = sharedText,
                                rawUrl = null,
                                importedUri = streamUri,
                                manualFolderId = null,
                                manualTags = emptyList(),
                                pinToBoard = true,
                                starItem = false,
                                noteColorIndex = 0
                            )
                            statusMessageFlow.value = "Saved shared image to OmniSave"
                        }
                    } else {
                        importNotesFromUris(listOf(streamUri))
                    }
                } else if (sharedText.isNotBlank()) {
                    val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
                    val firstUrl = urlRegex.find(sharedText)?.value?.trimEnd('.', ',', ')', ']')
                    if (firstUrl != null) {
                        val remainingNote = sharedText.replace(firstUrl, "").trim()
                        viewModelScope.launch {
                            repository.createEntry(
                                type = EntryType.LINK,
                                title = sharedSubject,
                                content = remainingNote,
                                rawUrl = firstUrl,
                                importedUri = null,
                                manualFolderId = null,
                                manualTags = emptyList(),
                                pinToBoard = true,
                                starItem = false,
                                noteColorIndex = 2
                            )
                            statusMessageFlow.value = "Saved shared link to OmniSave"
                        }
                    } else {
                        viewModelScope.launch {
                            repository.createEntry(
                                type = EntryType.NOTE,
                                title = sharedSubject,
                                content = sharedText,
                                rawUrl = null,
                                importedUri = null,
                                manualFolderId = null,
                                manualTags = emptyList(),
                                pinToBoard = true,
                                starItem = false,
                                noteColorIndex = 0
                            )
                            statusMessageFlow.value = "Saved shared note to OmniSave"
                        }
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.filterNotNull()
                    .orEmpty()
                if (uris.isNotEmpty()) {
                    val resolver = getApplication<Application>().contentResolver
                    val (imageUris, docUris) = uris.partition { uri ->
                        resolver.getType(uri)?.startsWith("image/") == true
                    }
                    if (imageUris.isNotEmpty()) {
                        viewModelScope.launch {
                            imageUris.forEach { imgUri ->
                                repository.createEntry(
                                    type = EntryType.IMAGE,
                                    title = "",
                                    content = "",
                                    rawUrl = null,
                                    importedUri = imgUri,
                                    manualFolderId = null,
                                    manualTags = emptyList(),
                                    pinToBoard = true,
                                    starItem = false,
                                    noteColorIndex = 0
                                )
                            }
                            statusMessageFlow.value = "Saved ${imageUris.size} shared image(s)"
                        }
                    }
                    if (docUris.isNotEmpty()) {
                        importNotesFromUris(docUris)
                    }
                }
            }
            Intent.ACTION_VIEW -> {
                val dataUri = intent.data ?: return
                val scheme = dataUri.scheme?.lowercase().orEmpty()
                when (scheme) {
                    "omnisave" -> {
                        val host = dataUri.host?.lowercase().orEmpty()
                        val seg = dataUri.lastPathSegment
                        viewModelScope.launch {
                            val entries = repository.entriesFlow.first()
                            when (host) {
                                "note" -> {
                                    val targetId = seg?.toLongOrNull()
                                    val target = targetId?.let { id -> entries.firstOrNull { it.id == id } }
                                    if (target != null) {
                                        openEntryOrPromptUnlock(target)
                                    } else {
                                        statusMessageFlow.value = "Note not found in local vault"
                                    }
                                }
                                "monograph" -> {
                                    if (!seg.isNullOrBlank()) {
                                        openMonographBySlug(seg)
                                    } else {
                                        statusMessageFlow.value = "Invalid Monograph link"
                                    }
                                }
                            }
                        }
                    }
                    "http", "https" -> {
                        val host = dataUri.host?.lowercase().orEmpty()
                        val pathSegments = dataUri.pathSegments.orEmpty()
                        val hostingHost = getApplication<Application>()
                            .getString(com.example.R.string.monograph_hosting_host)
                            .lowercase()
                        val isHostedMonograph = (host == hostingHost ||
                            host.endsWith(".web.app") ||
                            host.endsWith(".firebaseapp.com")) &&
                            pathSegments.size >= 2 &&
                            pathSegments[0] == "monograph"
                        if (isHostedMonograph) {
                            openMonographBySlug(pathSegments[1])
                            return
                        }
                        viewModelScope.launch {
                            repository.createEntry(
                                type = EntryType.LINK,
                                title = "",
                                content = "",
                                rawUrl = dataUri.toString(),
                                importedUri = null,
                                manualFolderId = null,
                                manualTags = emptyList(),
                                pinToBoard = true,
                                starItem = false,
                                noteColorIndex = 2
                            )
                            statusMessageFlow.value = "Saved link to OmniSave"
                        }
                    }
                    "content", "file" -> {
                        val mime = getApplication<Application>().contentResolver.getType(dataUri).orEmpty().lowercase()
                        if (mime.startsWith("image/")) {
                            viewModelScope.launch {
                                repository.createEntry(
                                    type = EntryType.IMAGE,
                                    title = "",
                                    content = "",
                                    rawUrl = null,
                                    importedUri = dataUri,
                                    manualFolderId = null,
                                    manualTags = emptyList(),
                                    pinToBoard = true,
                                    starItem = false,
                                    noteColorIndex = 0
                                )
                                statusMessageFlow.value = "Imported image to OmniSave"
                            }
                        } else {
                            importNotesFromUris(listOf(dataUri))
                        }
                    }
                }
            }
        }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            statusMessageFlow.value = "Unable to read shared item"
        }
    }

    fun suppressNextBackgroundLock() {
        suppressNextBackgroundLock = true
    }

    fun lockVaultNow() {
        suppressNextBackgroundLock = false
        if (uiState.value.preferences.appLockEnabled) {
            vaultLockedFlow.value = true
            unlockedEntryIdsFlow.value = emptySet()
            selectedDetailEntryIdFlow.value = null
            pendingUnlockEntryIdFlow.value = null
            previewingMonographEntryIdFlow.value = null
        } else {
            statusMessageFlow.value = "Set a PIN or password in Settings > App Lock & Password first"
        }
    }

    fun onAppBackgrounded() {
        lastBackgroundedAt = System.currentTimeMillis()
        val prefs = uiState.value.preferences
        if (!suppressNextBackgroundLock && prefs.appLockEnabled && prefs.appLockImmediate) {
            vaultLockedFlow.value = true
            unlockedEntryIdsFlow.value = emptySet()
            selectedDetailEntryIdFlow.value = null
            pendingUnlockEntryIdFlow.value = null
            previewingMonographEntryIdFlow.value = null
        }
    }

    fun onAppResumed() {
        val wasPickerSuppressed = suppressNextBackgroundLock
        suppressNextBackgroundLock = false
        viewModelScope.launch {
            val expiredCount = repository.expireDueMonographs()
            if (expiredCount > 0) {
                statusMessageFlow.value = "$expiredCount expired Monograph(s) unpublished"
            }
        }
        val prefs = uiState.value.preferences
        if (!wasPickerSuppressed && prefs.appLockEnabled && prefs.appLockImmediate) {
            // Ensure background transitions that bypassed stop order still lock unless just unlocked
            val elapsedMs = if (lastBackgroundedAt > 0L) System.currentTimeMillis() - lastBackgroundedAt else 0L
            if (lastBackgroundedAt > 0L && elapsedMs > 0L && vaultLockedFlow.value) {
                unlockedEntryIdsFlow.value = emptySet()
            }
        } else if (!wasPickerSuppressed && prefs.appLockEnabled && prefs.appLockOnLaunch) {
            val backgroundElapsedMs = if (lastBackgroundedAt > 0L) {
                System.currentTimeMillis() - lastBackgroundedAt
            } else {
                0L
            }
            if (backgroundElapsedMs >= 30_000L) {
                vaultLockedFlow.value = true
                unlockedEntryIdsFlow.value = emptySet()
                selectedDetailEntryIdFlow.value = null
            }
        }
    }

    fun openMonographBySlug(slug: String) {
        viewModelScope.launch {
            val entries = repository.entriesFlow.first()
            val localTarget = entries.firstOrNull { it.monographId == slug }
            if (localTarget != null) {
                openMonographPreview(localTarget.id)
                return@launch
            }
            val cloudRepo = cloudMonographRepository
            if (cloudRepo == null) {
                statusMessageFlow.value = "Monograph not found in local vault"
                return@launch
            }
            remoteMonographPreviewFlow.value = RemoteMonographPreviewState(isLoading = true)
            cloudRepo.fetchRemoteMonograph(slug)
                .onSuccess { remote ->
                    if (remote == null) {
                        remoteMonographPreviewFlow.value = null
                        statusMessageFlow.value = "Monograph is unavailable or has expired"
                    } else {
                        remoteMonographPreviewFlow.value = RemoteMonographPreviewState(monograph = remote)
                    }
                }
                .onFailure { err ->
                    remoteMonographPreviewFlow.value = null
                    statusMessageFlow.value = err.localizedMessage ?: "Failed to load Monograph"
                }
        }
    }

    fun closeRemoteMonographPreview(consumeAfterView: Boolean = false) {
        val current = remoteMonographPreviewFlow.value?.monograph
        remoteMonographPreviewFlow.value = null
        if (consumeAfterView && current != null && current.selfDestructMode == MonographSelfDestructMode.AFTER_VIEW.name) {
            viewModelScope.launch {
                cloudMonographRepository?.markAfterViewConsumed(current.slug)
            }
        }
    }

    fun openMonographPreview(entryId: Long) {
        viewModelScope.launch {
            val entry = uiState.value.entries.firstOrNull { it.id == entryId } ?: return@launch
            val expiresAt = entry.monographExpiresAt
            if (expiresAt != null && System.currentTimeMillis() >= expiresAt) {
                repository.unpublishMonograph(entry.id, allowLocalFallbackOnAuthMissing = true)
                statusMessageFlow.value = "Monograph expired and was unpublished"
                return@launch
            }
            previewingMonographEntryIdFlow.value = entry.id
        }
    }

    fun closeMonographPreview() {
        previewingMonographEntryIdFlow.value = null
    }

    fun checkAndExpireMonographIfNeeded(entry: ArchiveEntryEntity) {
        val mode = MonographSelfDestructMode.fromName(entry.monographSelfDestructMode)
        val expiresAt = entry.monographExpiresAt
        val timeExpired = expiresAt != null && System.currentTimeMillis() >= expiresAt
        if (mode == MonographSelfDestructMode.AFTER_VIEW || timeExpired) {
            viewModelScope.launch {
                repository.unpublishMonograph(entry.id, allowLocalFallbackOnAuthMissing = true)
                if (previewingMonographEntryIdFlow.value == entry.id) {
                    previewingMonographEntryIdFlow.value = null
                }
                statusMessageFlow.value = "Self-destructing Monograph expired and was unpublished"
            }
        }
    }

    fun verifyMonographPassword(entry: ArchiveEntryEntity, candidate: String): Boolean {
        val expectedHash = entry.monographPasswordHash
        if (expectedHash.isNullOrBlank()) return true
        return SecurityLockHelper.verifyCombinedPasswordHash(candidate, expectedHash)
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    fun postStatusMessage(msg: String) {
        statusMessageFlow.value = msg
    }

    fun createFolder(name: String, colorHex: Long) {
        viewModelScope.launch {
            val id = repository.createFolder(name, colorHex)
            if (id > 0) {
                statusMessageFlow.value = "Folder \"$name\" created"
            }
        }
    }

    fun renameFolder(folder: FolderEntity, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.renameFolder(folder.id, clean, folder.colorHex)
            statusMessageFlow.value = "Renamed folder to \"$clean\""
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

    fun combineFolders(
        sourceFolderId: Long,
        targetFolderId: Long,
        deleteSourceAfterMerge: Boolean
    ) {
        combineMultipleFolders(
            selectedFolderIds = listOf(sourceFolderId, targetFolderId),
            targetFolderId = targetFolderId,
            newMergedFolderName = null,
            deleteSourcesAfterMerge = deleteSourceAfterMerge
        )
    }

    fun combineMultipleFolders(
        selectedFolderIds: List<Long>,
        targetFolderId: Long?,
        newMergedFolderName: String?,
        newMergedFolderColorHex: Long = com.example.ui.theme.FolderSwatchColors.first(),
        deleteSourcesAfterMerge: Boolean
    ) {
        if (selectedFolderIds.distinct().size < 2) return
        viewModelScope.launch {
            val (movedCount, targetName) = repository.combineMultipleFolders(
                selectedFolderIds = selectedFolderIds,
                targetFolderId = targetFolderId,
                newMergedFolderName = newMergedFolderName,
                newMergedFolderColorHex = newMergedFolderColorHex,
                deleteSourcesAfterMerge = deleteSourcesAfterMerge
            )
            val currentSelected = selectedFolderIdFlow.value
            if (deleteSourcesAfterMerge && currentSelected != null && currentSelected in selectedFolderIds) {
                val updatedFolders = repository.foldersFlow.first()
                val newTarget = if (targetFolderId != null) {
                    targetFolderId
                } else {
                    updatedFolders.firstOrNull { it.name == targetName }?.id
                }
                selectedFolderIdFlow.value = newTarget
            }
            statusMessageFlow.value = "Merged ${selectedFolderIds.distinct().size} folders ($movedCount items) into \"$targetName\""
        }
    }

    fun linkMultipleFolders(folderIds: List<Long>) {
        val unique = folderIds.distinct()
        if (unique.size < 2) return
        viewModelScope.launch {
            val pairs = repository.linkMultipleFolders(unique)
            statusMessageFlow.value = "Linked ${unique.size} folders ($pairs red threads)"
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

    fun setArchived(entry: ArchiveEntryEntity, archived: Boolean) {
        viewModelScope.launch {
            repository.setArchived(entry, archived)
            if (selectedDetailEntryIdFlow.value == entry.id) {
                selectedDetailEntryIdFlow.value = null
            }
            statusMessageFlow.value = if (archived) "Moved to Archive" else "Restored from Archive"
        }
    }

    fun moveToTrash(entry: ArchiveEntryEntity) {
        viewModelScope.launch {
            repository.moveToTrash(entry)
            if (selectedDetailEntryIdFlow.value == entry.id) {
                selectedDetailEntryIdFlow.value = null
            }
            statusMessageFlow.value = "Moved to Trash"
        }
    }

    fun restoreFromTrash(entry: ArchiveEntryEntity) {
        viewModelScope.launch {
            repository.restoreFromTrash(entry)
            statusMessageFlow.value = "Restored from Trash"
        }
    }

    fun deleteEntryPermanently(entry: ArchiveEntryEntity) {
        viewModelScope.launch {
            if (selectedDetailEntryIdFlow.value == entry.id) {
                selectedDetailEntryIdFlow.value = null
            }
            repository.deleteEntryPermanently(entry)
            statusMessageFlow.value = "Deleted permanently"
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            if (uiState.value.selectedEntryForDetail?.isTrashed == true) {
                selectedDetailEntryIdFlow.value = null
            }
            repository.emptyTrash()
            statusMessageFlow.value = "Trash emptied"
        }
    }

    fun setReminder(entryId: Long, reminderAt: Long?) {
        viewModelScope.launch {
            repository.setReminder(entryId, reminderAt)
            statusMessageFlow.value = if (reminderAt != null) "Reminder scheduled" else "Reminder cleared"
        }
    }

    fun toggleEntryLocked(entry: ArchiveEntryEntity) {
        val prefs = uiState.value.preferences
        if (!entry.isLocked && !prefs.appLockEnabled) {
            pendingLockSetupEntryIdFlow.value = entry.id
            return
        }
        viewModelScope.launch {
            val nextLocked = !entry.isLocked
            repository.setEntryLocked(entry.id, nextLocked)
            if (nextLocked) {
                unlockedEntryIdsFlow.value = unlockedEntryIdsFlow.value - entry.id
                if (selectedDetailEntryIdFlow.value == entry.id) {
                    selectedDetailEntryIdFlow.value = null
                }
                statusMessageFlow.value = "Note locked"
            } else {
                statusMessageFlow.value = "Note lock removed"
            }
        }
    }

    fun dismissLockSetupPrompt() {
        pendingLockSetupEntryIdFlow.value = null
    }

    private fun isCloudSignedIn(): Boolean =
        runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)

    fun dismissPendingMonographSignIn() {
        pendingMonographSignInActionFlow.value = null
    }

    fun dismissPendingMonographPassword() {
        pendingMonographPasswordActionFlow.value = null
    }

    fun completePendingMonographSignIn() {
        val pending = pendingMonographSignInActionFlow.value ?: return
        pendingMonographSignInActionFlow.value = null
        when (pending) {
            is PendingMonographAction.Publish -> publishMonograph(
                entryId = pending.entryId,
                passwordEnabled = pending.passwordEnabled,
                rawPassword = pending.rawPassword,
                selfDestructMode = pending.selfDestructMode
            )
            is PendingMonographAction.UpdateEdit -> saveEditAndUpdateMonograph(
                entryId = pending.entryId,
                newTitle = pending.newTitle,
                newContent = pending.newContent,
                newTags = pending.newTags,
                newFolderId = pending.newFolderId
            )
            is PendingMonographAction.UpdateSnapshot -> updatePublishedMonograph(pending.entryId)
            is PendingMonographAction.Unpublish -> unpublishMonograph(pending.entryId)
        }
    }

    fun submitPendingMonographPassword(password: String) {
        val pending = pendingMonographPasswordActionFlow.value ?: return
        val clean = password
        if (clean.isBlank()) return
        pendingMonographPasswordActionFlow.value = null
        when (pending) {
            is PendingMonographPasswordAction.UpdateEdit -> {
                monographSessionPasswords[pending.entryId] = clean
                saveEditAndUpdateMonograph(
                    entryId = pending.entryId,
                    newTitle = pending.newTitle,
                    newContent = pending.newContent,
                    newTags = pending.newTags,
                    newFolderId = pending.newFolderId
                )
            }
            is PendingMonographPasswordAction.UpdateSnapshot -> {
                monographSessionPasswords[pending.entryId] = clean
                updatePublishedMonograph(pending.entryId)
            }
            is PendingMonographPasswordAction.PublishSettings -> {
                monographSessionPasswords[pending.entryId] = clean
                publishMonograph(
                    entryId = pending.entryId,
                    passwordEnabled = pending.passwordEnabled,
                    rawPassword = clean,
                    selfDestructMode = pending.selfDestructMode
                )
            }
        }
    }

    fun publishMonograph(
        entryId: Long,
        passwordEnabled: Boolean,
        rawPassword: String,
        selfDestructMode: MonographSelfDestructMode
    ) {
        if (cloudMonographRepository != null && !isCloudSignedIn()) {
            pendingMonographSignInActionFlow.value = PendingMonographAction.Publish(
                entryId = entryId,
                passwordEnabled = passwordEnabled,
                rawPassword = rawPassword,
                selfDestructMode = selfDestructMode
            )
            return
        }
        val effectivePassword = if (passwordEnabled) {
            rawPassword.takeIf { it.isNotBlank() } ?: monographSessionPasswords[entryId].orEmpty()
        } else {
            ""
        }
        if (passwordEnabled && effectivePassword.isNotBlank()) {
            monographSessionPasswords[entryId] = effectivePassword
        } else if (!passwordEnabled) {
            monographSessionPasswords.remove(entryId)
        }
        viewModelScope.launch {
            isPublishingMonographFlow.value = true
            val result = repository.publishMonograph(
                entryId = entryId,
                passwordProtectionEnabled = passwordEnabled,
                rawPassword = effectivePassword,
                selfDestructMode = selfDestructMode
            )
            isPublishingMonographFlow.value = false
            result.onSuccess {
                statusMessageFlow.value = "Monograph published to cloud"
            }.onFailure { err ->
                if (err is MonographPasswordRequiredException) {
                    pendingMonographPasswordActionFlow.value = PendingMonographPasswordAction.PublishSettings(
                        entryId = entryId,
                        passwordEnabled = passwordEnabled,
                        selfDestructMode = selfDestructMode
                    )
                } else if (err is MonographAuthPermissionException) {
                    pendingMonographSignInActionFlow.value = PendingMonographAction.Publish(
                        entryId = entryId,
                        passwordEnabled = passwordEnabled,
                        rawPassword = effectivePassword,
                        selfDestructMode = selfDestructMode
                    )
                    statusMessageFlow.value = err.message
                } else {
                    statusMessageFlow.value = err.localizedMessage ?: "Could not publish Monograph"
                }
            }
        }
    }

    fun saveEditAndUpdateMonograph(
        entryId: Long,
        newTitle: String,
        newContent: String,
        newTags: List<String>,
        newFolderId: Long?
    ) {
        val currentEntry = uiState.value.entries.firstOrNull { it.id == entryId }
        val hasMonograph = currentEntry != null && !currentEntry.monographUrl.isNullOrBlank()
        if (hasMonograph && cloudMonographRepository != null && !isCloudSignedIn()) {
            pendingMonographSignInActionFlow.value = PendingMonographAction.UpdateEdit(
                entryId = entryId,
                newTitle = newTitle,
                newContent = newContent,
                newTags = newTags,
                newFolderId = newFolderId
            )
            return
        }
        viewModelScope.launch {
            isPublishingMonographFlow.value = hasMonograph
            val cachedPassword = monographSessionPasswords[entryId]
            val result = repository.saveEditAndRefreshMonograph(
                entryId = entryId,
                newTitle = newTitle,
                newContent = newContent,
                newTags = newTags,
                newFolderId = newFolderId,
                monographPassword = cachedPassword
            )
            isPublishingMonographFlow.value = false
            result.onSuccess { updated ->
                statusMessageFlow.value = if (updated) {
                    "Saved & updated Monograph snapshot"
                } else {
                    "Saved edit"
                }
            }.onFailure { err ->
                if (err is MonographPasswordRequiredException) {
                    pendingMonographPasswordActionFlow.value = PendingMonographPasswordAction.UpdateEdit(
                        entryId = entryId,
                        newTitle = newTitle,
                        newContent = newContent,
                        newTags = newTags,
                        newFolderId = newFolderId
                    )
                } else if (err is MonographAuthPermissionException) {
                    pendingMonographSignInActionFlow.value = PendingMonographAction.UpdateEdit(
                        entryId = entryId,
                        newTitle = newTitle,
                        newContent = newContent,
                        newTags = newTags,
                        newFolderId = newFolderId
                    )
                    statusMessageFlow.value = err.message
                } else {
                    statusMessageFlow.value = err.localizedMessage ?: "Failed to update Monograph"
                }
            }
        }
    }

    fun updatePublishedMonograph(entryId: Long) {
        if (cloudMonographRepository != null && !isCloudSignedIn()) {
            pendingMonographSignInActionFlow.value = PendingMonographAction.UpdateSnapshot(entryId)
            return
        }
        viewModelScope.launch {
            isPublishingMonographFlow.value = true
            val result = repository.updatePublishedMonographSnapshot(
                entryId = entryId,
                monographPassword = monographSessionPasswords[entryId]
            )
            isPublishingMonographFlow.value = false
            result.onSuccess { ok ->
                statusMessageFlow.value = if (ok) "Monograph snapshot updated" else "Failed to update Monograph"
            }.onFailure { err ->
                if (err is MonographPasswordRequiredException) {
                    pendingMonographPasswordActionFlow.value = PendingMonographPasswordAction.UpdateSnapshot(entryId)
                } else if (err is MonographAuthPermissionException) {
                    pendingMonographSignInActionFlow.value = PendingMonographAction.UpdateSnapshot(entryId)
                    statusMessageFlow.value = err.message
                } else {
                    statusMessageFlow.value = err.localizedMessage ?: "Failed to update Monograph"
                }
            }
        }
    }

    fun unpublishMonograph(entryId: Long) {
        val currentEntry = uiState.value.entries.firstOrNull { it.id == entryId }
        val isCloudUrl = currentEntry != null &&
            !currentEntry.monographId.isNullOrBlank() &&
            !currentEntry.monographUrl.orEmpty().startsWith("https://omnisave.app/")
        if (isCloudUrl && cloudMonographRepository != null && !isCloudSignedIn()) {
            pendingMonographSignInActionFlow.value = PendingMonographAction.Unpublish(entryId)
            return
        }
        viewModelScope.launch {
            isPublishingMonographFlow.value = true
            val result = repository.unpublishMonograph(entryId)
            isPublishingMonographFlow.value = false
            result.onSuccess {
                monographSessionPasswords.remove(entryId)
                statusMessageFlow.value = "Monograph unpublished"
            }.onFailure { err ->
                if (err is MonographAuthPermissionException) {
                    pendingMonographSignInActionFlow.value = PendingMonographAction.Unpublish(entryId)
                    statusMessageFlow.value = err.message
                } else {
                    statusMessageFlow.value = err.localizedMessage ?: "Could not unpublish Monograph"
                }
            }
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

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDarkMode(enabled)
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

    fun setAppLockPin(pin: String, pinLength: Int) {
        val authType = if (pinLength == 6) AppLockAuthType.PIN_6 else AppLockAuthType.PIN_4
        setAppLockCredential(pin, authType)
    }

    fun setAppLockCredential(secret: String, authType: AppLockAuthType) {
        val normalizedSecret = if (authType == AppLockAuthType.PASSWORD) secret else secret.trim()
        if (!SecurityLockHelper.isValidCredential(normalizedSecret, authType)) {
            statusMessageFlow.value = when (authType) {
                AppLockAuthType.PIN_4 -> "Enter a valid 4-digit numeric PIN"
                AppLockAuthType.PIN_6 -> "Enter a valid 6-digit numeric PIN"
                AppLockAuthType.PASSWORD -> "Password must be at least ${SecurityLockHelper.MIN_PASSWORD_LENGTH} characters"
            }
            return
        }
        viewModelScope.launch {
            val resolvedPinLength = if (authType == AppLockAuthType.PIN_6) 6 else 4
            repository.setAppLockSecret(
                secret = normalizedSecret,
                pinLength = resolvedPinLength,
                authType = authType,
                lockOnLaunch = true,
                immediateLock = uiState.value.preferences.appLockImmediate
            )
            lockoutRemainingSecondsFlow.value = 0

            val pendingEntryId = pendingLockSetupEntryIdFlow.value
            if (pendingEntryId != null) {
                pendingLockSetupEntryIdFlow.value = null
                repository.setEntryLocked(pendingEntryId, true)
                unlockedEntryIdsFlow.value = unlockedEntryIdsFlow.value - pendingEntryId
                if (selectedDetailEntryIdFlow.value == pendingEntryId) {
                    selectedDetailEntryIdFlow.value = null
                }
                statusMessageFlow.value = "${authType.label} enabled & note locked"
            } else {
                statusMessageFlow.value = "${authType.label} App Lock enabled"
            }
        }
    }

    fun setAppLockOnLaunch(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAppLockOnLaunch(enabled)
        }
    }

    fun setAppLockImmediate(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAppLockImmediate(enabled)
        }
    }

    fun setAppLockScreenCaptureBlocked(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAppLockScreenCaptureBlocked(enabled)
        }
    }

    fun setAppLockCooldownEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAppLockCooldownEnabled(enabled)
            if (!enabled) lockoutRemainingSecondsFlow.value = 0
        }
    }

    fun removeAppLock(pin: String, onResult: (PinVerifyOutcome) -> Unit) {
        viewModelScope.launch {
            val outcome = repository.verifyAppLockWithCooldown(pin)
            if (outcome.success) {
                repository.clearAppLock()
                vaultLockedFlow.value = false
                lockoutRemainingSecondsFlow.value = 0
                statusMessageFlow.value = "Built-in App Lock disabled"
            } else if (outcome.lockoutSeconds > 0) {
                lockoutRemainingSecondsFlow.value = outcome.lockoutSeconds
            }
            onResult(outcome)
        }
    }

    fun importNotesFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isImportingNotesFlow.value = true
            val result = repository.importStructuredNotes(uris)
            isImportingNotesFlow.value = false
            result.onSuccess { summary ->
                statusMessageFlow.value = "Imported ${summary.importedEntries} notes and ${summary.createdFolders} folders"
            }.onFailure { err ->
                statusMessageFlow.value = "Import failed: ${err.message ?: "Unsupported file"}"
            }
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
