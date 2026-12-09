package com.example.service

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.EntryType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.zip.ZipInputStream

data class ImportedNoteRecord(
    val legacyId: Long? = null,
    val type: EntryType = EntryType.NOTE,
    val title: String,
    val content: String,
    val url: String? = null,
    val tags: List<String> = emptyList(),
    val folderName: String? = null,
    val legacyFolderId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = true,
    val isStarred: Boolean = false,
    val isArchived: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val isLocked: Boolean = false,
    val reminderAt: Long? = null,
    val originalFileName: String? = null,
    val mimeType: String? = null,
    val localFilePath: String? = null,
    val ocrExtractedText: String = ""
)

data class ImportedFolderRecord(
    val legacyId: Long? = null,
    val name: String,
    val colorHex: Long = 0xFFE07A5F,
    val createdAt: Long = System.currentTimeMillis()
)

data class ImportedRevisionRecord(
    val legacyEntryId: Long,
    val versionNumber: Int,
    val title: String,
    val content: String,
    val tagsCsv: String,
    val summary: String,
    val createdAt: Long
)

data class ImportedBatchResult(
    val folders: List<ImportedFolderRecord> = emptyList(),
    val notes: List<ImportedNoteRecord> = emptyList(),
    val revisions: List<ImportedRevisionRecord> = emptyList()
)

