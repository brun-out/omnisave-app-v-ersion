package com.example.service

import android.content.Context
import android.net.Uri
import com.example.data.local.ArchiveEntryEntity
import com.example.data.local.EntryRevisionEntity
import com.example.data.local.FolderEntity
import com.example.data.local.ProjectMergeEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ZipBackupSummary(
    val entryCount: Int,
    val fileCount: Int,
    val folderCount: Int
)

class ZipBackupExporter(
    private val context: Context,
    private val fileVaultManager: FileVaultManager = FileVaultManager(context)
) {

    suspend fun exportToUri(
        destinationUri: Uri,
        folders: List<FolderEntity>,
        merges: List<ProjectMergeEntity>,
        entries: List<ArchiveEntryEntity>,
        revisions: List<EntryRevisionEntity>
    ): Result<ZipBackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val manifest = JSONObject().apply {
                put("app", "OmniSave")
                put("encoding", "UTF-8")
                put("exportedAt", System.currentTimeMillis())
                put("folders", JSONArray().apply {
                    folders.forEach { f ->
                        put(JSONObject().apply {
                            put("id", f.id)
                            put("name", f.name)
                            put("colorHex", f.colorHex)
                            put("createdAt", f.createdAt)
                        })
                    }
                })
                put("projectMerges", JSONArray().apply {
                    merges.forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("folderAId", m.folderAId)
                            put("folderBId", m.folderBId)
                            put("createdAt", m.createdAt)
                        })
                    }
                })
                put("entries", JSONArray().apply {
                    entries.forEach { e ->
                        put(JSONObject().apply {
                            put("id", e.id)
                            put("type", e.type)
                            put("title", e.title)
                            put("content", e.content)
                            put("url", e.url)
                            put("ogTitle", e.ogTitle)
                            put("ogDescription", e.ogDescription)
                            put("ogImageUrl", e.ogImageUrl)
                            put("originalFileName", e.originalFileName)
                            put("mimeType", e.mimeType)
                            put("folderId", e.folderId)
                            put("tagsCsv", e.tagsCsv)
                            put("ocrExtractedText", e.ocrExtractedText)
                            put("isPinned", e.isPinned)
                            put("isStarred", e.isStarred)
                            put("isArchived", e.isArchived)
                            put("isTrashed", e.isTrashed)
                            put("isLocked", e.isLocked)
                            put("reminderAt", e.reminderAt)
                            put("createdAt", e.createdAt)
                            put("updatedAt", e.updatedAt)
                        })
                    }
                })
                put("revisions", JSONArray().apply {
                    revisions.forEach { r ->
                        put(JSONObject().apply {
                            put("id", r.id)
                            put("entryId", r.entryId)
                            put("versionNumber", r.versionNumber)
                            put("title", r.title)
                            put("content", r.content)
                            put("tagsCsv", r.tagsCsv)
                            put("summary", r.summary)
                            put("createdAt", r.createdAt)
                        })
                    }
                })
            }

            var exportedFilesCount = 0
            val usedZipPaths = HashSet<String>()

            context.contentResolver.openOutputStream(destinationUri)?.use { rawOut ->
                ZipOutputStream(rawOut).use { zip ->
                    zip.putNextEntry(ZipEntry("omnisave_manifest.json"))
                    zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()

                    for (entry in entries.filter { !it.isTrashed }) {
                        val safeTitle = entry.title
                            .ifBlank { "entry_${entry.id}" }
                            .replace(Regex("[^\\p{L}\\p{N}._-]"), "_")
                            .take(48)
                        var notePath = "notes/${entry.id}_$safeTitle.md"
                        if (!usedZipPaths.add(notePath)) {
                            notePath = "notes/${entry.id}_${System.nanoTime()}.md"
                            usedZipPaths.add(notePath)
                        }
                        val mdBody = buildString {
                            appendLine("---")
                            appendLine("title: \"${entry.title.replace("\"", "'")}\"")
                            appendLine("type: ${entry.type}")
                            if (entry.tagsCsv.isNotBlank()) appendLine("tags: [${entry.tagsCsv}]")
                            appendLine("pinned: ${entry.isPinned}")
                            appendLine("starred: ${entry.isStarred}")
                            appendLine("createdAt: ${entry.createdAt}")
                            appendLine("---")
                            appendLine()
                            appendLine("# ${entry.title}")
                            appendLine()
                            if (!entry.url.isNullOrBlank()) appendLine("- URL: ${entry.url}")
                            appendLine()
                            if (entry.content.isNotBlank()) {
                                appendLine(entry.content)
                                appendLine()
                            }
                            if (entry.ocrExtractedText.isNotBlank()) {
                                appendLine("## OCR / Scanned Text")
                                appendLine(entry.ocrExtractedText)
                            }
                        }
                        zip.putNextEntry(ZipEntry(notePath))
                        zip.write(mdBody.toByteArray(Charsets.UTF_8))
                        zip.closeEntry()

                        val localPath = entry.localFilePath
                        if (!localPath.isNullOrBlank()) {
                            val decryptedBytes = fileVaultManager.readBytes(localPath)
                            if (decryptedBytes != null) {
                                val file = File(localPath)
                                val attachmentName = (entry.originalFileName ?: file.name)
                                    .replace(Regex("[^\\p{L}\\p{N}._-]"), "_")
                                var attachmentPath = "attachments/${entry.id}_$attachmentName"
                                if (!usedZipPaths.add(attachmentPath)) {
                                    attachmentPath = "attachments/${entry.id}_${file.name}"
                                }
                                zip.putNextEntry(ZipEntry(attachmentPath))
                                zip.write(decryptedBytes)
                                zip.closeEntry()
                                exportedFilesCount++
                            }
                        }
                    }
                }
            } ?: error("Unable to open output stream for backup archive.")

            ZipBackupSummary(
                entryCount = entries.size,
                fileCount = exportedFilesCount,
                folderCount = folders.size
            )
        }
    }
}
