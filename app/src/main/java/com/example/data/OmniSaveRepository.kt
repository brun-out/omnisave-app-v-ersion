package com.example.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.ArchiveEntryEntity
import com.example.data.local.EntryRevisionEntity
import com.example.data.local.FolderEntity
import com.example.data.local.OmniSaveDatabase
import com.example.data.local.ProjectMergeEntity
import com.example.data.model.AccentPalette
import com.example.data.model.AppLockAuthType
import com.example.data.model.BoardThemeMode
import com.example.data.model.EntryType
import com.example.data.model.MonographSelfDestructMode
import com.example.data.model.WorkspacePreferences
import com.example.data.preferences.WorkspacePreferencesStore
import com.example.data.remote.CloudMonographRepository
import com.example.service.DocumentFormatEngine
import com.example.service.FileVaultManager
import com.example.service.LocalVaultCrypto
import com.example.service.NoteImportManager
import com.example.service.OcrTaggingEngine
import com.example.service.OgMetadataFetcher
import com.example.service.SecurityLockHelper
import com.example.service.ZipBackupExporter
import com.example.service.ZipBackupSummary
import com.example.ui.theme.FolderSwatchColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs

data class NoteImportSummary(
    val importedEntries: Int,
    val createdFolders: Int
)

data class PinVerifyOutcome(
    val success: Boolean,
    val failedAttempts: Int = 0,
    val lockoutSeconds: Int = 0,
    val remainingBeforeCooldown: Int = SecurityLockHelper.MAX_ATTEMPTS_BEFORE_COOLDOWN
)

class MonographPasswordRequiredException : IllegalStateException(
    "Enter the Monograph password to encrypt this cloud update."
)

