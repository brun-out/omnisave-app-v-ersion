package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOmniSaveBoardPalette

enum class MarkdownTableAlign { LEFT, CENTER, RIGHT }

sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class Table(
        val headers: List<String>,
        val alignments: List<MarkdownTableAlign>,
        val rows: List<List<String>>
    ) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
    data class Blockquote(val text: String) : MarkdownBlock()
    data class ListItem(val text: String, val checked: Boolean?, val ordinalPrefix: String?) : MarkdownBlock()
    data object Divider : MarkdownBlock()
    data class Paragraph(val text: String) : MarkdownBlock()
}

object MarkdownDocumentParser {

    private val separatorCellRegex = Regex("^:?-{3,}:?$")

    fun parse(markdown: String): List<MarkdownBlock> {
        val normalized = markdown.replace("\r\n", "\n").replace("\r", "\n")
        if (normalized.isBlank()) return emptyList()

        val lines = normalized.lines()
        val blocks = mutableListOf<MarkdownBlock>()
        var idx = 0

        while (idx < lines.size) {
            val rawLine = lines[idx]
            val trimmed = rawLine.trim()

            if (trimmed.isBlank()) {
                idx++
                continue
            }

            // Fenced code block ```
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                idx++
                val codeLines = mutableListOf<String>()
                while (idx < lines.size && !lines[idx].trim().startsWith("```")) {
                    codeLines.add(lines[idx])
                    idx++
                }
                if (idx < lines.size) idx++ // skip closing fence
                blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
                continue
            }

            // GFM Pipe Table: header row + separator row
            if (idx + 1 < lines.size && looksLikeTableRow(trimmed) && isTableSeparatorLine(lines[idx + 1])) {
                val headers = splitTableCells(trimmed)
                val sepCells = splitTableCells(lines[idx + 1].trim())
                val colCount = maxOf(headers.size, sepCells.size).coerceAtLeast(1)
                val normalizedHeaders = (0 until colCount).map { col ->
                    headers.getOrElse(col) { "" }
                }
                val alignments = (0 until colCount).map { col ->
                    val token = sepCells.getOrElse(col) { "---" }.trim()
                    when {
                        token.startsWith(":") && token.endsWith(":") -> MarkdownTableAlign.CENTER
                        token.endsWith(":") -> MarkdownTableAlign.RIGHT
                        else -> MarkdownTableAlign.LEFT
                    }
                }

                idx += 2
                val rows = mutableListOf<List<String>>()
                while (idx < lines.size) {
                    val rowLine = lines[idx].trim()
                    if (rowLine.isBlank() || !looksLikeTableRow(rowLine)) break
                    val cells = splitTableCells(rowLine)
                    rows.add((0 until colCount).map { col -> cells.getOrElse(col) { "" } })
                    idx++
                }
                blocks.add(MarkdownBlock.Table(normalizedHeaders, alignments, rows))
                continue
            }

            // Horizontal divider --- or ***
            if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
                blocks.add(MarkdownBlock.Divider)
                idx++
                continue
            }

            // ATX Heading # ... ######
            val headingMatch = Regex("^(#{1,6})\\s+(.*)$").find(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                val text = headingMatch.groupValues[2].trim()
                blocks.add(MarkdownBlock.Heading(level, text))
                idx++
                continue
            }

