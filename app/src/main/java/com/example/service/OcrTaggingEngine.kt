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
import java.util.Locale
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
        "would", "should", "can", "not", "but", "you", "all", "any", "how", "why",
        "এটি", "এবং", "করে", "জন্য", "থেকে", "হয়েছে", "হবে", "করতে", "আমাদের", "তার"
    )

    suspend fun scanAndExtract(
        entryType: EntryType,
        title: String,
        content: String,
        localFilePath: String?,
        url: String? = null
    ): OcrScanResult = withContext(Dispatchers.Default) {
        val extractedText = when (entryType) {
            EntryType.IMAGE -> {
                if (!localFilePath.isNullOrBlank()) {
                    recognizeImageFile(localFilePath)
                } else ""
            }
            EntryType.PDF -> {
                if (!localFilePath.isNullOrBlank()) {
                    val selectableText = runCatching {
                        val file = File(localFilePath)
                        if (file.exists()) DocumentFormatEngine.extractSelectableTextFromPdfBytes(file.readBytes())
                        else ""
                    }.getOrDefault("")
                    val bitmaps = fileVaultManager.renderPdfPages(localFilePath, maxPages = 4)
                    val ocrText = buildString {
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
                    listOf(selectableText, ocrText)
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString("\n\n")
                } else ""
            }
            EntryType.MARKDOWN, EntryType.DOCUMENT -> {
                if (!localFilePath.isNullOrBlank()) {
                    extractDocumentFileText(localFilePath)
                } else ""
            }
            else -> ""
        }

        val combinedText = listOf(title, content, extractedText)
            .filter { it.isNotBlank() }
            .joinToString("\n")

        val generatedTags = extractKeywords(combinedText, entryType, url)
        OcrScanResult(
            extractedText = DocumentFormatEngine.normalizeUtf8(extractedText.trim()),
            generatedTags = generatedTags
        )
    }

    private suspend fun extractDocumentFileText(localPath: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(localPath)
            if (!file.exists()) return@withContext ""
            val lower = file.name.lowercase(Locale.US)
            when {
                lower.endsWith(".docx") -> DocumentFormatEngine.extractTextFromDocxBytes(file.readBytes())
                lower.endsWith(".doc") -> DocumentFormatEngine.extractReadableTextFromLegacyDocBytes(file.readBytes())
                else -> DocumentFormatEngine.normalizeUtf8(fileVaultManager.readUtf8Text(localPath, maxChars = 40_000))
            }
        }.getOrDefault("")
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

    fun extractKeywords(
        text: String,
        entryType: EntryType,
        url: String? = null
    ): List<String> {
        val normalizedText = DocumentFormatEngine.normalizeUtf8(text)
        val combinedSource = listOfNotNull(normalizedText, url).joinToString(" ")
        val lower = combinedSource.lowercase(Locale.ROOT)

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

        val contextualTags = linkedSetOf<String>()

        // Platform / Domain contextual tagging
        when {
            lower.contains("youtube.com") || lower.contains("youtu.be") -> {
                contextualTags.add("youtube")
                contextualTags.add("video")
            }
            lower.contains("pinterest.") || lower.contains("pin.it") -> {
                contextualTags.add("pinterest")
                contextualTags.add("visual")
            }
            lower.contains("facebook.com") || lower.contains("fb.watch") || lower.contains("fb.com") -> {
                contextualTags.add("facebook")
                contextualTags.add("social")
            }
            lower.contains("wikipedia.org") -> {
                contextualTags.add("wikipedia")
                contextualTags.add("reference")
            }
            lower.contains("github.com") || lower.contains("gitlab.com") || lower.contains("stackoverflow.com") -> {
                contextualTags.add("dev")
                contextualTags.add("code")
            }
            lower.contains("arxiv.org") || lower.contains("scholar.google") -> {
                contextualTags.add("research")
                contextualTags.add("paper")
            }
        }

        // Semantic structure & topic contextual tagging
        if (Regex("\\|[^\\n]+\\|\\s*\\n\\s*\\|[\\s:\\-|]+\\|").containsMatchIn(normalizedText)) {
            contextualTags.add("table")
        }
        if (Regex("""-\s*\[[ xX]]""").containsMatchIn(normalizedText) ||
            lower.contains("todo") || lower.contains("checklist") || lower.contains("action item")
        ) {
            contextualTags.add("tasks")
        }
        if (normalizedText.contains("```") ||
            listOf("kotlin", "compose", "python", "javascript", "typescript", "sql", "gradle").any { it in lower }
        ) {
            contextualTags.add("code")
        }
        if (listOf("gemini", "claude", "gpt", "llm", "system prompt", "chatgpt", "ai agent").any { it in lower }) {
            contextualTags.add("ai")
        }
        if (listOf("budget", "invoice", "expense", "salary", "receipt", "payment", "৳", "$").any { it in lower }) {
            contextualTags.add("finance")
        }
        if (listOf("meeting", "minutes", "sprint", "roadmap", "deadline", "agenda").any { it in lower }) {
            contextualTags.add("meeting")
        }
        if (listOf("study", "lecture", "chapter", "exam", "summary", "syllabus", "notes").any { it in lower }) {
            contextualTags.add("study")
        }
        if (normalizedText.any { ch -> ch.code in 0x0980..0x09FF }) {
            contextualTags.add("বাংলা")
        }

        // Preserve Bengali / combining marks (\p{M}) alongside letters (\p{L}) and digits (\p{N})
        val tokenRegex = Regex("[\\p{L}\\p{M}\\p{N}_-]{2,28}")
        val counts = linkedMapOf<String, Int>()
        tokenRegex.findAll(normalizedText).forEach { match ->
            val clean = match.value.trim('-', '_')
            val tokenLower = clean.lowercase(Locale.ROOT)
            val letterCount = clean.count { it.isLetter() }
            if (clean.length >= 3 &&
                letterCount >= 2 &&
                tokenLower !in stopWords &&
                tokenLower !in contextualTags &&
                !tokenLower.all { it.isDigit() }
            ) {
                counts[clean] = (counts[clean] ?: 0) + 1
            }
        }

        val topTokens = counts.entries
            .sortedByDescending { it.value }
            .map { it.key.lowercase(Locale.ROOT) }
            .take(3)

        return (listOf(baseTag) + contextualTags.toList() + topTokens)
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(6)
    }

    fun suggestContextTags(
        currentInput: String,
        existingUsedTags: List<String>,
        selectedFolder: FolderEntity?,
        entryType: EntryType
    ): List<String> {
        val token = DocumentFormatEngine.normalizeUtf8(currentInput.substringAfterLast(",").trim())
            .lowercase(Locale.ROOT)
        val typeDefaults = when (entryType) {
            EntryType.AI_CHAT -> listOf("ai-chat", "llm", "conversation", "insights")
            EntryType.PROMPT -> listOf("prompt", "template", "system-prompt", "workflow")
            EntryType.LINK -> listOf("reference", "reading", "youtube", "wikipedia", "pinterest", "facebook")
            EntryType.IMAGE -> listOf("screenshot", "design", "visual", "ocr")
            EntryType.PDF -> listOf("pdf", "paper", "manual", "report")
            EntryType.MARKDOWN -> listOf("markdown", "table", "docs", "spec")
            EntryType.DOCUMENT -> listOf("document", "docx", "archive", "notes")
            EntryType.NOTE -> listOf("quick-note", "idea", "tasks", "বাংলা")
        }

        val folderSuggestions = selectedFolder?.name
            ?.split(Regex("[\\s/_-]+"))
            ?.map { it.trim().lowercase(Locale.ROOT) }
            ?.filter { it.length >= 2 }
            .orEmpty()

        val matchedExisting = if (token.isBlank()) {
            existingUsedTags
        } else {
            existingUsedTags.filter { it.lowercase(Locale.ROOT).contains(token) }
        }

        val contextPool = (folderSuggestions + typeDefaults)
            .filter { suggestion ->
                token.isBlank() || suggestion.lowercase(Locale.ROOT).contains(token)
            }

        return (matchedExisting + contextPool)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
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
        val haystack = DocumentFormatEngine.normalizeUtf8((listOf(title, content) + tags).joinToString(" "))
            .lowercase(Locale.ROOT)
        val directMatch = folders.firstOrNull { folder ->
            val fname = folder.name.lowercase(Locale.ROOT)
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
            val fname = folder.name.lowercase(Locale.ROOT)
            typeHints.any { hint -> fname.contains(hint) }
        }?.id
    }
}
