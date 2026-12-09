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

class FileVaultManager(private val context: Context) {

    private val vaultRoot: File
        get() = File(context.filesDir, "vault").apply { mkdirs() }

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
            val safeName = displayName.replace(Regex("[^\\p{L}\\p{M}\\p{N}._-]"), "_")
            val targetDir = File(vaultRoot, subfolder).apply { mkdirs() }
            val destFile = File(targetDir, "${UUID.randomUUID().toString().take(8)}_$safeName")
            resolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

            ImportedFileResult(
                localPath = destFile.absolutePath,
                originalName = displayName,
                mimeType = mimeType
            )
        }.getOrNull()
    }

    suspend fun readUtf8Text(localPath: String, maxChars: Int = 80_000): String =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(localPath)
                if (!file.exists()) return@withContext ""
                val text = file.readText(Charsets.UTF_8)
                if (text.length > maxChars) text.take(maxChars) else text
            }.getOrDefault("")
        }

    suspend fun renderPdfPages(localPath: String, maxPages: Int = 4): List<Bitmap> =
        withContext(Dispatchers.IO) {
            val bitmaps = mutableListOf<Bitmap>()
            runCatching {
                val file = File(localPath)
                if (!file.exists()) return@runCatching
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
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
            }
            bitmaps
        }

    fun getShareableUri(localPath: String): Uri? {
        val file = File(localPath)
        if (!file.exists()) return null
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun deleteLocalFile(localPath: String?) = withContext(Dispatchers.IO) {
        if (localPath.isNullOrBlank()) return@withContext
        runCatching {
            val file = File(localPath)
            if (file.exists()) file.delete()
        }
    }
}