            // Blockquote >
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (idx < lines.size && lines[idx].trim().startsWith(">")) {
                    quoteLines.add(lines[idx].trim().removePrefix(">").trimStart())
                    idx++
                }
                blocks.add(MarkdownBlock.Blockquote(quoteLines.joinToString("\n")))
                continue
            }

            // Checklist or bullet item (- [ ], - [x], - , * )
            val checklistMatch = Regex("^[-*]\\s+\\[([ xX])]\\s+(.*)$").find(trimmed)
            if (checklistMatch != null) {
                val checked = checklistMatch.groupValues[1].equals("x", ignoreCase = true)
                blocks.add(MarkdownBlock.ListItem(checklistMatch.groupValues[2].trim(), checked, null))
                idx++
                continue
            }
            val bulletMatch = Regex("^[-*+]\\s+(.*)$").find(trimmed)
            if (bulletMatch != null) {
                blocks.add(MarkdownBlock.ListItem(bulletMatch.groupValues[1].trim(), null, "•"))
                idx++
                continue
            }
            val orderedMatch = Regex("^(\\d+\\.)\\s+(.*)$").find(trimmed)
            if (orderedMatch != null) {
                blocks.add(MarkdownBlock.ListItem(orderedMatch.groupValues[2].trim(), null, orderedMatch.groupValues[1]))
                idx++
                continue
            }

            // Paragraph (collect consecutive non-block lines)
            val paraLines = mutableListOf<String>()
            while (idx < lines.size) {
                val candidate = lines[idx].trim()
                if (candidate.isBlank() ||
                    candidate.startsWith("#") ||
                    candidate.startsWith(">") ||
                    candidate.startsWith("```") ||
                    candidate == "---" ||
                    candidate == "***" ||
                    Regex("^[-*+]\\s+.*").matches(candidate) ||
                    Regex("^\\d+\\.\\s+.*").matches(candidate) ||
                    (idx + 1 < lines.size && looksLikeTableRow(candidate) && isTableSeparatorLine(lines[idx + 1]))
                ) {
                    break
                }
                paraLines.add(candidate)
                idx++
            }
            if (paraLines.isNotEmpty()) {
                blocks.add(MarkdownBlock.Paragraph(paraLines.joinToString("\n")))
            } else {
                idx++
            }
        }
        return blocks
    }

    private fun looksLikeTableRow(trimmedLine: String): Boolean {
        return trimmedLine.contains('|')
    }

    private fun isTableSeparatorLine(rawLine: String): Boolean {
        val trimmed = rawLine.trim()
        if (!trimmed.contains('|') || !trimmed.contains('-')) return false
        val cells = splitTableCells(trimmed)
        return cells.isNotEmpty() && cells.all { cell ->
            val cleaned = cell.replace(" ", "")
            cleaned.isNotEmpty() && separatorCellRegex.matches(cleaned)
        }
    }

    fun splitTableCells(trimmedLine: String): List<String> {
        var core = trimmedLine.trim()
        if (core.startsWith("|")) core = core.drop(1)
        if (core.endsWith("|")) core = core.dropLast(1)
        // Respect escaped pipes \|
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < core.length) {
            val ch = core[i]
            if (ch == '\\' && i + 1 < core.length && core[i + 1] == '|') {
                current.append('|')
                i += 2
            } else if (ch == '|') {
                result.add(current.toString().trim())
                current.clear()
                i++
            } else {
                current.append(ch)
                i++
            }
        }
        result.add(current.toString().trim())
        return result
    }

    fun buildTableTemplate(
        headers: List<String>,
        rowCount: Int
    ): String {
        val cleanHeaders = headers.map { it.trim().ifBlank { "Column" } }
        val headerLine = "| ${cleanHeaders.joinToString(" | ")} |"
        val sepLine = "| ${cleanHeaders.joinToString(" | ") { "---" }} |"
        val dataRows = (1..rowCount.coerceAtLeast(1)).map { rIdx ->
            val emptyCells = cleanHeaders.indices.map { cIdx -> "Row $rIdx.${cIdx + 1}" }
            "| ${emptyCells.joinToString(" | ")} |"
        }
        return buildString {
            appendLine(headerLine)
            appendLine(sepLine)
            dataRows.forEach { appendLine(it) }
        }.trimEnd()
    }
}