class OmniSaveRepository(
    private val database: OmniSaveDatabase,
    private val prefsStore: WorkspacePreferencesStore,
    val fileVaultManager: FileVaultManager,
    private val ogFetcher: OgMetadataFetcher,
    val ocrEngine: OcrTaggingEngine,
    private val zipExporter: ZipBackupExporter,
    private val noteImporter: NoteImportManager,
    private val cloudMonographRepository: CloudMonographRepository? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val cryptoContext: Context
        get() = fileVaultManager.context.applicationContext

    private val folderDao = database.folderDao()
    private val mergeDao = database.projectMergeDao()
    private val entryDao = database.archiveEntryDao()
    private val revisionDao = database.entryRevisionDao()

    val foldersFlow: Flow<List<FolderEntity>> = folderDao.observeAllFolders()
    val mergesFlow: Flow<List<ProjectMergeEntity>> = mergeDao.observeAllMerges()
    val entriesFlow: Flow<List<ArchiveEntryEntity>> = entryDao.observeAllEntries()
        .map { list -> list.map(::decryptEntry) }
    val preferencesFlow: Flow<WorkspacePreferences> = prefsStore.preferencesFlow

    fun observeRevisions(entryId: Long): Flow<List<EntryRevisionEntity>> =
        revisionDao.observeRevisionsForEntry(entryId)
            .map { list -> list.map(::decryptRevision) }

    private fun encryptEntry(entry: ArchiveEntryEntity): ArchiveEntryEntity = entry.copy(
        title = LocalVaultCrypto.encryptString(cryptoContext, entry.title),
        content = LocalVaultCrypto.encryptString(cryptoContext, entry.content),
        url = LocalVaultCrypto.encryptNullableString(cryptoContext, entry.url),
        ogTitle = LocalVaultCrypto.encryptNullableString(cryptoContext, entry.ogTitle),
        ogDescription = LocalVaultCrypto.encryptNullableString(cryptoContext, entry.ogDescription),
        ogImageUrl = LocalVaultCrypto.encryptNullableString(cryptoContext, entry.ogImageUrl),
        ogFaviconUrl = LocalVaultCrypto.encryptNullableString(cryptoContext, entry.ogFaviconUrl),
        originalFileName = LocalVaultCrypto.encryptNullableString(cryptoContext, entry.originalFileName),
        tagsCsv = LocalVaultCrypto.encryptString(cryptoContext, entry.tagsCsv),
        ocrExtractedText = LocalVaultCrypto.encryptString(cryptoContext, entry.ocrExtractedText)
    )

    private fun decryptEntry(entry: ArchiveEntryEntity): ArchiveEntryEntity = entry.copy(
        title = LocalVaultCrypto.decryptString(cryptoContext, entry.title, fallback = "Encrypted Note"),
        content = LocalVaultCrypto.decryptString(cryptoContext, entry.content, fallback = ""),
        url = LocalVaultCrypto.decryptNullableString(cryptoContext, entry.url),
        ogTitle = LocalVaultCrypto.decryptNullableString(cryptoContext, entry.ogTitle),
        ogDescription = LocalVaultCrypto.decryptNullableString(cryptoContext, entry.ogDescription),
        ogImageUrl = LocalVaultCrypto.decryptNullableString(cryptoContext, entry.ogImageUrl),
        ogFaviconUrl = LocalVaultCrypto.decryptNullableString(cryptoContext, entry.ogFaviconUrl),
        originalFileName = LocalVaultCrypto.decryptNullableString(cryptoContext, entry.originalFileName),
        tagsCsv = LocalVaultCrypto.decryptString(cryptoContext, entry.tagsCsv, fallback = ""),
        ocrExtractedText = LocalVaultCrypto.decryptString(cryptoContext, entry.ocrExtractedText, fallback = "")
    )

    private fun encryptRevision(rev: EntryRevisionEntity): EntryRevisionEntity = rev.copy(
        title = LocalVaultCrypto.encryptString(cryptoContext, rev.title),
        content = LocalVaultCrypto.encryptString(cryptoContext, rev.content),
        tagsCsv = LocalVaultCrypto.encryptString(cryptoContext, rev.tagsCsv),
        summary = LocalVaultCrypto.encryptString(cryptoContext, rev.summary)
    )

    private fun decryptRevision(rev: EntryRevisionEntity): EntryRevisionEntity = rev.copy(
        title = LocalVaultCrypto.decryptString(cryptoContext, rev.title, fallback = "Encrypted Revision"),
        content = LocalVaultCrypto.decryptString(cryptoContext, rev.content, fallback = ""),
        tagsCsv = LocalVaultCrypto.decryptString(cryptoContext, rev.tagsCsv, fallback = ""),
        summary = LocalVaultCrypto.decryptString(cryptoContext, rev.summary, fallback = "")
    )

    private fun needsEntryEncryption(raw: ArchiveEntryEntity): Boolean {
        val nonBlankPlaintext = listOfNotNull(
            raw.title.takeIf { it.isNotEmpty() },
            raw.content.takeIf { it.isNotEmpty() },
            raw.url?.takeIf { it.isNotEmpty() },
            raw.ogTitle?.takeIf { it.isNotEmpty() },
            raw.ogDescription?.takeIf { it.isNotEmpty() },
            raw.originalFileName?.takeIf { it.isNotEmpty() },
            raw.tagsCsv.takeIf { it.isNotEmpty() },
            raw.ocrExtractedText.takeIf { it.isNotEmpty() }
        )
        return nonBlankPlaintext.any { !LocalVaultCrypto.isEncryptedString(it) }
    }

    private fun needsRevisionEncryption(raw: EntryRevisionEntity): Boolean {
        val nonBlankPlaintext = listOf(
            raw.title,
            raw.content,
            raw.tagsCsv,
            raw.summary
        ).filter { it.isNotEmpty() }
        return nonBlankPlaintext.any { !LocalVaultCrypto.isEncryptedString(it) }
    }

    suspend fun migratePlaintextDataToEncrypted(): Int {
        var migrated = 0
        runCatching {
            migrated += fileVaultManager.encryptPlaintextVaultFilesIfNeeded()
            database.withTransaction {
                entryDao.getAllEntriesOnce().forEach { raw ->
                    if (needsEntryEncryption(raw)) {
                        entryDao.updateEntry(encryptEntry(decryptEntry(raw)))
                        migrated++
                    }
                }
                revisionDao.getAllRevisionsOnce().forEach { rawRev ->
                    if (needsRevisionEncryption(rawRev)) {
                        revisionDao.insertRevision(encryptRevision(decryptRevision(rawRev)))
                        migrated++
                    }
                }
            }
        }
        return migrated
    }

    suspend fun createFolder(name: String, colorHex: Long): Long {
        val clean = name.trim()
        if (clean.isEmpty()) return -1L
        return folderDao.insertFolder(
            FolderEntity(name = clean, colorHex = colorHex)
        )
    }

    suspend fun renameFolder(folderId: Long, newName: String, colorHex: Long) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        folderDao.updateFolder(folderId, clean, colorHex)
    }

    suspend fun deleteFolder(folderId: Long) = database.withTransaction {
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

    suspend fun combineFolders(
        sourceFolderId: Long,
        targetFolderId: Long,
        deleteSourceAfterMerge: Boolean
    ): Int {
        if (sourceFolderId == targetFolderId) return 0
        val entries = entryDao.getAllEntriesOnce()
        val movedCount = entries.count { it.folderId == sourceFolderId }
        val now = System.currentTimeMillis()
        entryDao.reassignFolderEntries(
            fromFolderId = sourceFolderId,
            toFolderId = targetFolderId,
            updatedAt = now
        )
        if (deleteSourceAfterMerge) {
            mergeDao.deleteMergesForFolder(sourceFolderId)
            folderDao.deleteFolderById(sourceFolderId)
        }
        return movedCount
    }

    suspend fun combineMultipleFolders(
        selectedFolderIds: List<Long>,
        targetFolderId: Long?,
        newMergedFolderName: String?,
        newMergedFolderColorHex: Long = FolderSwatchColors.first(),
        deleteSourcesAfterMerge: Boolean
    ): Pair<Int, String> = database.withTransaction {
        val now = System.currentTimeMillis()
        val resolvedTargetId: Long
        val resolvedTargetName: String

        val trimmedNewName = newMergedFolderName?.trim().orEmpty()
        if (trimmedNewName.isNotEmpty()) {
            resolvedTargetId = folderDao.insertFolder(
                FolderEntity(
                    name = trimmedNewName,
                    colorHex = newMergedFolderColorHex,
                    createdAt = now
                )
            )
            resolvedTargetName = trimmedNewName
        } else {
            val existingId = targetFolderId ?: selectedFolderIds.firstOrNull() ?: return@withTransaction 0 to ""
            resolvedTargetId = existingId
            resolvedTargetName = folderDao.getAllFoldersOnce()
                .firstOrNull { it.id == existingId }?.name ?: "Merged Folder"
        }

        val sourceIds = selectedFolderIds.distinct().filter { it != resolvedTargetId }
        if (sourceIds.isEmpty()) return@withTransaction 0 to resolvedTargetName

        val sourceSet = sourceIds.toSet()
        val movedCount = entryDao.getAllEntriesOnce().count { it.folderId in sourceSet }
        sourceIds.forEach { srcId ->
            entryDao.reassignFolderEntries(
                fromFolderId = srcId,
                toFolderId = resolvedTargetId,
                updatedAt = now
            )
            if (deleteSourcesAfterMerge) {
                mergeDao.deleteMergesForFolder(srcId)
                folderDao.deleteFolderById(srcId)
            }
        }
        movedCount to resolvedTargetName
    }

    suspend fun linkMultipleFolders(folderIds: List<Long>): Int {
        val unique = folderIds.distinct()
        if (unique.size < 2) return 0
        var linksCreated = 0
        for (i in unique.indices) {
            for (j in i + 1 until unique.size) {
                val a = minOf(unique[i], unique[j])
                val b = maxOf(unique[i], unique[j])
                mergeDao.insertMerge(ProjectMergeEntity(folderAId = a, folderBId = b))
                linksCreated++
            }
        }
        return linksCreated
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
        noteColorIndex: Int,
        reminderAt: Long? = null,
        isLocked: Boolean = false
    ): Long {
        val prefs = preferencesFlow.first()
        val existingEntries = entryDao.getAllEntriesOnce()

        var localPath: String? = null
        var originalFileName: String? = null
        var mimeType: String? = null
        var resolvedContent = DocumentFormatEngine.normalizeUtf8(content.trim())

        if (importedUri != null) {
            val imported = fileVaultManager.importFromUri(importedUri)
            if (imported != null) {
                localPath = imported.localPath
                originalFileName = DocumentFormatEngine.normalizeUtf8(imported.originalName)
                mimeType = imported.mimeType
                val lowerOrig = imported.originalName.lowercase()
                if (resolvedContent.isBlank()) {
                    resolvedContent = when {
                        lowerOrig.endsWith(".docx") || imported.mimeType.contains("wordprocessingml") -> {
                            runCatching {
                                val bytes = fileVaultManager.readBytes(imported.localPath) ?: ByteArray(0)
                                DocumentFormatEngine.extractTextFromDocxBytes(bytes)
                            }.getOrDefault("")
                        }
                        lowerOrig.endsWith(".doc") || imported.mimeType.equals("application/msword", ignoreCase = true) -> {
                            runCatching {
                                val bytes = fileVaultManager.readBytes(imported.localPath) ?: ByteArray(0)
                                DocumentFormatEngine.extractReadableTextFromLegacyDocBytes(bytes)
                            }.getOrDefault("")
                        }
                        lowerOrig.endsWith(".pdf") || imported.mimeType.equals("application/pdf", ignoreCase = true) -> {
                            runCatching {
                                val bytes = fileVaultManager.readBytes(imported.localPath) ?: ByteArray(0)
                                DocumentFormatEngine.extractSelectableTextFromPdfBytes(bytes).take(6000)
                            }.getOrDefault("")
                        }
                        type == EntryType.MARKDOWN || type == EntryType.DOCUMENT ||
                            imported.mimeType.startsWith("text/") ||
                            lowerOrig.endsWith(".md") || lowerOrig.endsWith(".markdown") ||
                            lowerOrig.endsWith(".txt") || lowerOrig.endsWith(".json") -> {
                            DocumentFormatEngine.normalizeUtf8(
                                fileVaultManager.readUtf8Text(imported.localPath)
                            )
                        }
                        else -> resolvedContent
                    }
                }
            }
        }

        val normalizedUrl = rawUrl?.let { ogFetcher.normalizeUrl(it) }?.takeIf { it.isNotBlank() }
        val resolvedTitle = DocumentFormatEngine.normalizeUtf8(
            title.trim().ifBlank {
                originalFileName
                    ?: normalizedUrl?.removePrefix("https://")?.removePrefix("http://")?.take(48)
                    ?: "${type.displayLabel} #${existingEntries.size + 1}"
            }
        )

        val manualOnlyTags = manualTags
            .map { DocumentFormatEngine.normalizeUtf8(it.trim()) }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(8)

        val resolvedFolderId = manualFolderId

        val needsBackgroundOcr = prefs.autoOcrEnabled && localPath != null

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
            tagsCsv = manualOnlyTags.joinToString(", "),
            ocrStatus = if (needsBackgroundOcr) "SCANNING" else "IDLE",
            isPinned = pinToBoard,
            isStarred = starItem,
            noteColorIndex = noteColorIndex,
            boardOrder = nextOrder,
            tiltDegrees = tilt,
            reminderAt = reminderAt,
            isLocked = isLocked
        )

        val newId = entryDao.insertEntry(encryptEntry(entry))

        revisionDao.insertRevision(
            encryptRevision(
                EntryRevisionEntity(
                    entryId = newId,
                    versionNumber = 1,
                    title = resolvedTitle,
                    content = resolvedContent,
                    tagsCsv = entry.tagsCsv,
                    summary = "Initial capture"
                )
            )
        )

        if (type == EntryType.LINK && normalizedUrl != null) {
            scope.launch {
                val og = ogFetcher.fetchMetadata(normalizedUrl)
                database.withTransaction {
                    val latest = entryDao.getEntryById(newId)?.let(::decryptEntry) ?: return@withTransaction
                    val updatedTitle = if (title.isBlank() && !og.title.isNullOrBlank()) {
                        og.title
                    } else {
                        latest.title
                    }
                    entryDao.updateEntry(
                        encryptEntry(
                            latest.copy(
                                title = updatedTitle,
                                ogTitle = og.title,
                                ogDescription = og.description,
                                ogImageUrl = og.imageUrl,
                                ogFaviconUrl = og.faviconUrl,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    )
                }
            }
        }

        if (needsBackgroundOcr) {
            scope.launch {
                val scan = ocrEngine.scanAndExtract(
                    entryType = type,
                    localFilePath = localPath
                )
                database.withTransaction {
                    val latest = entryDao.getEntryById(newId)?.let(::decryptEntry) ?: return@withTransaction
                    entryDao.updateEntry(
                        encryptEntry(
                            latest.copy(
                                ocrExtractedText = scan.extractedText,
                                ocrStatus = "DONE",
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    )
                }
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
    ) = database.withTransaction {
        val current = entryDao.getEntryById(entryId)?.let(::decryptEntry) ?: return@withTransaction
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
        entryDao.updateEntry(encryptEntry(updated))

        val nextVersion = revisionDao.getMaxVersionNumber(entryId) + 1
        revisionDao.insertRevision(
            encryptRevision(
                EntryRevisionEntity(
                    entryId = entryId,
                    versionNumber = nextVersion,
                    title = cleanTitle,
                    content = newContent,
                    tagsCsv = cleanTags,
                    summary = revisionSummary
                )
            )
        )
    }

    suspend fun saveEditAndRefreshMonograph(
        entryId: Long,
        newTitle: String,
        newContent: String,
        newTags: List<String>,
        newFolderId: Long?,
        monographPassword: String? = null
    ): Result<Boolean> {
        val updatedEntry = database.withTransaction {
            val current = entryDao.getEntryById(entryId)?.let(::decryptEntry) ?: return@withTransaction null
            val cleanTitle = newTitle.trim().ifBlank { current.title }
            val cleanTags = newTags.map { it.trim() }.filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .joinToString(", ")
            val now = System.currentTimeMillis()
            val hasMonograph = !current.monographUrl.isNullOrBlank()

            val next = current.copy(
                title = cleanTitle,
                content = newContent,
                tagsCsv = cleanTags,
                folderId = newFolderId,
                monographPublishedAt = if (hasMonograph) now else current.monographPublishedAt,
                updatedAt = now
            )
            entryDao.updateEntry(encryptEntry(next))

            val nextVersion = revisionDao.getMaxVersionNumber(entryId) + 1
            revisionDao.insertRevision(
                encryptRevision(
                    EntryRevisionEntity(
                        entryId = entryId,
                        versionNumber = nextVersion,
                        title = cleanTitle,
                        content = newContent,
                        tagsCsv = cleanTags,
                        summary = if (hasMonograph) "Updated Monograph snapshot" else "Edited note"
                    )
                )
            )
            next
        } ?: return Result.failure(IllegalArgumentException("Note not found"))

        val hasMonograph = !updatedEntry.monographUrl.isNullOrBlank()
        if (!hasMonograph) return Result.success(false)

        val cloudRepo = cloudMonographRepository ?: return Result.success(true)
        val slug = updatedEntry.monographId?.takeIf { it.length in 6..64 }
            ?: UUID.randomUUID().toString().replace("-", "").take(10)
        val isPasswordProtected = !updatedEntry.monographPasswordHash.isNullOrBlank()
        if (isPasswordProtected && monographPassword.isNullOrBlank()) {
            return Result.failure(MonographPasswordRequiredException())
        }
        val parsedTags = updatedEntry.tagsCsv.split(",")
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotBlank() }
        val mode = MonographSelfDestructMode.fromName(updatedEntry.monographSelfDestructMode)
        val cloudResult = cloudRepo.publishOrUpdateMonograph(
            slug = slug,
            title = updatedEntry.title,
            entryType = updatedEntry.type,
            content = updatedEntry.content.ifBlank { updatedEntry.ocrExtractedText },
            externalUrl = updatedEntry.url,
            tags = parsedTags,
            passwordProtectionEnabled = isPasswordProtected,
            rawPassword = monographPassword,
            selfDestructMode = mode,
            expiresAtMs = updatedEntry.monographExpiresAt
        )
        return cloudResult.map { published ->
            database.withTransaction {
                val latest = entryDao.getEntryById(entryId) ?: return@withTransaction
                entryDao.updateEntry(
                    latest.copy(
                        monographId = published.slug,
                        monographUrl = published.publicUrl,
                        monographPublishedAt = System.currentTimeMillis()
                    )
                )
            }
            true
        }
    }

    suspend fun restoreRevision(revision: EntryRevisionEntity) = database.withTransaction {
        val current = entryDao.getEntryById(revision.entryId)?.let(::decryptEntry) ?: return@withTransaction
        val updated = current.copy(
            title = revision.title,
            content = revision.content,
            tagsCsv = revision.tagsCsv,
            updatedAt = System.currentTimeMillis()
        )
        entryDao.updateEntry(encryptEntry(updated))

        val nextVersion = revisionDao.getMaxVersionNumber(revision.entryId) + 1
        revisionDao.insertRevision(
            encryptRevision(
                EntryRevisionEntity(
                    entryId = revision.entryId,
                    versionNumber = nextVersion,
                    title = revision.title,
                    content = revision.content,
                    tagsCsv = revision.tagsCsv,
                    summary = "Restored from v${revision.versionNumber}"
                )
            )
        )
    }

    suspend fun togglePin(entry: ArchiveEntryEntity) = database.withTransaction {
        val current = entryDao.getEntryById(entry.id) ?: return@withTransaction
        entryDao.updateEntry(
            current.copy(
                isPinned = !current.isPinned,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleStar(entry: ArchiveEntryEntity) = database.withTransaction {
        val current = entryDao.getEntryById(entry.id) ?: return@withTransaction
        entryDao.updateEntry(
            current.copy(
                isStarred = !current.isStarred,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun setArchived(entry: ArchiveEntryEntity, archived: Boolean) = database.withTransaction {
        val current = entryDao.getEntryById(entry.id) ?: return@withTransaction
        entryDao.updateEntry(
            current.copy(
                isArchived = archived,
                isPinned = if (archived) false else current.isPinned,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun moveToTrash(entry: ArchiveEntryEntity) = database.withTransaction {
        val current = entryDao.getEntryById(entry.id) ?: return@withTransaction
        entryDao.updateEntry(
            current.copy(
                isTrashed = true,
                isPinned = false,
                trashedAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun restoreFromTrash(entry: ArchiveEntryEntity) = database.withTransaction {
        val current = entryDao.getEntryById(entry.id) ?: return@withTransaction
        entryDao.updateEntry(
            current.copy(
                isTrashed = false,
                trashedAt = null,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun setReminder(entryId: Long, reminderAt: Long?) = database.withTransaction {
        val current = entryDao.getEntryById(entryId) ?: return@withTransaction
        entryDao.updateEntry(
            current.copy(
                reminderAt = reminderAt,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun setEntryLocked(entryId: Long, locked: Boolean) = database.withTransaction {
        val current = entryDao.getEntryById(entryId) ?: return@withTransaction
        entryDao.updateEntry(
            current.copy(
                isLocked = locked,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun publishMonograph(
        entryId: Long,
        passwordProtectionEnabled: Boolean,
        rawPassword: String,
        selfDestructMode: MonographSelfDestructMode
    ): Result<String> {
        val current = entryDao.getEntryById(entryId)?.let(::decryptEntry)
            ?: return Result.failure(IllegalArgumentException("Note not found"))
        val slug = current.monographId?.takeIf { it.length in 6..64 }
            ?: UUID.randomUUID().toString().replace("-", "").take(10)
        val now = System.currentTimeMillis()

        val passwordHash = if (passwordProtectionEnabled && rawPassword.isNotBlank()) {
            SecurityLockHelper.createCombinedPasswordHash(rawPassword)
        } else if (passwordProtectionEnabled && !current.monographPasswordHash.isNullOrBlank()) {
            current.monographPasswordHash
        } else {
            null
        }

        val expiresAt = when (selfDestructMode) {
            MonographSelfDestructMode.ONE_HOUR -> now + 3_600_000L
            MonographSelfDestructMode.TWENTY_FOUR_HOURS -> now + 86_400_000L
            MonographSelfDestructMode.SEVEN_DAYS -> now + 7L * 86_400_000L
            else -> null
        }

        val parsedTags = current.tagsCsv.split(",")
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotBlank() }

        val finalUrl = if (cloudMonographRepository != null) {
            if (passwordProtectionEnabled && rawPassword.isBlank()) {
                return Result.failure(MonographPasswordRequiredException())
            }
            val cloudResult = cloudMonographRepository.publishOrUpdateMonograph(
                slug = slug,
                title = current.title,
                entryType = current.type,
                content = current.content.ifBlank { current.ocrExtractedText },
                externalUrl = current.url,
                tags = parsedTags,
                passwordProtectionEnabled = passwordProtectionEnabled,
                rawPassword = rawPassword.takeIf { it.isNotBlank() },
                selfDestructMode = selfDestructMode,
                expiresAtMs = expiresAt
            )
            val published = cloudResult.getOrElse { return Result.failure(it) }
            published.publicUrl
        } else {
            "https://gen-lang-client-0760665460.web.app/monograph/$slug"
        }

        database.withTransaction {
            val latest = entryDao.getEntryById(entryId) ?: return@withTransaction
            entryDao.updateEntry(
                latest.copy(
                    monographId = slug,
                    monographUrl = finalUrl,
                    monographPasswordHash = passwordHash,
                    monographSelfDestructMode = selfDestructMode.name,
                    monographExpiresAt = expiresAt,
                    monographPublishedAt = now,
                    updatedAt = now
                )
            )
        }
        return Result.success(finalUrl)
    }

    suspend fun updatePublishedMonographSnapshot(
        entryId: Long,
        monographPassword: String? = null
    ): Result<Boolean> {
        val current = entryDao.getEntryById(entryId)?.let(::decryptEntry)
            ?: return Result.failure(IllegalArgumentException("Note not found"))
        if (current.monographUrl.isNullOrBlank()) return Result.success(false)
        val now = System.currentTimeMillis()
        val slug = current.monographId?.takeIf { it.length in 6..64 }
            ?: UUID.randomUUID().toString().replace("-", "").take(10)

        val finalUrl = if (cloudMonographRepository != null) {
            val isPasswordProtected = !current.monographPasswordHash.isNullOrBlank()
            if (isPasswordProtected && monographPassword.isNullOrBlank()) {
                return Result.failure(MonographPasswordRequiredException())
            }
            val parsedTags = current.tagsCsv.split(",")
                .map { it.trim().removePrefix("#") }
                .filter { it.isNotBlank() }
            val mode = MonographSelfDestructMode.fromName(current.monographSelfDestructMode)
            val cloudResult = cloudMonographRepository.publishOrUpdateMonograph(
                slug = slug,
                title = current.title,
                entryType = current.type,
                content = current.content.ifBlank { current.ocrExtractedText },
                externalUrl = current.url,
                tags = parsedTags,
                passwordProtectionEnabled = isPasswordProtected,
                rawPassword = monographPassword,
                selfDestructMode = mode,
                expiresAtMs = current.monographExpiresAt
            )
            cloudResult.getOrElse { return Result.failure(it) }.publicUrl
        } else {
            current.monographUrl
        }

        database.withTransaction {
            val latest = entryDao.getEntryById(entryId) ?: return@withTransaction
            entryDao.updateEntry(
                latest.copy(
                    monographId = slug,
                    monographUrl = finalUrl,
                    monographPublishedAt = now,
                    updatedAt = now
                )
            )
        }
        return Result.success(true)
    }

    suspend fun unpublishMonograph(
        entryId: Long,
        allowLocalFallbackOnAuthMissing: Boolean = false
    ): Result<Unit> {
        val current = entryDao.getEntryById(entryId) ?: return Result.success(Unit)
        val slug = current.monographId
        val isLegacyPlaceholder = current.monographUrl.orEmpty().startsWith("https://omnisave.app/")
        if (!slug.isNullOrBlank() && !isLegacyPlaceholder && cloudMonographRepository != null) {
            val cloudDelete = cloudMonographRepository.deleteMonograph(slug)
            if (cloudDelete.isFailure && !allowLocalFallbackOnAuthMissing) {
                return cloudDelete
            }
        }
        database.withTransaction {
            val latest = entryDao.getEntryById(entryId) ?: return@withTransaction
            entryDao.updateEntry(
                latest.copy(
                    monographId = null,
                    monographUrl = null,
                    monographPasswordHash = null,
                    monographSelfDestructMode = null,
                    monographExpiresAt = null,
                    monographPublishedAt = null,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun expireDueMonographs(): Int =
        entryDao.expireDueMonographs(System.currentTimeMillis())

    suspend fun updateEntryOffset(entryId: Long, offsetX: Float, offsetY: Float) = database.withTransaction {
        val current = entryDao.getEntryById(entryId) ?: return@withTransaction
        entryDao.updateEntry(
            current.copy(
                offsetX = offsetX.coerceIn(-40f, 40f),
                offsetY = offsetY.coerceIn(-40f, 40f)
            )
        )
    }

    suspend fun tidyPinboard() = database.withTransaction {
        val all = entryDao.getAllEntriesOnce()
        all.filter { !it.isTrashed && !it.isArchived }
            .sortedWith(compareByDescending<ArchiveEntryEntity> { it.isPinned }.thenBy { it.boardOrder })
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

    suspend fun deleteEntryPermanently(entry: ArchiveEntryEntity) {
        fileVaultManager.deleteLocalFile(entry.localFilePath)
        database.withTransaction {
            revisionDao.deleteRevisionsForEntry(entry.id)
            entryDao.deleteEntryById(entry.id)
        }
    }

    suspend fun emptyTrash() {
        val trashed = entryDao.getAllEntriesOnce().filter { it.isTrashed }
        trashed.forEach { entry ->
            fileVaultManager.deleteLocalFile(entry.localFilePath)
        }
        database.withTransaction {
            trashed.forEach { entry ->
                revisionDao.deleteRevisionsForEntry(entry.id)
            }
            entryDao.emptyTrash()
        }
    }

    suspend fun refreshLinkMetadata(entryId: Long): Boolean {
        val initial = entryDao.getEntryById(entryId)?.let(::decryptEntry) ?: return false
        val url = initial.url?.takeIf { it.isNotBlank() } ?: return false
        val og = ogFetcher.fetchMetadata(url)
        return database.withTransaction {
            val current = entryDao.getEntryById(entryId)?.let(::decryptEntry) ?: return@withTransaction false
            val updatedTitle = if (!og.title.isNullOrBlank() &&
                (current.title == current.ogTitle || current.title.startsWith("http") || current.title.contains("."))
            ) {
                og.title
            } else {
                current.title
            }
            entryDao.updateEntry(
                encryptEntry(
                    current.copy(
                        title = updatedTitle,
                        ogTitle = og.title ?: current.ogTitle,
                        ogDescription = og.description ?: current.ogDescription,
                        ogImageUrl = og.imageUrl ?: current.ogImageUrl,
                        ogFaviconUrl = og.faviconUrl ?: current.ogFaviconUrl,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            )
            true
        }
    }

    suspend fun importStructuredNotes(uris: List<Uri>): Result<NoteImportSummary> = runCatching {
        val existingFolders = folderDao.getAllFoldersOnce().toMutableList()
        val existingEntries = entryDao.getAllEntriesOnce()
        var nextOrder = (existingEntries.maxOfOrNull { it.boardOrder } ?: -1) + 1
        var createdFoldersCount = 0
        var importedEntriesCount = 0

        val folderIdByNameLower = existingFolders.associate { it.name.lowercase() to it.id }.toMutableMap()

        for (uri in uris) {
            val batch = noteImporter.parseUri(uri).getOrThrow()

            batch.folders.forEach { f ->
                val key = f.name.trim().lowercase()
                if (key.isNotBlank() && !folderIdByNameLower.containsKey(key)) {
                    val newFId = folderDao.insertFolder(
                        FolderEntity(
                            name = f.name.trim(),
                            colorHex = f.colorHex,
                            createdAt = f.createdAt
                        )
                    )
                    folderIdByNameLower[key] = newFId
                    createdFoldersCount++
                }
            }

            for (record in batch.notes) {
                var targetFolderId: Long? = null
                val folderName = record.folderName?.trim()
                if (!folderName.isNullOrBlank()) {
                    val key = folderName.lowercase()
                    targetFolderId = folderIdByNameLower[key] ?: run {
                        val color = FolderSwatchColors[folderIdByNameLower.size % FolderSwatchColors.size]
                        val newFId = folderDao.insertFolder(
                            FolderEntity(name = folderName, colorHex = color)
                        )
                        folderIdByNameLower[key] = newFId
                        createdFoldersCount++
                        newFId
                    }
                }

                val normalizedTitle = DocumentFormatEngine.normalizeUtf8(record.title)
                val normalizedContent = DocumentFormatEngine.normalizeUtf8(record.content)
                val finalTags = record.tags
                    .map { DocumentFormatEngine.normalizeUtf8(it.trim()) }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .take(8)
                    .joinToString(", ")

                val tilt = ((abs(normalizedTitle.hashCode()) % 5) - 2) * 0.9f
                val entry = ArchiveEntryEntity(
                    type = record.type.name,
                    title = normalizedTitle,
                    content = normalizedContent,
                    url = record.url,
                    localFilePath = record.localFilePath,
                    originalFileName = record.originalFileName,
                    mimeType = record.mimeType,
                    folderId = targetFolderId,
                    tagsCsv = finalTags,
                    ocrExtractedText = record.ocrExtractedText,
                    ocrStatus = "DONE",
                    isPinned = record.isPinned,
                    isStarred = record.isStarred,
                    isArchived = record.isArchived,
                    isTrashed = record.isTrashed,
                    trashedAt = record.trashedAt,
                    isLocked = record.isLocked,
                    reminderAt = record.reminderAt,
                    noteColorIndex = importedEntriesCount % 6,
                    boardOrder = nextOrder++,
                    tiltDegrees = tilt,
                    createdAt = record.createdAt,
                    updatedAt = record.updatedAt
                )
                val insertedId = entryDao.insertEntry(encryptEntry(entry))

                val matchingRevs = batch.revisions.filter { it.legacyEntryId == record.legacyId }
                if (matchingRevs.isEmpty()) {
                    revisionDao.insertRevision(
                        encryptRevision(
                            EntryRevisionEntity(
                                entryId = insertedId,
                                versionNumber = 1,
                                title = entry.title,
                                content = entry.content,
                                tagsCsv = entry.tagsCsv,
                                summary = "Imported from ${record.originalFileName ?: "file"}",
                                createdAt = entry.createdAt
                            )
                        )
                    )
                } else {
                    matchingRevs.forEach { rev ->
                        revisionDao.insertRevision(
                            encryptRevision(
                                EntryRevisionEntity(
                                    entryId = insertedId,
                                    versionNumber = rev.versionNumber,
                                    title = rev.title,
                                    content = rev.content,
                                    tagsCsv = rev.tagsCsv,
                                    summary = rev.summary,
                                    createdAt = rev.createdAt
                                )
                            )
                        )
                    }
                }
                importedEntriesCount++
            }
        }

        NoteImportSummary(
            importedEntries = importedEntriesCount,
            createdFolders = createdFoldersCount
        )
    }

    suspend fun setThemeMode(mode: BoardThemeMode) = prefsStore.setThemeMode(mode)

    suspend fun setDarkMode(enabled: Boolean) = prefsStore.setDarkMode(enabled)

    suspend fun setAccentPalette(palette: AccentPalette) = prefsStore.setAccentPalette(palette)

    suspend fun setPureBlackOled(enabled: Boolean) = prefsStore.setPureBlackOled(enabled)

    suspend fun setPreferNativeApps(enabled: Boolean) = prefsStore.setPreferNativeApps(enabled)

    suspend fun setAutoOcrEnabled(enabled: Boolean) = prefsStore.setAutoOcrEnabled(enabled)

    suspend fun addCustomTag(rawTag: String): String? = prefsStore.addCustomTag(rawTag)

    suspend fun deleteTagFromWorkspace(rawTag: String) {
        val cleanTarget = DocumentFormatEngine.normalizeUtf8(
            rawTag.trim().removePrefix("#").trim()
        )
        if (cleanTarget.isBlank()) return

        prefsStore.removeCustomTag(cleanTarget)
        database.withTransaction {
            val now = System.currentTimeMillis()
            val allEntries = entryDao.getAllEntriesOnce().map(::decryptEntry)
            allEntries.forEach { entry ->
                val currentTags = entry.tagsCsv
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                if (currentTags.any { it.equals(cleanTarget, ignoreCase = true) }) {
                    val remaining = currentTags.filterNot { it.equals(cleanTarget, ignoreCase = true) }
                    entryDao.updateEntry(
                        encryptEntry(
                            entry.copy(
                                tagsCsv = remaining.joinToString(", "),
                                updatedAt = now
                            )
                        )
                    )
                }
            }
        }
    }

    suspend fun setAppLockSecret(
        secret: String,
        pinLength: Int = if (secret.length == 6) 6 else 4,
        authType: AppLockAuthType = if (pinLength == 6) AppLockAuthType.PIN_6 else AppLockAuthType.PIN_4,
        lockOnLaunch: Boolean = true,
        immediateLock: Boolean = true
    ) {
        val salt = SecurityLockHelper.generateSaltBase64()
        val hash = SecurityLockHelper.hashSecret(secret, salt)
        prefsStore.setAppLockCredentials(
            hash = hash,
            salt = salt,
            pinLength = if (authType == AppLockAuthType.PIN_6) 6 else 4,
            authType = authType,
            lockOnLaunch = lockOnLaunch,
            immediateLock = immediateLock
        )
    }

    suspend fun setAppLockOnLaunch(enabled: Boolean) = prefsStore.setAppLockOnLaunch(enabled)

    suspend fun setAppLockImmediate(enabled: Boolean) = prefsStore.setAppLockImmediate(enabled)

    suspend fun setAppLockScreenCaptureBlocked(enabled: Boolean) =
        prefsStore.setAppLockScreenCaptureBlocked(enabled)

    suspend fun setAppLockCooldownEnabled(enabled: Boolean) =
        prefsStore.setAppLockCooldownEnabled(enabled)

    suspend fun clearAppLock() = prefsStore.clearAppLock()

    suspend fun verifyAppLock(candidate: String): Boolean {
        val prefs = preferencesFlow.first()
        return SecurityLockHelper.verifySecret(candidate, prefs.appLockSalt, prefs.appLockHash)
    }

    suspend fun verifyAppLockWithCooldown(
        candidate: String,
        nowMs: Long = System.currentTimeMillis()
    ): PinVerifyOutcome {
        val prefs = preferencesFlow.first()
        if (!prefs.appLockEnabled) {
            return PinVerifyOutcome(success = true)
        }
        if (prefs.appLockCooldownEnabled) {
            val activeLockSec = SecurityLockHelper.remainingCooldownSeconds(prefs.appLockoutUntilMs, nowMs)
            if (activeLockSec > 0) {
                return PinVerifyOutcome(
                    success = false,
                    failedAttempts = prefs.failedPinAttempts,
                    lockoutSeconds = activeLockSec,
                    remainingBeforeCooldown = 0
                )
            }
        }
        val matched = SecurityLockHelper.verifySecret(candidate, prefs.appLockSalt, prefs.appLockHash)
        if (matched) {
            prefsStore.resetPinFailureState()
            return PinVerifyOutcome(success = true)
        }
        val (attempts, lockoutUntil) = prefsStore.recordFailedPinAttempt(nowMs)
        val lockSec = if (prefs.appLockCooldownEnabled) {
            SecurityLockHelper.remainingCooldownSeconds(lockoutUntil, nowMs)
        } else {
            0
        }
        val remaining = (SecurityLockHelper.MAX_ATTEMPTS_BEFORE_COOLDOWN - attempts).coerceAtLeast(0)
        return PinVerifyOutcome(
            success = false,
            failedAttempts = attempts,
            lockoutSeconds = lockSec,
            remainingBeforeCooldown = remaining
        )
    }

    suspend fun importAndSetWallpaper(uri: Uri): Boolean {
        val previousPath = preferencesFlow.first().customWallpaperPath
        val imported = fileVaultManager.importFromUri(uri, subfolder = "wallpapers") ?: return false
        prefsStore.setCustomWallpaperPath(imported.localPath)
        if (!previousPath.isNullOrBlank() && previousPath != imported.localPath) {
            fileVaultManager.deleteLocalFile(previousPath)
        }
        return true
    }

    suspend fun clearCustomWallpaper() {
        val prefs = preferencesFlow.first()
        val previousPath = prefs.customWallpaperPath
        prefsStore.setCustomWallpaperPath(null)
        prefsStore.setThemeMode(
            if (prefs.isDarkMode) BoardThemeMode.HIGH_CONTRAST_DARK else BoardThemeMode.DAYLIGHT_CORK
        )
        fileVaultManager.deleteLocalFile(previousPath)
    }

    suspend fun exportFullBackupZip(destinationUri: Uri): Result<ZipBackupSummary> {
        val folders = folderDao.getAllFoldersOnce()
        val merges = mergeDao.getAllMergesOnce()
        val entries = entryDao.getAllEntriesOnce().map(::decryptEntry)
        val revisions = revisionDao.getAllRevisionsOnce().map(::decryptRevision)
        return zipExporter.exportToUri(destinationUri, folders, merges, entries, revisions)
    }
}
