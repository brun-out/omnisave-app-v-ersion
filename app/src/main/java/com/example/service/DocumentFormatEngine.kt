package com.example.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.local.ArchiveEntryEntity
import com.example.data.model.EntryType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class ExportDocumentFormat(
    val extension: String,
    val mimeType: String,
    val label: String
) {
    MARKDOWN("md", "text/markdown", "Markdown (.md)"),
    PDF("pdf", "application/pdf", "PDF Document (.pdf)"),
    TXT("txt", "text/plain", "Plain Text (.txt)"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "Word Doc (.docx)")
}

object DocumentFormatEngine {

    fun normalizeUtf8(input: String): String {
        val cleaned = input.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        return Normalizer.normalize(cleaned, Normalizer.Form.NFC)
    }

    /**
     * Parses OOXML .docx bytes purely in-memory with ZipInputStream + XmlPullParser.
     * Converts Word tables into GFM pipe tables so tabular data renders natively in OmniSave.
     */
    fun extractTextFromDocxBytes(bytes: ByteArray): String {
        var documentXmlBytes: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            var count = 0
            while (entry != null && count < 200) {
                count++
                if (!entry.isDirectory && entry.name.equals("word/document.xml", ignoreCase = true)) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = zip.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > 10 * 1024 * 1024) break
                        out.write(buf, 0, read)
                    }
                    documentXmlBytes = out.toByteArray()
                    break
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val xmlBytes = documentXmlBytes ?: return ""
        return parseDocxDocumentXml(xmlBytes)
    }

    fun parseDocxDocumentXml(xmlBytes: ByteArray): String {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val outputBlocks = mutableListOf<String>()
        var inTable = false
        var inRow = false
        var inCell = false
        var inParagraph = false
        var inTextRun = false

        val currentPara = StringBuilder()
        val currentCell = StringBuilder()
        val currentRowCells = mutableListOf<String>()
        val tableRows = mutableListOf<List<String>>()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val tagName = parser.name?.substringAfter(':')
            when (eventType) {
                XmlPullParser.START_TAG -> when (tagName) {
                    "tbl" -> {
                        inTable = true
                        tableRows.clear()
                    }
                    "tr" -> if (inTable) {
                        inRow = true
                        currentRowCells.clear()
                    }
                    "tc" -> if (inRow) {
                        inCell = true
                        currentCell.clear()
                    }
                    "p" -> {
                        inParagraph = true
                        currentPara.clear()
                    }
                    "t", "delText" -> inTextRun = true
                    "tab" -> if (inParagraph) currentPara.append("\t")
                    "br", "cr" -> if (inParagraph) currentPara.append("\n")
                }
                XmlPullParser.TEXT -> {
                    if (inTextRun && inParagraph) {
                        currentPara.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> when (tagName) {
                    "t", "delText" -> inTextRun = false
                    "p" -> {
                        val text = currentPara.toString().trim()
                        if (inCell) {
                            if (text.isNotEmpty()) {
                                if (currentCell.isNotEmpty()) currentCell.append(" ")
                                currentCell.append(text)
                            }
                        } else if (!inTable && text.isNotEmpty()) {
                            outputBlocks.add(text)
                        }
                        inParagraph = false
                    }
                    "tc" -> if (inCell) {
                        currentRowCells.add(currentCell.toString().replace("|", "\\|").trim())
                        inCell = false
                    }
                    "tr" -> if (inRow) {
                        if (currentRowCells.any { it.isNotBlank() }) {
                            tableRows.add(currentRowCells.toList())
                        }
                        inRow = false
                    }
                    "tbl" -> if (inTable) {
                        if (tableRows.isNotEmpty()) {
                            outputBlocks.add(formatRowsAsMarkdownTable(tableRows))
                        }
                        tableRows.clear()
                        inTable = false
                    }
                }
            }
            eventType = parser.next()
        }

        return normalizeUtf8(outputBlocks.joinToString("\n\n"))
    }

    private fun formatRowsAsMarkdownTable(rows: List<List<String>>): String {
        val cols = rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: return ""
        val header = rows.first()
        val padRow: (List<String>) -> String = { r ->
            val cells = (0 until cols).map { c -> r.getOrElse(c) { "" } }
            "| ${cells.joinToString(" | ")} |"
        }
        return buildString {
            appendLine(padRow(header))
            appendLine("| ${(0 until cols).joinToString(" | ") { "---" }} |")
            rows.drop(1).forEach { r -> appendLine(padRow(r)) }
        }.trimEnd()
    }

    /**
     * Best-effort pure-Kotlin fallback for legacy .doc / RTF / HTML / UTF-16 or UTF-8 text files.
     */
    fun extractReadableTextFromLegacyDocBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        // Check if UTF-8 XML/HTML/RTF/Markdown disguised as .doc
        val head = bytes.take(64).toByteArray()
        val isZip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        if (isZip) {
            val docxAttempt = runCatching { extractTextFromDocxBytes(bytes) }.getOrDefault("")
            if (docxAttempt.isNotBlank()) return docxAttempt
        }

        val utf8Sample = bytes.toString(Charsets.UTF_8)
        if (utf8Sample.startsWith("{\\rtf", ignoreCase = true)) {
            return normalizeUtf8(stripRtfControlWords(utf8Sample))
        }
        val controlRatio = utf8Sample.take(512).count { it.code in 0..8 || it.code == 0xFFFD } /
            maxOf(1, utf8Sample.take(512).length).toFloat()
        if (controlRatio < 0.08f) {
            return normalizeUtf8(utf8Sample)
        }

        // Binary OLE2 .doc: extract readable UTF-8 / ASCII / Bengali / Unicode text sequences
        val utf16Runs = extractUnicodeRunsUtf16Le(bytes)
        if (utf16Runs.length >= 24) return normalizeUtf8(utf16Runs)

        val asciiRuns = Regex("[\\p{L}\\p{M}\\p{N}\\p{P}\\s]{6,}")
            .findAll(utf8Sample)
            .map { it.value.trim() }
            .filter { it.length >= 6 && it.any { ch -> ch.isLetter() } }
            .joinToString("\n")
        return normalizeUtf8(asciiRuns)
    }

    private fun extractUnicodeRunsUtf16Le(bytes: ByteArray): String {
        if (bytes.size < 4) return ""
        val sb = StringBuilder()
        val current = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt() and 0xFF
            val code = (hi shl 8) or lo
            val ch = code.toChar()
            val validChar = ch == '\n' || ch == '\r' || ch == '\t' ||
                ch.code in 0x20..0x7E ||
                ch.code in 0x0980..0x09FF // Bengali block
            if (validChar) {
                current.append(if (ch == '\r') '\n' else ch)
            } else {
                if (current.length >= 8 && current.any { it.isLetter() }) {
                    if (sb.isNotEmpty()) sb.append("\n")
                    sb.append(current.toString().trim())
                }
                current.clear()
            }
            i += 2
        }
        if (current.length >= 8 && current.any { it.isLetter() }) {
            if (sb.isNotEmpty()) sb.append("\n")
            sb.append(current.toString().trim())
        }
        return sb.toString()
    }

    private fun stripRtfControlWords(rtf: String): String {
        val noGroups = rtf
            .replace(Regex("\\\\par\\b"), "\n")
            .replace(Regex("\\\\line\\b"), "\n")
            .replace(Regex("\\\\tab\\b"), "\t")
            .replace(Regex("\\\\'[0-9a-fA-F]{2}"), "")
            .replace(Regex("\\\\[a-zA-Z]+-?\\d*\\s?"), "")
            .replace("{", "")
            .replace("}", "")
        return noGroups.lines().joinToString("\n") { it.trim() }.trim()
    }

    /**
     * Pure-Kotlin lightweight PDF text stream extractor for selectable UTF-8/ASCII text inside PDFs.
     * Complements visual PdfRenderer + ML Kit OCR for scanned PDFs.
     */
    fun extractSelectableTextFromPdfBytes(bytes: ByteArray): String {
        val latin = String(bytes, Charsets.ISO_8859_1)
        val matches = Regex("\\(([^()\\\\]{3,200})\\)\\s*Tj").findAll(latin)
        val collected = matches
            .map { it.groupValues[1].trim() }
            .filter { token -> token.any { it.isLetterOrDigit() } }
            .joinToString(" ")
        return normalizeUtf8(collected).take(20_000)
    }

    suspend fun exportEntryToUri(
        context: Context,
        entry: ArchiveEntryEntity,
        currentTitle: String,
        currentContent: String,
        currentTags: List<String>,
        format: ExportDocumentFormat,
        destinationUri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = normalizeUtf8(currentTitle.ifBlank { entry.title.ifBlank { "OmniSave Note" } })
            val cleanBody = normalizeUtf8(currentContent.ifBlank { entry.ocrExtractedText })
            val tags = currentTags.map { normalizeUtf8(it.trim()) }.filter { it.isNotBlank() }

            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                when (format) {
                    ExportDocumentFormat.MARKDOWN -> {
                        val md = buildMarkdownExport(entry, cleanTitle, cleanBody, tags)
                        out.write(md.toByteArray(Charsets.UTF_8))
                    }
                    ExportDocumentFormat.TXT -> {
                        val txt = buildPlainTextExport(entry, cleanTitle, cleanBody, tags)
                        out.write(txt.toByteArray(Charsets.UTF_8))
                    }
                    ExportDocumentFormat.PDF -> {
                        writeEntryAsPdf(cleanTitle, cleanBody, entry.url, tags, out)
                    }
                    ExportDocumentFormat.DOCX -> {
                        val docxBytes = buildDocxBytes(cleanTitle, cleanBody, entry.url, tags)
                        out.write(docxBytes)
                    }
                }
            } ?: error("Unable to open destination file")

            format.label
        }
    }

    fun buildMarkdownExport(
        entry: ArchiveEntryEntity,
        title: String,
        body: String,
        tags: List<String>
    ): String = normalizeUtf8(
        buildString {
            appendLine("---")
            appendLine("title: \"${title.replace("\"", "'")}\"")
            appendLine("type: ${entry.type}")
            if (tags.isNotEmpty()) appendLine("tags: [${tags.joinToString(", ")}]")
            if (!entry.url.isNullOrBlank()) appendLine("url: ${entry.url}")
            appendLine("createdAt: ${entry.createdAt}")
            appendLine("---")
            appendLine()
            appendLine("# $title")
            appendLine()
            if (!entry.url.isNullOrBlank()) {
                appendLine("> Source: ${entry.url}")
                appendLine()
            }
            if (body.isNotBlank()) {
                appendLine(body)
            }
        }
    )

    fun buildPlainTextExport(
        entry: ArchiveEntryEntity,
        title: String,
        body: String,
        tags: List<String>
    ): String = normalizeUtf8(
        buildString {
            appendLine(title)
            appendLine("=".repeat(title.length.coerceIn(4, 48)))
            if (!entry.url.isNullOrBlank()) {
                appendLine("URL: ${entry.url}")
            }
            if (tags.isNotEmpty()) {
                appendLine("Tags: ${tags.joinToString(", ") { "#$it" }}")
            }
            appendLine()
            append(body)
        }.trim()
    )

    fun buildDocxBytes(
        title: String,
        body: String,
        url: String?,
        tags: List<String>
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(CONTENT_TYPES_XML.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(ROOT_RELS_XML.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(buildWordDocumentXml(title, body, url, tags).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun buildWordDocumentXml(
        title: String,
        body: String,
        url: String?,
        tags: List<String>
    ): String {
        val sb = StringBuilder()
        sb.append(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>"""
        )

        fun appendParagraph(text: String, bold: Boolean = false, sizeHalfPts: Int = 22) {
            sb.append("<w:p><w:r><w:rPr>")
            if (bold) sb.append("<w:b/>")
            sb.append("<w:sz w:val=\"$sizeHalfPts\"/></w:rPr>")
            sb.append("<w:t xml:space=\"preserve\">${escapeXml(text)}</w:t></w:r></w:p>")
        }

        appendParagraph(title, bold = true, sizeHalfPts = 32)
        if (!url.isNullOrBlank()) appendParagraph("Link: $url", sizeHalfPts = 20)
        if (tags.isNotEmpty()) appendParagraph("Tags: ${tags.joinToString(", ") { "#$it" }}", sizeHalfPts = 20)

        val blocks = com.example.ui.components.MarkdownDocumentParser.parse(body)
        if (blocks.isEmpty() && body.isNotBlank()) {
            body.lines().forEach { appendParagraph(it) }
        } else {
            blocks.forEach { block ->
                when (block) {
                    is com.example.ui.components.MarkdownBlock.Heading ->
                        appendParagraph(block.text, bold = true, sizeHalfPts = if (block.level == 1) 28 else 24)
                    is com.example.ui.components.MarkdownBlock.Table -> {
                        sb.append("<w:tbl><w:tblPr><w:tblBorders>")
                        listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach { edge ->
                            sb.append("<w:$edge w:val=\"single\" w:sz=\"6\" w:space=\"0\" w:color=\"888888\"/>")
                        }
                        sb.append("</w:tblBorders></w:tblPr>")
                        fun writeRow(cells: List<String>, isHeader: Boolean) {
                            sb.append("<w:tr>")
                            cells.forEach { cell ->
                                sb.append("<w:tc><w:p><w:r>")
                                if (isHeader) sb.append("<w:rPr><w:b/></w:rPr>")
                                sb.append("<w:t xml:space=\"preserve\">${escapeXml(cell)}</w:t></w:r></w:p></w:tc>")
                            }
                            sb.append("</w:tr>")
                        }
                        writeRow(block.headers, true)
                        block.rows.forEach { r -> writeRow(r, false) }
                        sb.append("</w:tbl>")
                    }
                    is com.example.ui.components.MarkdownBlock.CodeBlock ->
                        block.code.lines().forEach { appendParagraph(it, sizeHalfPts = 20) }
                    is com.example.ui.components.MarkdownBlock.Blockquote ->
                        appendParagraph("“${block.text}”", sizeHalfPts = 22)
                    is com.example.ui.components.MarkdownBlock.ListItem -> {
                        val prefix = when (block.checked) {
                            true -> "[x] "
                            false -> "[ ] "
                            null -> "${block.ordinalPrefix ?: "•"} "
                        }
                        appendParagraph("$prefix${block.text}")
                    }
                    is com.example.ui.components.MarkdownBlock.Divider ->
                        appendParagraph("----------------------------------------")
                    is com.example.ui.components.MarkdownBlock.Paragraph ->
                        appendParagraph(block.text)
                }
            }
        }

        sb.append("<w:sectPr/></w:body></w:document>")
        return sb.toString()
    }

    private fun writeEntryAsPdf(
        title: String,
        body: String,
        url: String?,
        tags: List<String>,
        output: java.io.OutputStream
    ) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 44f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 10f
            typeface = Typeface.DEFAULT
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 12f
            typeface = Typeface.DEFAULT
        }
        val linePaint = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 1f
        }

        val fullBody = buildString {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            appendLine("Exported from OmniSave • $stamp")
            if (!url.isNullOrBlank()) appendLine("URL: $url")
            if (tags.isNotEmpty()) appendLine("Tags: ${tags.joinToString(", ") { "#$it" }}")
            appendLine()
            append(body.ifBlank { "(Empty note)" })
        }

        val pdf = PdfDocument()
        try {
            var pageNumber = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas: Canvas = page.canvas
            var y = margin

            val titleLayout = StaticLayout.Builder
                .obtain(title, 0, title.length, titlePaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            canvas.save()
            canvas.translate(margin, y)
            titleLayout.draw(canvas)
            canvas.restore()
            y += titleLayout.height + 10f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 14f

            val lines = fullBody.lines()
            lines.forEach { rawLine ->
                val isMeta = rawLine.startsWith("Exported from OmniSave") ||
                    rawLine.startsWith("URL:") ||
                    rawLine.startsWith("Tags:")
                val paint = if (isMeta) metaPaint else bodyPaint
                val text = if (rawLine.isEmpty()) " " else rawLine
                val layout = StaticLayout.Builder
                    .obtain(text, 0, text.length, paint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .build()

                if (y + layout.height > pageHeight - margin) {
                    pdf.finishPage(page)
                    pageNumber++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    y = margin
                }
                canvas.save()
                canvas.translate(margin, y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + 4f
            }

            pdf.finishPage(page)
            pdf.writeTo(output)
        } finally {
            pdf.close()
        }
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private const val CONTENT_TYPES_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

    private const val ROOT_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
}