@Composable
fun MarkdownRichPreview(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmniSaveBoardPalette.current
    val blocks = remember(markdown) { MarkdownDocumentParser.parse(markdown) }

    if (blocks.isEmpty()) {
        Text(
            text = "Nothing to preview yet. Switch to Edit or tap + Table to insert structured Markdown.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(8.dp)
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("markdown_rich_preview"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = rememberInlineMarkdown(block.text),
                        style = style.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                is MarkdownBlock.Table -> {
                    ThemedMarkdownTable(table = block)
                }

                is MarkdownBlock.CodeBlock -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (palette.isDark) 0.72f else 0.85f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.hairlineBorderColor, RoundedCornerShape(10.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (block.language.isNotBlank()) {
                                Text(
                                    text = block.language.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = block.code,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is MarkdownBlock.Blockquote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = rememberInlineMarkdown(block.text),
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                is MarkdownBlock.ListItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (block.checked != null) {
                            Icon(
                                imageVector = if (block.checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (block.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                        } else {
                            Text(
                                text = block.ordinalPrefix ?: "•",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = rememberInlineMarkdown(block.text),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Divider -> {
                    HorizontalDivider(color = palette.hairlineBorderColor)
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = rememberInlineMarkdown(block.text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemedMarkdownTable(table: MarkdownBlock.Table) {
    val palette = LocalOmniSaveBoardPalette.current
    val primary = MaterialTheme.colorScheme.primary
    val borderColor = palette.hairlineBorderColor.copy(alpha = if (palette.isDark) 0.9f else 0.85f)
    val headerBg = primary.copy(alpha = if (palette.isDark) 0.24f else 0.14f)
    val evenRowBg = MaterialTheme.colorScheme.surface.copy(alpha = if (palette.isDark) 0.92f else 0.96f)
    val oddRowBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (palette.isDark) 0.52f else 0.55f)

    // Compute balanced column widths based on max text length so tables look crisp without clipping
    val colWidths: List<Dp> = remember(table) {
        table.headers.indices.map { colIdx ->
            val headerLen = table.headers.getOrElse(colIdx) { "" }.length
            val maxRowLen = table.rows.maxOfOrNull { row -> row.getOrElse(colIdx) { "" }.length } ?: 0
            val maxChars = maxOf(headerLen, maxRowLen)
            (88 + (maxChars * 6)).coerceIn(104, 220).dp
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = evenRowBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.2.dp, primary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .testTag("markdown_rendered_table")
    ) {
        Column(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
        ) {
            // Table Header Row
            Row(
                modifier = Modifier
                    .height(IntrinsicSize.Min)
                    .background(headerBg)
            ) {
                table.headers.forEachIndexed { colIdx, header ->
                    val align = when (table.alignments.getOrElse(colIdx) { MarkdownTableAlign.LEFT }) {
                        MarkdownTableAlign.CENTER -> TextAlign.Center
                        MarkdownTableAlign.RIGHT -> TextAlign.End
                        MarkdownTableAlign.LEFT -> TextAlign.Start
                    }
                    Box(
                        modifier = Modifier
                            .width(colWidths[colIdx])
                            .fillMaxHeight()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        contentAlignment = when (align) {
                            TextAlign.Center -> Alignment.Center
                            TextAlign.End -> Alignment.CenterEnd
                            else -> Alignment.CenterStart
                        }
                    ) {
                        Text(
                            text = rememberInlineMarkdown(header),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = align
                        )
                    }
                    if (colIdx < table.headers.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(borderColor)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.2.dp, color = primary.copy(alpha = 0.45f))

            // Table Body Rows
            table.rows.forEachIndexed { rowIdx, row ->
                val rowBg = if (rowIdx % 2 == 0) evenRowBg else oddRowBg
                Row(
                    modifier = Modifier
                        .height(IntrinsicSize.Min)
                        .background(rowBg)
                ) {
                    table.headers.indices.forEach { colIdx ->
                        val cell = row.getOrElse(colIdx) { "" }
                        val align = when (table.alignments.getOrElse(colIdx) { MarkdownTableAlign.LEFT }) {
                            MarkdownTableAlign.CENTER -> TextAlign.Center
                            MarkdownTableAlign.RIGHT -> TextAlign.End
                            MarkdownTableAlign.LEFT -> TextAlign.Start
                        }
                        Box(
                            modifier = Modifier
                                .width(colWidths[colIdx])
                                .fillMaxHeight()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = when (align) {
                                TextAlign.Center -> Alignment.Center
                                TextAlign.End -> Alignment.CenterEnd
                                else -> Alignment.CenterStart
                            }
                        ) {
                            Text(
                                text = rememberInlineMarkdown(cell),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = align
                            )
                        }
                        if (colIdx < table.headers.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(borderColor)
                            )
                        }
                    }
                }
                if (rowIdx < table.rows.lastIndex) {
                    HorizontalDivider(thickness = 0.8.dp, color = borderColor)
                }
            }
        }
    }
}

@Composable
private fun rememberInlineMarkdown(raw: String): AnnotatedString {
    val primary = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
    return remember(raw, primary, codeBg) {
        buildAnnotatedString {
            var i = 0
            while (i < raw.length) {
                when {
                    raw.startsWith("**", i) -> {
                        val end = raw.indexOf("**", i + 2)
                        if (end > i + 2) {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                            append(raw.substring(i + 2, end))
                            pop()
                            i = end + 2
                            continue
                        }
                    }
                    raw.startsWith("~~", i) -> {
                        val end = raw.indexOf("~~", i + 2)
                        if (end > i + 2) {
                            pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                            append(raw.substring(i + 2, end))
                            pop()
                            i = end + 2
                            continue
                        }
                    }
                    raw[i] == '`' -> {
                        val end = raw.indexOf('`', i + 1)
                        if (end > i + 1) {
                            pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg))
                            append(" ${raw.substring(i + 1, end)} ")
                            pop()
                            i = end + 1
                            continue
                        }
                    }
                    raw[i] == '*' && (i + 1 < raw.length && raw[i + 1] != '*') -> {
                        val end = raw.indexOf('*', i + 1)
                        if (end > i + 1) {
                            pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                            append(raw.substring(i + 1, end))
                            pop()
                            i = end + 1
                            continue
                        }
                    }
                    raw[i] == '[' -> {
                        val closeBracket = raw.indexOf("](", i + 1)
                        val closeParen = if (closeBracket > 0) raw.indexOf(')', closeBracket + 2) else -1
                        if (closeBracket > i + 1 && closeParen > closeBracket + 2) {
                            val label = raw.substring(i + 1, closeBracket)
                            pushStyle(SpanStyle(color = primary, textDecoration = TextDecoration.Underline))
                            append(label)
                            pop()
                            i = closeParen + 1
                            continue
                        }
                    }
                }
                append(raw[i])
                i++
            }
        }
    }
}

@Composable
fun InsertMarkdownTableDialog(
    onDismiss: () -> Unit,
    onInsertTable: (String) -> Unit
) {
    var columnCount by remember { mutableIntStateOf(3) }
    var rowCount by remember { mutableIntStateOf(2) }
    var headerTitlesInput by remember { mutableStateOf("Column 1, Column 2, Column 3") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Markdown Table") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Columns", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (2..5).forEach { count ->
                        FilterChip(
                            selected = columnCount == count,
                            onClick = {
                                columnCount = count
                                val parts = headerTitlesInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                headerTitlesInput = (1..count).joinToString(", ") { idx ->
                                    parts.getOrElse(idx - 1) { "Col $idx" }
                                }
                            },
                            label = { Text("$count") }
                        )
                    }
                }

                Text("Data Rows", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { count ->
                        FilterChip(
                            selected = rowCount == count,
                            onClick = { rowCount = count },
                            label = { Text("$count") }
                        )
                    }
                }

                OutlinedTextField(
                    value = headerTitlesInput,
                    onValueChange = { headerTitlesInput = it },
                    label = { Text("Column Headers (comma-separated, UTF-8)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("table_builder_headers_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = headerTitlesInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    val headers = (0 until columnCount).map { idx ->
                        parsed.getOrElse(idx) { "Col ${idx + 1}" }
                    }
                    onInsertTable(MarkdownDocumentParser.buildTableTemplate(headers, rowCount))
                    onDismiss()
                },
                modifier = Modifier.testTag("table_builder_confirm_btn")
            ) {
                Text("Insert Table")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
