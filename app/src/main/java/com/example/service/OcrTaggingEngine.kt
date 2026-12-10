package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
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
    val extractedText: String
)

class OcrTaggingEngine(
    private val context: Context,
    private val fileVaultManager: FileVaultManager
) {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun scanAndExtract(
        entryType: EntryType,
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
                    val selectableText = runCatching {
                        val bytes = fileVaultManager.readBytes(localFilePath) ?: return@runCatching ""
                        DocumentFormatEngine.extractSelectableTextFromPdfBytes(bytes)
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

        OcrScanResult(
            extractedText = DocumentFormatEngine.normalizeUtf8(extractedText.trim())
        )
    }

    private suspend fun extractDocumentFileText(localPath: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(localPath)
            if (!file.exists()) return@withContext ""
            val bytes = fileVaultManager.readBytes(localPath) ?: return@withContext ""
            val lower = file.name.lowercase(Locale.US)
            when {
                lower.endsWith(".docx") -> DocumentFormatEngine.extractTextFromDocxBytes(bytes)
                lower.endsWith(".doc") -> DocumentFormatEngine.extractReadableTextFromLegacyDocBytes(bytes)
                else -> DocumentFormatEngine.normalizeUtf8(
                    bytes.toString(Charsets.UTF_8).take(40_000)
                )
            }
        }.getOrDefault("")
    }

    private suspend fun recognizeImageFile(path: String): String = withContext(Dispatchers.IO) {
        var tempImg: File? = null
        try {
            val bytes = fileVaultManager.readBytes(path) ?: return@withContext ""
            val ext = File(path).extension.takeIf { it.isNotBlank() } ?: "jpg"
            tempImg = File.createTempFile("omnisave_ocr_", ".$ext", context.cacheDir)
            tempImg.writeBytes(bytes)
            val image = InputImage.fromFilePath(context, Uri.fromFile(tempImg))
            recognizeInputImage(image)
        } catch (_: Throwable) {
            ""
        } finally {
            runCatching { tempImg?.delete() }
        }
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
}