class NoteImportManager(
    private val context: Context,
    private val fileVaultManager: FileVaultManager
) {

    suspend fun parseUri(uri: Uri): Result<ImportedBatchResult> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri).orEmpty()
            var displayName = "imported_${System.currentTimeMillis()}"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }
            }
            displayName = DocumentFormatEngine.normalizeUtf8(displayName)

            val lowerName = displayName.lowercase(Locale.US)
            val isZip = lowerName.endsWith(".zip") || mimeType.contains("zip")

            when {
                isZip -> parseZipUri(uri)
                lowerName.endsWith(".pdf") || mimeType.equals("application/pdf", ignoreCase = true) -> {
                    ImportedBatchResult(notes = listOf(parsePdfUri(uri, displayName)))
                }
                lowerName.endsWith(".docx") || mimeType.contains("wordprocessingml") -> {
                    ImportedBatchResult(notes = listOf(parseDocxUri(uri, displayName, mimeType)))
                }
                lowerName.endsWith(".doc") || mimeType.equals("application/msword", ignoreCase = true) -> {
                    ImportedBatchResult(notes = listOf(parseLegacyDocUri(uri, displayName, mimeType)))
                }
                else -> {
                    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Cannot read selected file")
                    val text = DocumentFormatEngine.normalizeUtf8(bytes.toString(Charsets.UTF_8))
                    when {
                        lowerName.endsWith(".json") || mimeType.contains("json") ->
                            parseJsonContent(text, displayName)
                        lowerName.endsWith(".md") || lowerName.endsWith(".markdown") || mimeType.contains("markdown") ->
                            ImportedBatchResult(notes = listOf(parseMarkdown(text, displayName, null)))
                        else ->
                            ImportedBatchResult(notes = listOf(parsePlainText(text, displayName, null)))
                    }
                }
            }
        }
    }

    private suspend fun parsePdfUri(uri: Uri, displayName: String): ImportedNoteRecord {
        val imported = fileVaultManager.importFromUri(uri, subfolder = "pdfs")
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
        val selectableText = DocumentFormatEngine.extractSelectableTextFromPdfBytes(bytes)
        val now = System.currentTimeMillis()
        val title = displayName.substringBeforeLast(".").ifBlank { "Imported PDF" }
        val inlineTags = extractInlineHashtags(selectableText)
        return ImportedNoteRecord(
            type = EntryType.PDF,
            title = DocumentFormatEngine.normalizeUtf8(title),
            content = selectableText.take(6000),
            tags = (listOf("pdf") + inlineTags).distinctBy { it.lowercase() }.take(10),
            createdAt = now,
            updatedAt = now,
            originalFileName = displayName,
            mimeType = "application/pdf",
            localFilePath = imported?.localPath,
            ocrExtractedText = selectableText
        )
    }

    private suspend fun parseDocxUri(uri: Uri, displayName: String, rawMime: String): ImportedNoteRecord {
        val imported = fileVaultManager.importFromUri(uri, subfolder = "docs")
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
        val extracted = DocumentFormatEngine.extractTextFromDocxBytes(bytes)
        val now = System.currentTimeMillis()
        val title = displayName.substringBeforeLast(".").ifBlank { "Imported Word Document" }
        val inlineTags = extractInlineHashtags(extracted)
        return ImportedNoteRecord(
            type = EntryType.DOCUMENT,
            title = DocumentFormatEngine.normalizeUtf8(title),
            content = extracted,
            tags = (listOf("docx", "document") + inlineTags).distinctBy { it.lowercase() }.take(10),
            createdAt = now,
            updatedAt = now,
            originalFileName = displayName,
            mimeType = rawMime.ifBlank { "application/vnd.openxmlformats-officedocument.wordprocessingml.document" },
            localFilePath = imported?.localPath,
            ocrExtractedText = extracted
        )
    }

    private suspend fun parseLegacyDocUri(uri: Uri, displayName: String, rawMime: String): ImportedNoteRecord {
        val imported = fileVaultManager.importFromUri(uri, subfolder = "docs")
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
        val extracted = DocumentFormatEngine.extractReadableTextFromLegacyDocBytes(bytes)
        val now = System.currentTimeMillis()
        val title = displayName.substringBeforeLast(".").ifBlank { "Imported Document" }
        val inlineTags = extractInlineHashtags(extracted)
        return ImportedNoteRecord(
            type = EntryType.DOCUMENT,
            title = DocumentFormatEngine.normalizeUtf8(title),
            content = extracted,
            tags = (listOf("doc", "document") + inlineTags).distinctBy { it.lowercase() }.take(10),
            createdAt = now,
            updatedAt = now,
            originalFileName = displayName,
            mimeType = rawMime.ifBlank { "application/msword" },
            localFilePath = imported?.localPath,
            ocrExtractedText = extracted
        )
    }

    private fun parseZipUri(uri: Uri): ImportedBatchResult {
        val resolver = context.contentResolver
        val folders = mutableListOf<ImportedFolderRecord>()
        val notes = mutableListOf<ImportedNoteRecord>()
        val revisions = mutableListOf<ImportedRevisionRecord>()
        val attachmentPathsByEntryId = mutableMapOf<Long, Pair<String, String>>()
        var manifestJsonText: String? = null
        val fallbackFiles = mutableListOf<Triple<String, String, String?>>()

        val attachmentsDir = File(context.filesDir, "vault/imported_attachments").apply { mkdirs() }

        resolver.openInputStream(uri)?.use { rawIn ->
            ZipInputStream(rawIn).use { zip ->
                var zipEntry = zip.nextEntry
                var processedEntries = 0
                while (zipEntry != null && processedEntries < 1000) {
                    processedEntries++
                    val rawName = zipEntry.name
                    if (!zipEntry.isDirectory && !rawName.contains("..") && !rawName.startsWith("/")) {
                        val lower = rawName.lowercase(Locale.US)
                        if (rawName == "omnisave_manifest.json" || lower.endsWith("/omnisave_manifest.json")) {
                            manifestJsonText = readEntryUtf8(zip, maxBytes = 8 * 1024 * 1024)
                        } else if (lower.startsWith("attachments/")) {
                            val baseName = File(rawName).name.replace(Regex("[^\\p{L}\\p{M}\\p{N}._-]"), "_")
                            val entryIdPrefix = baseName.substringBefore("_").toLongOrNull()
                            val destFile = File(attachmentsDir, "${UUID.randomUUID().toString().take(8)}_$baseName")
                            if (destFile.canonicalPath.startsWith(attachmentsDir.canonicalPath + File.separator)) {
                                destFile.outputStream().use { out ->
                                    copyBounded(zip, out, maxBytes = 25 * 1024 * 1024)
                                }
                                if (entryIdPrefix != null) {
                                    attachmentPathsByEntryId[entryIdPrefix] =
                                        destFile.absolutePath to baseName.substringAfter("_", baseName)
                                }
                            }
                        } else if (lower.endsWith(".md") || lower.endsWith(".markdown") ||
                            lower.endsWith(".txt") || lower.endsWith(".json") ||
                            lower.endsWith(".docx") || lower.endsWith(".doc")
                        ) {
                            val segments = rawName.split("/").filter { it.isNotBlank() }
                            val folderHint = if (segments.size >= 2) {
                                val parent = segments[segments.size - 2]
                                if (parent.equals("notes", ignoreCase = true)) null else parent
                            } else {
                                null
                            }
                            if (lower.endsWith(".docx") || lower.endsWith(".doc")) {
                                val rawBytes = readEntryBytes(zip, maxBytes = 8 * 1024 * 1024)
                                val extracted = if (lower.endsWith(".docx")) {
                                    DocumentFormatEngine.extractTextFromDocxBytes(rawBytes)
                                } else {
                                    DocumentFormatEngine.extractReadableTextFromLegacyDocBytes(rawBytes)
                                }
                                val fileName = File(rawName).name
                                notes.add(
                                    ImportedNoteRecord(
                                        type = EntryType.DOCUMENT,
                                        title = DocumentFormatEngine.normalizeUtf8(fileName.substringBeforeLast(".")),
                                        content = extracted,
                                        tags = (listOf("document") + extractInlineHashtags(extracted)).distinct(),
                                        folderName = folderHint,
                                        originalFileName = fileName,
                                        mimeType = if (lower.endsWith(".docx")) {
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                        } else {
                                            "application/msword"
                                        },
                                        ocrExtractedText = extracted
                                    )
                                )
                            } else {
                                val text = readEntryUtf8(zip, maxBytes = 2 * 1024 * 1024)
                                fallbackFiles.add(Triple(rawName, text, folderHint))
                            }
                        }
                    }
                    zip.closeEntry()
                    zipEntry = zip.nextEntry
                }
            }
        } ?: error("Cannot open ZIP archive")

        val manifest = manifestJsonText
        if (!manifest.isNullOrBlank()) {
            val manifestResult = parseJsonContent(manifest, "omnisave_manifest.json")
            folders.addAll(manifestResult.folders)
            revisions.addAll(manifestResult.revisions)
            manifestResult.notes.forEach { note ->
                val attached = note.legacyId?.let { attachmentPathsByEntryId[it] }
                notes.add(
                    if (attached != null) {
                        note.copy(
                            localFilePath = attached.first,
                            originalFileName = note.originalFileName ?: attached.second
                        )
                    } else {
                        note
                    }
                )
            }
            return ImportedBatchResult(folders = folders, notes = notes, revisions = revisions)
        }

        fallbackFiles.forEach { (path, text, folderHint) ->
            val fileName = File(path).name
            val lower = fileName.lowercase(Locale.US)
            when {
                lower.endsWith(".json") -> {
                    val parsed = parseJsonContent(text, fileName, defaultFolder = folderHint)
                    folders.addAll(parsed.folders)
                    notes.addAll(parsed.notes)
                    revisions.addAll(parsed.revisions)
                }
                lower.endsWith(".md") || lower.endsWith(".markdown") -> {
                    notes.add(parseMarkdown(text, fileName, folderHint))
                }
                else -> {
                    notes.add(parsePlainText(text, fileName, folderHint))
                }
            }
        }

        return ImportedBatchResult(
            folders = folders.distinctBy { it.name.lowercase(Locale.US) },
            notes = notes,
            revisions = revisions
        )
    }

    fun parseMarkdown(rawText: String, fileName: String, folderHint: String?): ImportedNoteRecord {
        var working = rawText.replace("\r\n", "\n")
        var fmTitle: String? = null
        var fmFolder: String? = folderHint
        val fmTags = mutableListOf<String>()
        var fmCreated: Long? = null
        var fmUpdated: Long? = null
        var fmType: EntryType = EntryType.MARKDOWN
        var fmPinned = true
        var fmStarred = false

        if (working.startsWith("---\n")) {
            val endIdx = working.indexOf("\n---", startIndex = 4)
            if (endIdx > 4) {
                val frontmatter = working.substring(4, endIdx)
                working = working.substring(endIdx + 4).trimStart('\n')
                var readingTagsList = false
                frontmatter.lines().forEach { line ->
                    val trimmed = line.trim()
                    if (readingTagsList && trimmed.startsWith("- ")) {
                        fmTags.add(trimmed.removePrefix("- ").trim().trim('"', '\''))
                    } else {
                        readingTagsList = false
                        val colonIdx = trimmed.indexOf(':')
                        if (colonIdx > 0) {
                            val key = trimmed.substring(0, colonIdx).trim().lowercase(Locale.US)
                            val value = trimmed.substring(colonIdx + 1).trim().trim('"', '\'')
                            when (key) {
                                "title" -> if (value.isNotBlank()) fmTitle = value
                                "folder", "category" -> if (value.isNotBlank()) fmFolder = value
                                "type" -> fmType = EntryType.fromName(value.uppercase(Locale.US))
                                "pinned" -> fmPinned = value.equals("true", ignoreCase = true)
                                "starred", "favorite" -> fmStarred = value.equals("true", ignoreCase = true)
                                "created", "createdat", "date" -> fmCreated = parseTimestamp(value)
                                "updated", "updatedat" -> fmUpdated = parseTimestamp(value)
                                "tags" -> {
                                    if (value.isBlank()) {
                                        readingTagsList = true
                                    } else {
                                        value.removePrefix("[").removeSuffix("]")
                                            .split(",")
                                            .map { it.trim().trim('"', '\'', '#') }
                                            .filter { it.isNotBlank() }
                                            .let { fmTags.addAll(it) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val headingTitle = working.lines()
            .firstOrNull { it.trim().startsWith("# ") }
            ?.trim()
            ?.removePrefix("# ")
            ?.trim()

        val resolvedTitle = fmTitle
            ?: headingTitle?.takeIf { it.isNotBlank() }
            ?: fileName.substringBeforeLast(".").ifBlank { "Imported Note" }

        val inlineTags = extractInlineHashtags(working)
        val mergedTags = (fmTags + inlineTags).distinctBy { it.lowercase() }.take(10)
        val now = System.currentTimeMillis()

        return ImportedNoteRecord(
            type = fmType,
            title = resolvedTitle,
            content = working.trim(),
            tags = mergedTags,
            folderName = fmFolder,
            createdAt = fmCreated ?: now,
            updatedAt = fmUpdated ?: fmCreated ?: now,
            isPinned = fmPinned,
            isStarred = fmStarred,
            originalFileName = fileName,
            mimeType = "text/markdown"
        )
    }

    fun parsePlainText(rawText: String, fileName: String, folderHint: String?): ImportedNoteRecord {
        val clean = rawText.replace("\r\n", "\n").trim()
        val firstLine = clean.lines().firstOrNull { it.isNotBlank() }?.trim()
        val baseFileTitle = fileName.substringBeforeLast(".").ifBlank { "Imported Text" }
        val resolvedTitle = if (firstLine != null && firstLine.length in 2..64 && !firstLine.startsWith("http")) {
            firstLine
        } else {
            baseFileTitle
        }
        val tags = extractInlineHashtags(clean).take(10)
        val now = System.currentTimeMillis()

        return ImportedNoteRecord(
            type = EntryType.NOTE,
            title = resolvedTitle,
            content = clean,
            tags = tags,
            folderName = folderHint,
            createdAt = now,
            updatedAt = now,
            originalFileName = fileName,
            mimeType = "text/plain"
        )
    }

    fun parseJsonContent(
        rawJson: String,
        fileName: String,
        defaultFolder: String? = null
    ): ImportedBatchResult {
        val trimmed = rawJson.trim()
        val folders = mutableListOf<ImportedFolderRecord>()
        val notes = mutableListOf<ImportedNoteRecord>()
        val revisions = mutableListOf<ImportedRevisionRecord>()

        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                notes.add(parseJsonNoteObject(obj, fileName, defaultFolder))
            }
            return ImportedBatchResult(notes = notes)
        }

        val root = JSONObject(trimmed)

        if (root.has("entries") && root.optJSONArray("entries") != null) {
            root.optJSONArray("folders")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val name = f.optNonNullString("name") ?: continue
                    folders.add(
                        ImportedFolderRecord(
                            legacyId = if (f.has("id") && !f.isNull("id")) f.optLong("id") else null,
                            name = name,
                            colorHex = f.optLong("colorHex", 0xFFE07A5F),
                            createdAt = f.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val folderNamesById = folders.mapNotNull { f ->
                f.legacyId?.let { id -> id to f.name }
            }.toMap()

            val entriesArr = root.optJSONArray("entries") ?: JSONArray()
            for (i in 0 until entriesArr.length()) {
                val e = entriesArr.optJSONObject(i) ?: continue
                val legacyFolderId = if (e.has("folderId") && !e.isNull("folderId")) e.optLong("folderId") else null
                val folderHint = e.optNonNullString("folderName")
                    ?: legacyFolderId?.let { folderNamesById[it] }
                    ?: defaultFolder
                notes.add(parseJsonNoteObject(e, fileName, folderHint))
            }

            root.optJSONArray("revisions")?.let { revArr ->
                for (i in 0 until revArr.length()) {
                    val r = revArr.optJSONObject(i) ?: continue
                    revisions.add(
                        ImportedRevisionRecord(
                            legacyEntryId = r.optLong("entryId"),
                            versionNumber = r.optInt("versionNumber", 1),
                            title = r.optNonNullString("title").orEmpty(),
                            content = r.optNonNullString("content").orEmpty(),
                            tagsCsv = r.optNonNullString("tagsCsv").orEmpty(),
                            summary = r.optNonNullString("summary") ?: "Imported revision",
                            createdAt = r.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
            return ImportedBatchResult(folders = folders, notes = notes, revisions = revisions)
        }

        if (root.has("notes") && root.optJSONArray("notes") != null) {
            val arr = root.optJSONArray("notes") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                notes.add(parseJsonNoteObject(obj, fileName, defaultFolder))
            }
            return ImportedBatchResult(notes = notes)
        }

        notes.add(parseJsonNoteObject(root, fileName, defaultFolder))
        return ImportedBatchResult(notes = notes)
    }

    private fun parseJsonNoteObject(
        obj: JSONObject,
        fallbackFileName: String,
        defaultFolder: String?
    ): ImportedNoteRecord {
        val now = System.currentTimeMillis()
        val title = obj.optNonNullString("title")
            ?: obj.optNonNullString("name")
            ?: fallbackFileName.substringBeforeLast(".").ifBlank { "Imported JSON Note" }

        val content = obj.optNonNullString("content")
            ?: obj.optNonNullString("body")
            ?: obj.optNonNullString("text")
            ?: ""

        val tags = mutableListOf<String>()
        val tagsArr = obj.optJSONArray("tags")
        if (tagsArr != null) {
            for (i in 0 until tagsArr.length()) {
                if (tagsArr.isNull(i)) continue
                val t = tagsArr.optString(i).trim().removePrefix("#")
                if (t.isNotBlank()) tags.add(t)
            }
        } else {
            val csv = obj.optNonNullString("tagsCsv") ?: obj.optNonNullString("tags").orEmpty()
            csv.split(",").map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }.let { tags.addAll(it) }
        }

        val folderName = obj.optNonNullString("folderName")
            ?: obj.optNonNullString("folder")?.takeIf { !it.startsWith("{") }
            ?: defaultFolder

        val legacyFolderId = if (obj.has("folderId") && !obj.isNull("folderId")) obj.optLong("folderId") else null
        val typeStr = obj.optNonNullString("type")?.uppercase(Locale.US).orEmpty()
        val type = if (typeStr.isNotBlank()) EntryType.fromName(typeStr) else EntryType.NOTE

        val createdAt = parseAnyTimestamp(obj, "createdAt", "created_at", "dateCreated") ?: now
        val updatedAt = parseAnyTimestamp(obj, "updatedAt", "updated_at", "dateModified") ?: createdAt
        val reminderAt = parseAnyTimestamp(obj, "reminderAt", "reminder_at")
        val isTrashed = obj.optBoolean("isTrashed", obj.optBoolean("trashed", false))
        val trashedAt = if (isTrashed) parseAnyTimestamp(obj, "trashedAt", "trashed_at") ?: updatedAt else null
        val isLocked = obj.optBoolean("isLocked", obj.optBoolean("locked", false))

        return ImportedNoteRecord(
            legacyId = if (obj.has("id") && !obj.isNull("id")) obj.optLong("id") else null,
            type = type,
            title = title,
            content = content,
            url = obj.optNonNullString("url"),
            tags = tags.distinctBy { it.lowercase() },
            folderName = folderName,
            legacyFolderId = legacyFolderId,
            createdAt = createdAt,
            updatedAt = updatedAt,
            isPinned = obj.optBoolean("isPinned", obj.optBoolean("pinned", true)),
            isStarred = obj.optBoolean("isStarred", obj.optBoolean("favorite", obj.optBoolean("starred", false))),
            isArchived = obj.optBoolean("isArchived", obj.optBoolean("archived", false)),
            isTrashed = isTrashed,
            trashedAt = trashedAt,
            isLocked = isLocked,
            reminderAt = reminderAt,
            originalFileName = obj.optNonNullString("originalFileName") ?: fallbackFileName,
            mimeType = obj.optNonNullString("mimeType") ?: "application/json",
            ocrExtractedText = obj.optNonNullString("ocrExtractedText").orEmpty()
        )
    }

    private fun JSONObject.optNonNullString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val raw = opt(key)
        if (raw == null || raw === JSONObject.NULL) return null
        return raw.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun parseAnyTimestamp(obj: JSONObject, vararg keys: String): Long? {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val raw = obj.opt(k)
            when (raw) {
                is Number -> return raw.toLong()
                is String -> parseTimestamp(raw)?.let { return it }
            }
        }
        return null
    }

    private fun parseTimestamp(raw: String): Long? {
        val trimmed = raw.trim()
        trimmed.toLongOrNull()?.let { return it }
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'" to true,
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" to true,
            "yyyy-MM-dd HH:mm:ss" to false,
            "yyyy-MM-dd" to false
        )
        for ((pattern, isUtc) in formats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    if (isUtc) timeZone = TimeZone.getTimeZone("UTC")
                }.parse(trimmed)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun extractInlineHashtags(text: String): List<String> {
        val clean = DocumentFormatEngine.normalizeUtf8(text)
        val regex = Regex("""(?:^|\s)#([\p{L}\p{M}\p{N}_-]{2,28})""")
        return regex.findAll(clean)
            .map { it.groupValues[1] }
            .distinctBy { it.lowercase() }
            .toList()
    }

    private fun readEntryUtf8(zip: ZipInputStream, maxBytes: Int): String {
        return DocumentFormatEngine.normalizeUtf8(readEntryBytes(zip, maxBytes).toString(Charsets.UTF_8))
    }

    private fun readEntryBytes(zip: ZipInputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        copyBounded(zip, baos, maxBytes)
        return baos.toByteArray()
    }

    private fun copyBounded(input: ZipInputStream, output: java.io.OutputStream, maxBytes: Int) {
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) break
            output.write(buffer, 0, read)
        }
    }
}
