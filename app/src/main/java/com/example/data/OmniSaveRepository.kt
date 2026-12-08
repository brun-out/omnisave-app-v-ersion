package com.example.data

import android.net.Uri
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
import com.example.service.ZipBackupSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

class OmniSaveRepository(
    private val database: OmniSaveDatabase,
    private val prefsStore: WorkspacePreferencesStore,
    val fileVaultManager: FileVaultManager,
    private val ogFetcher: OgMetadataFetcher,
    val ocrEngine: OcrTaggingEngine,
    private val zipExporter: ZipBackupExporter
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val folderDao = database.folderDao()
    private val mergeDao = database.projectMergeDao()
    private val entryDao = database.archiveEntryDao()
    private val revisionDao = database.entryRevisionDao()

    val foldersFlow: Flow<List<FolderEntity>> = folderDao.observeAllFolders()
    val mergesFlow: Flow<List<ProjectMergeEntity>> = mergeDao.observeAllMerges()
    val entriesFlow: Flow<List<ArchiveEntryEntity>> = entryDao.observeAllEntries()
    val preferencesFlow: Flow<WorkspacePreferences> = prefsStore.preferencesFlow

    fun observeRevisions(entryId: Long): Flow<List<EntryRevisionEntity>> =
        revisionDao.observeRevisionsForEntry(entryId)

    suspend fun createFolder(name: String, colorHex: Long): Long {
        val clean = name.trim()
        if (clean.isEmpty()) return -1L
        return folderDao.insertFolder(
            FolderEntity(name = clean, colorHex = colorHex)
        )
    }

    suspend fun deleteFolder(folderId: Long) {
        entryDao.clearFolderFromEntries(folderId)
        mergeDao.deleteMergesForFolder(folderId)
        folderDao.deleteFolderById(folderId)
    }

    suspend fun mergeFolders(folderAId: Long, folderBId: Long) {
        if (folderAId == folderBId) return
        val first = minOf(folderAId, folderBId)
        val second = maxOf(folderAId, folderBId)
        mergeDao.insertMerge(
            ProjectMergeEntity(folderAId = first, folderBId = second)
        )
    }

    suspend fun unmergeFolders(mergeId: Long) {
        mergeDao.deleteMergeById(mergeId)
    }

    suspend fun createEntry(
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
    ): Long {
        val prefs = preferencesFlow.first()
        val existingFolders = folderDao.getAllFoldersOnce()
        val existingEntries = entryDao.getAllEntriesOnce()

        var localPath: String? = null
        var originalFileName: String? = null
        var mimeType: String? = null
        var resolvedContent = content.trim()

        if (importedUri != null) {
            val imported = fileVaultManager.importFromUri(importedUri)
            if (imported != null) {
                localPath = imported.localPath
                originalFileName = imported.originalName
                mimeType = imported.mimeType
                if (type == EntryType.MARKDOWN || type == EntryType.DOCUMENT) {
                    val isTextLike = imported.mimeType.startsWith("text/") ||
                        imported.originalName.endsWith(".md", ignoreCase = true) ||
                        imported.originalName.endsWith(".txt", ignoreCase = true) ||
                        imported.originalName.endsWith(".json", ignoreCase = true)
                    if (isTextLike && resolvedContent.isBlank()) {
                        resolvedContent = fileVaultManager.readUtf8Text(imported.localPath)
                    }
                }
            }
        }

        val normalizedUrl = rawUrl?.let { ogFetcher.normalizeUrl(it) }?.takeIf { it.isNotBlank() }
        val resolvedTitle = title.trim().ifBlank {
            originalFileName
                ?: normalizedUrl?.removePrefix("https://")?.removePrefix("http://")?.take(48)
                ?: "${type.displayLabel} #${existingEntries.size + 1}"
        }

        val resolvedFolderId = manualFolderId ?: if (prefs.autoCategorizeEnabled) {
            ocrEngine.suggestAutoFolderId(
                title = resolvedTitle,
                content = resolvedContent,
                tags = manualTags,
                entryType = type,
                folders = existingFolders
            )
        } else {
            null
        }

        val needsBackgroundOcr = prefs.autoOcrEnabled && (
            localPath != null ||
                type == EntryType.NOTE ||
                type == EntryType.AI_CHAT ||
                type == EntryType.PROMPT ||
                type == EntryType.MARKDOWN
            )

        val nextOrder = (existingEntries.maxOfOrNull { it.boardOrder } ?: -1) + 1
        val tilt = ((abs(resolvedTitle.hashCode()) % 5) - 2) * 0.9f

        val entry = ArchiveEntryEntity(
            type = type.name,
            title = resolvedTitle,
            content = resolvedContent,
            url = normalizedUrl,
            localFilePath = localPath,
            originalFileName = originalFileName,
            mimeType = mimeType,
            folderId = resolvedFolderId,
            tagsCsv = manualTags.distinctBy { it.lowercase() }.joinToString(", "),
            ocrStatus = if (needsBackgroundOcr) "SCANNING" else "IDLE",
            isPinned = pinToBoard,
            isStarred = starItem,
            noteColorIndex = noteColorIndex,
            boardOrder = nextOrder,
            tiltDegrees = tilt
        )

        val newId = entryDao.insertEntry(entry)

        // Initial v1 snapshot for version control
        revisionDao.insertRevision(
            EntryRevisionEntity(
                entryId = newId,
                versionNumber = 1,
                title = resolvedTitle,
                content = resolvedContent,
                tagsCsv = entry.tagsCsv,
                summary = "Initial capture"
            )
        )

        // Background Open Graph metadata scraping for links
        if (type == EntryType.LINK && normalizedUrl != null) {
            scope.launch {
                val og = ogFetcher.fetchMetadata(normalizedUrl)
                val latest = entryDao.getEntryById(newId) ?: return@launch
                val updatedTitle = if (title.isBlank() && !og.title.isNullOrBlank()) {
                    og.title
                } else {
                    latest.title
                }
                entryDao.updateEntry(
                    latest.copy(
                        title = updatedTitle,
                        ogTitle = og.title,
                        ogDescription = og.description,
                        ogImageUrl = og.imageUrl,
                        ogFaviconUrl = og.faviconUrl,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }

        // Background OCR & automated metadata tagging
        if (needsBackgroundOcr) {
            scope.launch {
                val scan = ocrEngine.scanAndExtract(
                    entryType = type,
                    title = resolvedTitle,
                    content = resolvedContent,
                    localFilePath = localPath
                )
                val latest = entryDao.getEntryById(newId) ?: return@launch
                val existingTags = latest.tagsCsv
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                val mergedTags = (existingTags + scan.generatedTags)
                    .distinctBy { it.lowercase() }
                    .take(8)

                entryDao.updateEntry(
                    latest.copy(
                        ocrExtractedText = scan.extractedText,
                        tagsCsv = mergedTags.joinToString(", "),
                        ocrStatus = "DONE",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }

        return newId
    }

    suspend fun updateEntryWithRevision(
        entryId: Long,
        newTitle: String,
        newContent: String,
        newTags: List<String>,
        newFolderId: Long?,
        revisionSummary: String = "Edited note"
    ) {
        val current = entryDao.getEntryById(entryId) ?: return
        val cleanTitle = newTitle.trim().ifBlank { current.title }
        val cleanTags = newTags.map { it.trim() }.filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .joinToString(", ")

        val updated = current.copy(
            title = cleanTitle,
            content = newContent,
            tagsCsv = cleanTags,
            folderId = newFolderId,
            updatedAt = System.currentTimeMillis()
        )
        entryDao.updateEntry(updated)

        val nextVersion = revisionDao.getMaxVersionNumber(entryId) + 1
        revisionDao.insertRevision(
            EntryRevisionEntity(
                entryId = entryId,
                versionNumber = nextVersion,
                title = cleanTitle,
                content = newContent,
                tagsCsv = cleanTags,
                summary = revisionSummary
            )
        )
    }

    suspend fun restoreRevision(revision: EntryRevisionEntity) {
        val current = entryDao.getEntryById(revision.entryId) ?: return
        val updated = current.copy(
            title = revision.title,
            content = revision.content,
            tagsCsv = revision.tagsCsv,
            updatedAt = System.currentTimeMillis()
        )
        entryDao.updateEntry(updated)

        val nextVersion = revisionDao.getMaxVersionNumber(revision.entryId) + 1
        revisionDao.insertRevision(
            EntryRevisionEntity(
                entryId = revision.entryId,
                versionNumber = nextVersion,
                title = revision.title,
                content = revision.content,
                tagsCsv = revision.tagsCsv,
                summary = "Restored from v${revision.versionNumber}"
            )
        )
    }

    suspend fun togglePin(entry: ArchiveEntryEntity) {
        entryDao.updateEntry(
            entry.copy(
                isPinned = !entry.isPinned,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleStar(entry: ArchiveEntryEntity) {
        entryDao.updateEntry(
            entry.copy(
                isStarred = !entry.isStarred,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateEntryOffset(entryId: Long, offsetX: Float, offsetY: Float) {
        val current = entryDao.getEntryById(entryId) ?: return
        entryDao.updateEntry(
            current.copy(
                offsetX = offsetX.coerceIn(-40f, 40f),
                offsetY = offsetY.coerceIn(-40f, 40f)
            )
        )
    }

    suspend fun tidyPinboard() {
        val all = entryDao.getAllEntriesOnce()
        all.sortedWith(compareByDescending<ArchiveEntryEntity> { it.isPinned }.thenBy { it.boardOrder })
            .forEachIndexed { index, entry ->
                entryDao.updateEntry(
                    entry.copy(
                        boardOrder = index,
                        offsetX = 0f,
                        offsetY = 0f,
                        tiltDegrees = 0f
                    )
                )
            }
    }

    suspend fun deleteEntry(entry: ArchiveEntryEntity) {
        fileVaultManager.deleteLocalFile(entry.localFilePath)
        revisionDao.deleteRevisionsForEntry(entry.id)
        entryDao.deleteEntryById(entry.id)
    }

    suspend fun refreshLinkMetadata(entryId: Long): Boolean {
        val current = entryDao.getEntryById(entryId) ?: return false
        val url = current.url?.takeIf { it.isNotBlank() } ?: return false
        val og = ogFetcher.fetchMetadata(url)
        val updatedTitle = if (!og.title.isNullOrBlank() &&
            (current.title == current.ogTitle || current.title.startsWith("http") || current.title.contains("."))
        ) {
            og.title
        } else {
            current.title
        }
        entryDao.updateEntry(
            current.copy(
                title = updatedTitle,
                ogTitle = og.title ?: current.ogTitle,
                ogDescription = og.description ?: current.ogDescription,
                ogImageUrl = og.imageUrl ?: current.ogImageUrl,
                ogFaviconUrl = og.faviconUrl ?: current.ogFaviconUrl,
                updatedAt = System.currentTimeMillis()
            )
        )
        return true
    }

    suspend fun setThemeMode(mode: BoardThemeMode) = prefsStore.setThemeMode(mode)

    suspend fun setAccentPalette(palette: AccentPalette) = prefsStore.setAccentPalette(palette)

    suspend fun setPureBlackOled(enabled: Boolean) = prefsStore.setPureBlackOled(enabled)

    suspend fun setPreferNativeApps(enabled: Boolean) = prefsStore.setPreferNativeApps(enabled)

    suspend fun setAutoOcrEnabled(enabled: Boolean) = prefsStore.setAutoOcrEnabled(enabled)

    suspend fun setAutoCategorizeEnabled(enabled: Boolean) = prefsStore.setAutoCategorizeEnabled(enabled)

    suspend fun importAndSetWallpaper(uri: Uri): Boolean {
        val imported = fileVaultManager.importFromUri(uri, subfolder = "wallpapers") ?: return false
        prefsStore.setCustomWallpaperPath(imported.localPath)
        return true
    }

    suspend fun clearCustomWallpaper() {
        prefsStore.setCustomWallpaperPath(null)
        prefsStore.setThemeMode(BoardThemeMode.DAYLIGHT_CORK)
    }

    suspend fun exportFullBackupZip(destinationUri: Uri): Result<ZipBackupSummary> {
        val folders = folderDao.getAllFoldersOnce()
        val merges = mergeDao.getAllMergesOnce()
        val entries = entryDao.getAllEntriesOnce()
        val revisions = revisionDao.getAllRevisionsOnce()
        return zipExporter.exportToUri(destinationUri, folders, merges, entries, revisions)
    }
}
