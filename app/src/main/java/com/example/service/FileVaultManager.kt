package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class ImportedFileResult(
    val localPath: String,
    val originalName: String,
    val mimeType: String
)

class FileVaultManager(val context: Context) {

    private val vaultRoot: File
        get() = File(context.filesDir, "vault").apply { mkdirs() }

    private val shareCacheDir: File
        get() = File(context.cacheDir, "share").apply { mkdirs() }

    suspend fun importFromUri(
        uri: Uri,
        subfolder: String = "attachments"
    ): ImportedFileResult? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            var displayName = "item_${System.currentTimeMillis()}"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }
            }
            val plainBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null

            val destFile = writeEncryptedAttachmentInternal(
                plainBytes = plainBytes,
                rawFileName = displayName,
                subfolder = subfolder
            ) ?: return@withContext null

            ImportedFileResult(
                localPath = destFile.absolutePath,
                originalName = displayName,
                mimeType = mimeType
            )
        }.getOrNull()
    }

    fun writeEncryptedAttachment(
        plainBytes: ByteArray,
        rawFileName: String,
        subfolder: String = "imported_attachments"
    ): File? = writeEncryptedAttachmentInternal(plainBytes, rawFileName, subfolder)

    private fun writeEncryptedAttachmentInternal(
        plainBytes: ByteArray,
        rawFileName: String,
        subfolder: String
    ): File? {
        val safeName = rawFileName.replace(Regex("[^\\p{L}\\p{M}\\p{N}._-]"), "_")
        val targetDir = File(vaultRoot, subfolder).apply { mkdirs() }
        val destFile = File(targetDir, "${UUID.randomUUID().toString().take(8)}_$safeName")
        if (!destFile.canonicalPath.startsWith(targetDir.canonicalPath + File.separator)) {
            return null
        }
        val encryptedBytes = LocalVaultCrypto.encryptBytes(context, plainBytes)
        destFile.writeBytes(encryptedBytes)
        return destFile
    }

    suspend fun readBytes(localPath: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(localPath)
            if (!file.exists() || !file.isFile) return@withContext null
            val stored = file.readBytes()
            LocalVaultCrypto.decryptBytes(context, stored)
        }.getOrNull()
    }

    suspend fun readUtf8Text(localPath: String, maxChars: Int = 80_000): String =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = readBytes(localPath) ?: return@withContext ""
                val text = bytes.toString(Charsets.UTF_8)
                if (text.length > maxChars) text.take(maxChars) else text
            }.getOrDefault("")
        }

    suspend fun renderPdfPages(localPath: String, maxPages: Int = 4): List<Bitmap> =
        withContext(Dispatchers.IO) {
            val bitmaps = mutableListOf<Bitmap>()
            var tempPdf: File? = null
            try {
                val decryptedBytes = readBytes(localPath) ?: return@withContext emptyList()
                tempPdf = File.createTempFile("omnisave_pdf_", ".pdf", context.cacheDir)
                tempPdf.writeBytes(decryptedBytes)
                ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = minOf(renderer.pageCount, maxPages)
                        for (i in 0 until count) {
                            renderer.openPage(i).use { page ->
                                val scale = 2
                                val width = (page.width * scale).coerceIn(300, 1600)
                                val height = (page.height * scale).coerceIn(300, 2200)
                                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                val canvas = Canvas(bitmap)
                                canvas.drawColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bitmaps.add(bitmap)
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
                // Keep UI resilient if PDF is malformed or unrenderable
            } finally {
                runCatching { tempPdf?.delete() }
            }
            bitmaps
        }

    suspend fun getShareableUri(localPath: String, displayName: String? = null): Uri? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = readBytes(localPath) ?: return@withContext null
                pruneOldShareCache()
                val sourceFile = File(localPath)
                val safeName = (displayName?.takeIf { it.isNotBlank() } ?: sourceFile.name)
                    .replace(Regex("[^\\p{L}\\p{M}\\p{N}._-]"), "_")
                val target = File(shareCacheDir, "${UUID.randomUUID().toString().take(8)}_$safeName")
                target.writeBytes(bytes)
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    target
                )
            }.getOrNull()
        }

    suspend fun encryptPlaintextVaultFilesIfNeeded(): Int = withContext(Dispatchers.IO) {
        var migrated = 0
        runCatching {
            val root = vaultRoot
            if (!root.exists()) return@runCatching
            root.walkTopDown()
                .filter { it.isFile }
                .forEach { file ->
                    runCatching {
                        val raw = file.readBytes()
                        if (!LocalVaultCrypto.isEncryptedFileBytes(raw)) {
                            val enc = LocalVaultCrypto.encryptBytes(context, raw)
                            file.writeBytes(enc)
                            migrated++
                        }
                    }
                }
        }
        migrated
    }

    suspend fun deleteLocalFile(localPath: String?) = withContext(Dispatchers.IO) {
        if (localPath.isNullOrBlank()) return@withContext
        runCatching {
            val file = File(localPath)
            if (file.exists()) file.delete()
        }
    }

    private fun pruneOldShareCache() {
        val cutoff = System.currentTimeMillis() - 3_600_000L
        runCatching {
            shareCacheDir.listFiles()?.forEach { f ->
                if (f.isFile && f.lastModified() < cutoff) {
                    f.delete()
                }
            }
        }
    }
}
