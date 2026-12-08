package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.local.FolderEntity
import com.example.data.model.EntryType
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

data class OcrScanResult(
    val extractedText: String,
    val generatedTags: List<String>
)

class OcrTaggingEngine(
    private val context: Context,
    private val fileVaultManager: FileVaultManager
) {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "from", "have", "your", "are",
        "was", "were", "will", "been", "being", "about", "into", "over", "after",
        "before", "http", "https", "www", "com", "org", "net", "page", "file", "note",
        "text", "data", "using", "based", "when", "what", "which", "where", "there",
        "their", "they", "them", "then", "than", "also", "more", "some", "such",
        "only", "very", "just", "like", "make", "made", "each", "other", "could",
        "would", "should", "can", "not", "but", "you", "all", "any", "how", "why"
    )

    suspend fun scanAndExtract(
        entryType: EntryType,
        title: String,
        content: String,
        localFilePath: String?
    ): OcrScanResult = withContext(Dispatchers.Default) {
        val extractedText = when (entryType) {
            EntryType.IMAGE -> {
                if (!localFilePath.isNullOrBlank()) {
                    recognizeImageFile(localFilePath)
                } else ""
            }
            EntryType.PDF -> {
                if (!localFilePath.isNullOrBlank()) {
                    val bitmaps = fileVaultManager.renderPdfPages(localFilePath, maxPages = 4)
                    val pagesText = buildString {
                        bitmaps.forEachIndexed { idx, bmp ->
                            val text = recognizeBitmap(bmp)
                            bmp.recycle()
                            if (text.isNotBlank()) {
                                if (isNotEmpty()) append("\n\n")
                                append("[Page ${idx + 1}]\n")
                                append(text)
                            }
                        }
                    }
                    pagesText
                } else ""
            }
            EntryType.MARKDOWN, EntryType.DOCUMENT -> {
                if (!localFilePath.isNullOrBlank()) {
                    fileVaultManager.readUtf8Text(localFilePath, maxChars = 40_000)
                } else ""
            }
            else -> ""
        }

        val combinedText = listOf(title, content, extractedText)
            .filter { it.isNotBlank() }
            .joinToString("\n")

        val generatedTags = extractKeywords(combinedText, entryType)
        OcrScanResult(
            extractedText = extractedText.trim(),
            generatedTags = generatedTags
        )
    }

    private suspend fun recognizeImageFile(path: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            if (!file.exists()) return@withContext ""
            val image = InputImage.fromFilePath(context, Uri.fromFile(file))
            recognizeInputImage(image)
        }.getOrDefault("")
    }

    private suspend fun recognizeBitmap(bitmap: Bitmap): String {
        return runCatching {
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizeInputImage(image)
        }.getOrDefault("")
    }

    private suspend fun recognizeInputImage(image: InputImage): String =
        suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result.text.orEmpty())
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume("")
                }
        }

    fun extractKeywords(text: String, entryType: EntryType): List<String> {
        val baseTag = when (entryType) {
            EntryType.AI_CHAT -> "ai-chat"
            EntryType.PROMPT -> "prompt"
            EntryType.LINK -> "bookmark"
            EntryType.IMAGE -> "visual"
            EntryType.PDF -> "pdf-doc"
            EntryType.MARKDOWN -> "markdown"
            EntryType.DOCUMENT -> "document"
            EntryType.NOTE -> "note"
        }

        val tokenRegex = Regex("[\\p{L}\\p{N}_-]{3,24}")
        val counts = linkedMapOf<String, Int>()
        tokenRegex.findAll(text).forEach { match ->
            val raw = match.value
            val normalized = raw.lowercase()
            if (normalized !in stopWords && !normalized.all { it.isDigit() }) {
                counts[normalized] = (counts[normalized] ?: 0) + 1
            }
        }

        val topTokens = counts.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(4)

        return (listOf(baseTag) + topTokens).distinct().take(5)
    }

    fun suggestContextTags(
        currentInput: String,
        existingUsedTags: List<String>,
        selectedFolder: FolderEntity?,
        entryType: EntryType
    ): List<String> {
        val token = currentInput.substringAfterLast(",").trim().lowercase()
        val typeDefaults = when (entryType) {
            EntryType.AI_CHAT -> listOf("ai-chat", "llm", "conversation", "insights")
            EntryType.PROMPT -> listOf("prompt", "template", "system-prompt", "workflow")
            EntryType.LINK -> listOf("reference", "reading", "web", "inspiration")
            EntryType.IMAGE -> listOf("screenshot", "design", "visual", "ocr")
            EntryType.PDF -> listOf("pdf", "paper", "manual", "report")
            EntryType.MARKDOWN -> listOf("markdown", "docs", "spec", "readme")
            EntryType.DOCUMENT -> listOf("document", "archive", "draft", "notes")
            EntryType.NOTE -> listOf("quick-note", "idea", "todo", "reminder")
        }

        val folderSuggestions = selectedFolder?.name
            ?.split(Regex("[\\s/_-]+"))
            ?.map { it.trim().lowercase() }
            ?.filter { it.length >= 2 }
            .orEmpty()

        val matchedExisting = if (token.isBlank()) {
            existingUsedTags
        } else {
            existingUsedTags.filter { it.lowercase().contains(token) }
        }

        val contextPool = (folderSuggestions + typeDefaults)
            .filter { suggestion ->
                token.isBlank() || suggestion.lowercase().contains(token)
            }

        return (matchedExisting + contextPool)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(10)
    }

    fun suggestAutoFolderId(
        title: String,
        content: String,
        tags: List<String>,
        entryType: EntryType,
        folders: List<FolderEntity>
    ): Long? {
        if (folders.isEmpty()) return null
        val haystack = (listOf(title, content) + tags).joinToString(" ").lowercase()
        val directMatch = folders.firstOrNull { folder ->
            val fname = folder.name.lowercase()
            haystack.contains(fname) ||
                fname.split(Regex("[\\s_-]+")).any { part -> part.length >= 3 && haystack.contains(part) }
        }
        if (directMatch != null) return directMatch.id

        val typeHints = when (entryType) {
            EntryType.AI_CHAT, EntryType.PROMPT -> listOf("ai", "prompt", "llm", "gpt", "gemini", "claude")
            EntryType.LINK -> listOf("link", "bookmark", "research", "reading", "web", "video")
            EntryType.IMAGE -> listOf("design", "image", "visual", "asset", "screenshot", "art")
            EntryType.PDF, EntryType.DOCUMENT, EntryType.MARKDOWN -> listOf("doc", "paper", "study", "project", "spec")
            EntryType.NOTE -> listOf("note", "idea", "journal", "personal")
        }

        return folders.firstOrNull { folder ->
            val fname = folder.name.lowercase()
            typeHints.any { hint -> fname.contains(hint) }
        }?.id
    }
}
