package com.xiaomanjun.sleepdownschedule.feature.ai.files

import com.xiaomanjun.sleepdownschedule.core.ai.AiImportDocumentKind
import com.xiaomanjun.sleepdownschedule.core.ai.classifyAiImportDocument
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipInputStream
import kotlin.math.floor
import kotlin.math.roundToInt

internal const val MaxAiExtractedDocumentChars = 60_000
private const val MaxEmbeddedImagesPerDoc = 8
private const val MaxEmbeddedImagesTotalBytes = 12 * 1024 * 1024

internal data class ExtractedEmbeddedImage(
    val name: String,
    val mimeType: String,
    val bytes: ByteArray
)

internal data class SpreadsheetSheetSection(
    val name: String,
    val dimension: String,
    val rowCount: Int,
    val colCount: Int,
    val mergeCount: Int,
    val hiddenRowCount: Int,
    val renderedText: String,
    val cellsByRow: Map<Int, Map<Int, String>> = emptyMap(),
    val lastRowIndex: Int = -1,
    val hiddenRows: Set<Int> = emptySet(),
    val merges: List<SheetMergeSpan> = emptyList()
)

internal data class SheetMergeSpan(
    val startRow: Int,
    val startCol: Int,
    val endRow: Int,
    val endCol: Int,
    val ref: String
)

internal data class LocalAiDocumentText(
    val text: String,
    val formatLabel: String,
    val embeddedImages: List<ExtractedEmbeddedImage> = emptyList(),
    val structuredSummary: String? = null,
    val sheets: List<SpreadsheetSheetSection> = emptyList()
)

private const val MaxRelevantZipEntryBytes = 8 * 1024 * 1024
private const val MaxRelevantZipBytes = 32 * 1024 * 1024
private const val MaxZipEntries = 512

/**
 * Extracts typed structured text (preserving spreadsheet merges, Excel date/time number formats,
 * hidden row markers, and DOCX/HTML table spans) plus real embedded media images on-device.
 * No network request, temporary file, or persistent copy is made.
 */
internal fun extractLocalAiDocumentText(
    displayName: String,
    mimeType: String,
    bytes: ByteArray
): LocalAiDocumentText? {
    val kind = classifyAiImportDocument(displayName, mimeType)
    return when (kind) {
        AiImportDocumentKind.PLAIN_TEXT -> {
            val decoded = decodeTextDocument(bytes)
            val isHtml = displayName.endsWith(".html", true) || displayName.endsWith(".htm", true)
            val rawText = if (isHtml) htmlToStructuredText(decoded) else decoded
            val normalized = normalizeExtractedDocumentText(rawText)
            require(normalized.any { !it.isWhitespace() }) { "${formatLabel(kind)} 文件中没有可读取文字" }
            LocalAiDocumentText(
                text = normalized,
                formatLabel = formatLabel(kind),
                structuredSummary = if (isHtml && normalized.contains("<table")) "HTML（已保留语义表格跨行跨列结构）" else null
            )
        }
        AiImportDocumentKind.XLSX -> extractXlsxDocument(bytes)
        AiImportDocumentKind.DOCX -> extractDocxDocument(bytes)
        AiImportDocumentKind.PPTX -> extractPptxDocument(bytes)
        AiImportDocumentKind.ODS -> extractOdsDocument(bytes)
        else -> null
    }
}

private fun formatLabel(kind: AiImportDocumentKind): String = when (kind) {
    AiImportDocumentKind.PLAIN_TEXT -> "文本"
    AiImportDocumentKind.XLSX -> "XLSX 工作簿"
    AiImportDocumentKind.DOCX -> "DOCX 文档"
    AiImportDocumentKind.PPTX -> "PPTX 演示文稿"
    AiImportDocumentKind.ODS -> "ODS 工作簿"
    AiImportDocumentKind.PDF -> "PDF"
    AiImportDocumentKind.IMAGE -> "图片"
    AiImportDocumentKind.ICS -> "ICS"
    AiImportDocumentKind.UNKNOWN -> "文件"
}

private fun decodeTextDocument(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    return when {
        bytes.startsWithBytes(0xEF, 0xBB, 0xBF) -> bytes.copyOfRange(3, bytes.size).toString(StandardCharsets.UTF_8)
        bytes.startsWithBytes(0xFF, 0xFE) -> bytes.copyOfRange(2, bytes.size).toString(StandardCharsets.UTF_16LE)
        bytes.startsWithBytes(0xFE, 0xFF) -> bytes.copyOfRange(2, bytes.size).toString(StandardCharsets.UTF_16BE)
        else -> decodeStrictUtf8(bytes) ?: bytes.toString(Charset.forName("GB18030"))
    }
}

private fun ByteArray.startsWithBytes(vararg values: Int): Boolean =
    size >= values.size && values.indices.all { this[it].toInt() and 0xFF == values[it] }

private fun decodeStrictUtf8(bytes: ByteArray): String? = try {
    StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes))
        .toString()
} catch (_: CharacterCodingException) {
    null
}

/** Preserves semantic <table> with rowspan/colspan so exported web timetables never flatten into misaligned text. */
private fun htmlToStructuredText(html: String): String {
    val cleaned = html
        .replace(Regex("(?is)<(script|style|noscript|svg|head)\\b.*?</\\1>"), " ")
        .replace(Regex("(?is)<!--.*?-->"), " ")
    if (!Regex("(?i)<table\\b").containsMatchIn(cleaned)) {
        return cleaned
            .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</tr>|</li>|</h[1-6]>"), "\n")
            .replace(Regex("(?i)</td>|</th>"), "\t")
            .replace(Regex("(?s)<[^>]+>"), " ")
            .let(::decodeXmlEntities)
    }
    return buildString {
        var cursor = 0
        Regex("(?is)<table\\b[^>]*>.*?</table>").findAll(cleaned).forEach { match ->
            val before = cleaned.substring(cursor, match.range.first)
                .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>|</h[1-6]>"), "\n")
                .replace(Regex("(?s)<[^>]+>"), " ")
                .let(::decodeXmlEntities)
                .trim()
            if (before.isNotBlank()) appendLine(before)
            val tableHtml = normalizeHtmlTable(match.value)
            if (tableHtml.isNotBlank()) appendLine(tableHtml)
            cursor = match.range.last + 1
        }
        val tail = cleaned.substring(cursor)
            .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>|</h[1-6]>"), "\n")
            .replace(Regex("(?s)<[^>]+>"), " ")
            .let(::decodeXmlEntities)
            .trim()
        if (tail.isNotBlank()) appendLine(tail)
    }
}

private fun normalizeHtmlTable(tableHtml: String): String = buildString {
    val rows = Regex("(?is)<tr\\b[^>]*>(.*?)</tr>").findAll(tableHtml).toList()
    if (rows.isEmpty()) return ""
    appendLine("<table>")
    rows.forEach { rowMatch ->
        val cells = Regex("(?is)<(th|td)\\b([^>]*)>(.*?)</\\1>").findAll(rowMatch.groupValues[1]).toList()
        if (cells.isEmpty()) return@forEach
        val rendered = cells.map { cell ->
            val tag = cell.groupValues[1].lowercase()
            val attrs = cell.groupValues[2]
            val rowspan = Regex("(?i)\\browspan\\s*=\\s*['\"]?(\\d+)").find(attrs)?.groupValues?.get(1)?.toIntOrNull()
            val colspan = Regex("(?i)\\bcolspan\\s*=\\s*['\"]?(\\d+)").find(attrs)?.groupValues?.get(1)?.toIntOrNull()
            val inner = cell.groupValues[3]
                .replace(Regex("(?i)<br\\s*/?>|</p>|</div>"), " / ")
                .replace(Regex("(?s)<[^>]+>"), " ")
                .let(::decodeXmlEntities)
                .replace(Regex("\\s+"), " ")
                .trim()
            val attrText = buildString {
                if (rowspan != null && rowspan > 1) append(" rowspan=\"$rowspan\"")
                if (colspan != null && colspan > 1) append(" colspan=\"$colspan\"")
            }
            "<$tag$attrText>${escapeMinimalHtml(inner)}</$tag>"
        }
        if (rendered.any { !it.endsWith("></td") && !it.contains("></") }) {
            appendLine("<tr>${rendered.joinToString("")}</tr>")
        }
    }
    append("</table>")
}

private fun extractXlsxDocument(bytes: ByteArray): LocalAiDocumentText {
    val entries = readRelevantZipEntries(bytes) { name ->
        name == "xl/sharedStrings.xml" ||
            name == "xl/workbook.xml" || name == "xl/_rels/workbook.xml.rels" ||
            (name.endsWith(".rels") && (name.startsWith("xl/worksheets/_rels/") || name.startsWith("xl/drawings/_rels/"))) ||
            name == "xl/styles.xml" ||
            (name.startsWith("xl/worksheets/") && name.endsWith(".xml")) ||
            isEmbeddedMediaPath(name, "xl/media/")
    }
    val sheets = entries.entries
        .filter { (name, _) -> name.startsWith("xl/worksheets/") && name.endsWith(".xml") }
        .sortedBy { naturalXmlIndex(it.key) }
    val workbook = entries["xl/workbook.xml"]?.toString(StandardCharsets.UTF_8).orEmpty()
    val sheetPaths = xlsxRelationships(entries, "xl/workbook.xml")
    val sheetTags = Regex("(?is)<sheet\\b([^>]*)/?>").findAll(workbook).map { it.groupValues[1] }.toList()
    val hasHiddenSheets = sheetTags.any { it.xmlAttr("state")?.lowercase() in setOf("hidden", "veryhidden") }
    val visibleSheets = if (sheetTags.isEmpty()) {
        sheets.map { it.key to "" }
    } else sheetTags.mapIndexedNotNull { index, tag ->
        if (tag.xmlAttr("state")?.lowercase() in setOf("hidden", "veryhidden")) return@mapIndexedNotNull null
        val path = if (sheetPaths.isEmpty()) sheets.getOrNull(index)?.key else sheetPaths[tag.xmlAttr("r:id")]
        if (path == null || !path.startsWith("xl/worksheets/") || path !in entries) return@mapIndexedNotNull null
        path to tag.xmlAttr("name").orEmpty()
    }
    // Media lives in a shared directory. When tabs are hidden, only follow visible sheet links.
    val imageEntries = if (!hasHiddenSheets) entries else {
        val visibleMedia = visibleSheets.flatMap { (sheet, _) ->
            xlsxRelationships(entries, sheet).values.flatMap { target ->
                if (target.startsWith("xl/drawings/")) xlsxRelationships(entries, target).values else listOf(target)
            }
        }.toSet()
        entries.filterKeys { it in visibleMedia }
    }
    val embeddedImages = collectEmbeddedImages(imageEntries, "xl/media/")
    require(sheets.isNotEmpty() || embeddedImages.isNotEmpty()) { "XLSX 中没有可读取的工作表或图片" }

    val sharedStrings = entries["xl/sharedStrings.xml"]
        ?.toString(StandardCharsets.UTF_8)
        ?.let(::parseSharedStrings)
        .orEmpty()
    val styleFormats = entries["xl/styles.xml"]
        ?.toString(StandardCharsets.UTF_8)
        ?.let(::parseXlsxStyleDateFormats)
        ?: XlsxStyleFormats(emptyMap(), emptyList())

    val sections = visibleSheets.take(24).mapIndexed { index, (path, name) ->
        val xmlBytes = entries.getValue(path)
        val sheetName = name.ifBlank { "工作表 ${index + 1}" }
        parseXlsxWorksheetSection(sheetName, xmlBytes.toString(StandardCharsets.UTF_8), sharedStrings, styleFormats)
    }.filter { it.renderedText.isNotBlank() }

    val rawText = buildString {
        if (sections.isEmpty() && embeddedImages.isNotEmpty()) {
            appendLine("【XLSX 工作簿】未检测到单元格文字，但提取到 ${embeddedImages.size} 张真实内嵌图片，请结合图片识别课表。")
        } else {
            sections.forEach { section ->
                if (isNotEmpty()) appendLine()
                append(section.renderedText)
            }
            if (embeddedImages.isNotEmpty()) {
                appendLine()
                appendLine("【内嵌图片】工作簿中包含 ${embeddedImages.size} 张真实内嵌图片，可结合视觉内容核对。")
            }
        }
    }
    val normalized = normalizeExtractedDocumentText(rawText)
    require(normalized.any { !it.isWhitespace() } || embeddedImages.isNotEmpty()) {
        "XLSX 工作簿中没有可读取文字或图片"
    }
    val totalMerges = sections.sumOf { it.mergeCount }
    val summary = buildString {
        append("XLSX 工作簿（${sections.size} 张工作表")
        if (totalMerges > 0) append("，保留 $totalMerges 处合并单元格跨度")
        if (embeddedImages.isNotEmpty()) append("，提取 ${embeddedImages.size} 张内嵌图片")
        append("）")
    }
    return LocalAiDocumentText(
        text = normalized,
        formatLabel = "XLSX 工作簿",
        embeddedImages = embeddedImages,
        structuredSummary = summary,
        sheets = sections
    )
}

private enum class ExcelNumberKind { GENERAL, DATE, TIME, DATETIME }

private data class XlsxStyleFormats(
    val customNumFmts: Map<Int, String>,
    val cellXfNumFmtIds: List<Int>
) {
    fun kindForStyleIndex(styleIndex: Int?): ExcelNumberKind {
        if (styleIndex == null || styleIndex !in cellXfNumFmtIds.indices) return ExcelNumberKind.GENERAL
        val numFmtId = cellXfNumFmtIds[styleIndex]
        return when (numFmtId) {
            in 14..17, in 27..31, 36, in 50..58 -> ExcelNumberKind.DATE
            in 18..21, in 32..35, in 45..47 -> ExcelNumberKind.TIME
            22 -> ExcelNumberKind.DATETIME
            else -> classifyCustomExcelFormat(customNumFmts[numFmtId])
        }
    }
}

private fun parseXlsxStyleDateFormats(xml: String): XlsxStyleFormats {
    val custom = linkedMapOf<Int, String>()
    Regex("(?is)<numFmt\\b([^>]*)/?>").findAll(xml).forEach { match ->
        val attrs = match.groupValues[1]
        val id = Regex("(?i)\\bnumFmtId\\s*=\\s*['\"](\\d+)['\"]").find(attrs)?.groupValues?.get(1)?.toIntOrNull()
        val code = Regex("(?i)\\bformatCode\\s*=\\s*['\"]([^'\"]*)['\"]").find(attrs)?.groupValues?.get(1)?.let(::decodeXmlEntities)
        if (id != null && code != null) custom[id] = code
    }
    val cellXfsBody = Regex("(?is)<cellXfs\\b[^>]*>(.*?)</cellXfs>").find(xml)?.groupValues?.get(1).orEmpty()
    val xfIds = Regex("(?is)<xf\\b([^>]*)/?>").findAll(cellXfsBody).map { match ->
        Regex("(?i)\\bnumFmtId\\s*=\\s*['\"](\\d+)['\"]").find(match.groupValues[1])?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }.toList()
    return XlsxStyleFormats(custom, xfIds)
}

private fun classifyCustomExcelFormat(code: String?): ExcelNumberKind {
    if (code.isNullOrBlank()) return ExcelNumberKind.GENERAL
    val cleaned = code.lowercase()
        .replace(Regex("\"[^\"]*\""), "")
        .replace(Regex("\\[[^\\]]*\\]"), "")
    val hasDate = Regex("\\b(?:yy|yyyy|dd)\\b|年|月|日").containsMatchIn(cleaned)
    val hasTime = Regex("(?:hh?|mm?):(?:mm?|ss?)|时|分").containsMatchIn(cleaned)
    return when {
        hasDate && hasTime -> ExcelNumberKind.DATETIME
        hasTime -> ExcelNumberKind.TIME
        hasDate -> ExcelNumberKind.DATE
        else -> ExcelNumberKind.GENERAL
    }
}

private fun formatExcelNumericCell(raw: String, kind: ExcelNumberKind): String {
    if (kind == ExcelNumberKind.GENERAL) return raw
    val value = raw.toDoubleOrNull() ?: return raw
    return when (kind) {
        ExcelNumberKind.TIME -> formatExcelTimeFraction(value) ?: raw
        ExcelNumberKind.DATE -> formatExcelSerialDate(value) ?: raw
        ExcelNumberKind.DATETIME -> {
            val date = formatExcelSerialDate(value)
            val time = formatExcelTimeFraction(value)
            if (date != null && time != null) "$date $time" else date ?: time ?: raw
        }
        ExcelNumberKind.GENERAL -> raw
    }
}

private fun formatExcelTimeFraction(serial: Double): String? {
    val fraction = serial - floor(serial)
    if (fraction < 0.0 || fraction >= 1.0) return null
    val totalMinutes = (fraction * 24.0 * 60.0).roundToInt().coerceIn(0, 23 * 60 + 59)
    return LocalTime.of(totalMinutes / 60, totalMinutes % 60).format(DateTimeFormatter.ofPattern("HH:mm"))
}

private fun formatExcelSerialDate(serial: Double): String? {
    val days = floor(serial).toLong()
    if (days !in 1L..100_000L) return null
    // Excel epoch starts 1899-12-30 accounting for the historical 1900-02-29 bug.
    return runCatching { LocalDate.of(1899, 12, 30).plusDays(days).toString() }.getOrNull()
}

private fun parseSharedStrings(xml: String): List<String> =
    Regex("(?is)<si\\b[^>]*>(.*?)</si>").findAll(xml).map { match ->
        extractXmlTextNodes(match.groupValues[1]).joinToString("")
    }.toList()

private fun String.xmlAttr(name: String): String? =
    Regex("""(?is)(?:^|\s)$name\s*=\s*(['"])(.*?)\1""").find(this)?.groupValues?.get(2)?.let(::decodeXmlEntities)

private fun xlsxRelationships(entries: Map<String, ByteArray>, part: String): Map<String, String> {
    val rels = part.substringBeforeLast('/') + "/_rels/" + part.substringAfterLast('/') + ".rels"
    val xml = entries[rels]?.toString(StandardCharsets.UTF_8) ?: return emptyMap()
    return Regex("(?is)<Relationship\\b([^>]*)/?>").findAll(xml).mapNotNull { match ->
        val attrs = match.groupValues[1]
        if (attrs.xmlAttr("TargetMode").equals("External", true)) return@mapNotNull null
        val id = attrs.xmlAttr("Id") ?: return@mapNotNull null
        val target = attrs.xmlAttr("Target") ?: return@mapNotNull null
        val resolved = runCatching { URI("/$part").resolve(target).normalize() }.getOrNull() ?: return@mapNotNull null
        if (resolved.isAbsolute || resolved.rawAuthority != null) return@mapNotNull null
        id to resolved.path.removePrefix("/")
    }.toMap()
}

private fun parseXlsxWorksheetSection(
    sheetName: String,
    xml: String,
    sharedStrings: List<String>,
    styles: XlsxStyleFormats
): SpreadsheetSheetSection {
    val merges = parseXlsxMergeCells(xml)
    val hiddenCols = parseXlsxHiddenColumns(xml)
    val cellsByRow = linkedMapOf<Int, MutableMap<Int, String>>()
    val hiddenRows = mutableSetOf<Int>()
    var maxCol = -1
    var nextRow = 0

    Regex("(?is)<row\\b([^>]*?)(?:/>|>(.*?)</row>)").findAll(xml).forEach { rowMatch ->
        val rowAttrs = rowMatch.groupValues[1]
        val rowNumber = Regex("(?i)\\br\\s*=\\s*['\"](\\d+)['\"]").find(rowAttrs)?.groupValues?.get(1)?.toIntOrNull()
        val rowIndex = (rowNumber?.minus(1)) ?: nextRow
        require(rowIndex in 0 until 1_048_576) { "工作表行号超出范围" }
        nextRow = rowIndex + 1
        val isHidden = Regex("(?i)\\bhidden\\s*=\\s*['\"](?:1|true)['\"]").containsMatchIn(rowAttrs)
        if (isHidden) {
            hiddenRows += rowIndex
            return@forEach
        }
        var sequentialColumn = 0
        Regex("(?is)<c\\b([^>]*?)(?:/>|>(.*?)</c>)").findAll(rowMatch.groupValues[2]).forEach cell@{ cellMatch ->
            val attributes = cellMatch.groupValues[1]
            val body = cellMatch.groupValues[2]
            val coordMatch = Regex("(?i)\\br\\s*=\\s*['\"]([A-Z]+)(\\d+)['\"]").find(attributes)
            val column = coordMatch?.groupValues?.getOrNull(1)?.let(::spreadsheetColumnIndex) ?: sequentialColumn
            sequentialColumn = column + 1
            if (column >= 128 || column in hiddenCols) return@cell
            val type = Regex("(?i)\\bt\\s*=\\s*['\"]([^'\"]+)['\"]").find(attributes)?.groupValues?.getOrNull(1).orEmpty()
            val styleIndex = Regex("(?i)\\bs\\s*=\\s*['\"](\\d+)['\"]").find(attributes)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val rawValue = when (type) {
                "inlineStr" -> extractXmlTextNodes(body).joinToString("")
                "s" -> Regex("(?is)<v\\b[^>]*>(.*?)</v>").find(body)?.groupValues?.getOrNull(1)
                    ?.trim()?.toIntOrNull()?.let(sharedStrings::getOrNull).orEmpty()
                "str", "e" -> Regex("(?is)<v\\b[^>]*>(.*?)</v>").find(body)?.groupValues?.getOrNull(1)
                    ?.let(::decodeXmlEntities).orEmpty()
                else -> {
                    val v = Regex("(?is)<v\\b[^>]*>(.*?)</v>").find(body)?.groupValues?.getOrNull(1)
                        ?.let(::decodeXmlEntities)?.trim().orEmpty()
                    if (v.isNotEmpty()) formatExcelNumericCell(v, styles.kindForStyleIndex(styleIndex)) else ""
                }
            }.trim()
            if (rawValue.isNotEmpty()) {
                cellsByRow.getOrPut(rowIndex) { linkedMapOf() }[column] = rawValue
                if (column > maxCol) maxCol = column
            }
        }
    }
    merges.forEach { span ->
        if (span.endCol in 0..127 && span.endCol > maxCol) maxCol = span.endCol
    }
    val activeRows = cellsByRow.keys
    if (activeRows.isEmpty()) {
        return SpreadsheetSheetSection(sheetName, "空", 0, 0, merges.size, hiddenRows.size, "")
    }
    val minRow = activeRows.minOrNull() ?: 0
    val lastContentRow = activeRows.maxOrNull() ?: 0
    val maxRow = maxOf(lastContentRow, merges.filter { it.startRow in minRow..lastContentRow }.maxOfOrNull { it.endRow } ?: 0)
    val colCount = (maxCol + 1).coerceAtLeast(1)
    val dimension = "${columnLetters(0)}${minRow + 1}:${columnLetters(colCount - 1)}${maxRow + 1}"

    // Preserve the original coordinates even for sparse sheets and hidden or blank leading rows.
    val rendered = buildString {
        append("【$sheetName】（范围 $dimension")
        if (merges.isNotEmpty()) append("，合并单元格 ${merges.size} 处")
        if (hiddenRows.isNotEmpty()) append("，已略过 ${hiddenRows.size} 行不可见内容")
        appendLine("）")
        if (merges.isEmpty()) {
            // Simple rectangular sheet: compact TSV is optimal and exact.
            for (r in activeRows.sorted()) {
                if (length >= MaxAiExtractedDocumentChars) break
                val rowMap = cellsByRow[r].orEmpty()
                val cells = (0 until colCount).map { c -> rowMap[c].orEmpty() }.dropLastWhile(String::isBlank)
                if (cells.any(String::isNotBlank)) appendLine(cells.joinToString("\t"))
            }
        } else {
            append(renderMergedGridHtml(minRow..maxRow, 0 until colCount, cellsByRow, merges, hiddenRows))
        }
    }.trim()

    return SpreadsheetSheetSection(
        name = sheetName,
        dimension = dimension,
        rowCount = maxRow - minRow + 1 - hiddenRows.count { it in minRow..maxRow },
        colCount = colCount,
        mergeCount = merges.size,
        hiddenRowCount = hiddenRows.size,
        renderedText = rendered,
        cellsByRow = cellsByRow,
        lastRowIndex = maxRow,
        hiddenRows = hiddenRows,
        merges = merges
    )
}

internal fun renderMergedGridHtml(
    rowIndices: IntRange,
    columns: IntRange,
    cellsByRow: Map<Int, Map<Int, String>>,
    merges: List<SheetMergeSpan>,
    hiddenRows: Set<Int>
): String {
    // Track one span per visible column, never allocate an entry for every covered cell.
    val spans = merges.filter {
        it.endRow >= rowIndices.first && it.startRow <= rowIndices.last &&
            it.endCol >= columns.first && it.startCol <= columns.last && it.startRow !in hiddenRows
    }.sortedBy { it.startRow }
    val active = arrayOfNulls<SheetMergeSpan>(columns.last + 1)
    var next = 0
    var lastCoveredRow = -1
    var firstVisibleRow = true
    return buildString {
        appendLine("<table>")
        for (r in rowIndices) {
            if (length >= MaxAiExtractedDocumentChars) break
            if (r in hiddenRows) continue
            while (next < spans.size && spans[next].startRow <= r) {
                val span = spans[next++]
                lastCoveredRow = maxOf(lastCoveredRow, span.endRow)
                for (c in maxOf(span.startCol, columns.first)..minOf(span.endCol, columns.last)) active[c] = span
            }
            val rowMap = cellsByRow[r].orEmpty()
            if (r > lastCoveredRow && rowMap.keys.none { it in columns }) continue
            append("<tr data-row=\"${r + 1}\">")
            for (c in columns) {
                val merge = active[c]?.takeIf { it.endRow >= r }
                if (merge != null && ((!firstVisibleRow && r > merge.startRow) || c > maxOf(merge.startCol, columns.first))) continue
                val value = if (merge == null) rowMap[c].orEmpty()
                    else cellsByRow[merge.startRow]?.get(merge.startCol).orEmpty()
                val attrs = buildString {
                    if (merge != null) {
                        val end = minOf(merge.endRow, rowIndices.last)
                        val rs = end - r + 1 - hiddenRows.count { it in r..end }
                        val cs = minOf(merge.endCol, columns.last) - c + 1
                        if (rs > 1) append(" rowspan=\"$rs\"")
                        if (cs > 1) append(" colspan=\"$cs\"")
                        append(" data-ref=\"${merge.ref}\"")
                    } else if (value.isNotEmpty()) {
                        append(" data-ref=\"${columnLetters(c)}${r + 1}\"")
                    }
                }
                append("<td$attrs>${escapeMinimalHtml(value)}</td>")
            }
            appendLine("</tr>")
            firstVisibleRow = false
        }
        append("</table>")
    }
}

private fun parseXlsxMergeCells(xml: String): List<SheetMergeSpan> =
    Regex("(?is)<mergeCell\\b[^>]*\\bref\\s*=\\s*['\"]([A-Z]+)(\\d+):([A-Z]+)(\\d+)['\"]")
        .findAll(xml)
        .mapNotNull { m ->
            val sc = spreadsheetColumnIndex(m.groupValues[1])
            val sr = (m.groupValues[2].toIntOrNull() ?: return@mapNotNull null) - 1
            val ec = spreadsheetColumnIndex(m.groupValues[3])
            val er = (m.groupValues[4].toIntOrNull() ?: return@mapNotNull null) - 1
            if (sr in 0..er && er < 1_048_576 && sc in 0..ec && ec < 16_384) {
                SheetMergeSpan(sr, sc, er, ec, "${m.groupValues[1]}${m.groupValues[2]}:${m.groupValues[3]}${m.groupValues[4]}")
            } else null
        }.toList()

private fun parseXlsxHiddenColumns(xml: String): Set<Int> {
    val hidden = mutableSetOf<Int>()
    Regex("(?is)<col\\b([^>]*)/?>").findAll(xml).forEach { m ->
        val attrs = m.groupValues[1]
        if (!Regex("(?i)\\bhidden\\s*=\\s*['\"](?:1|true)['\"]").containsMatchIn(attrs)) return@forEach
        val min = Regex("(?i)\\bmin\\s*=\\s*['\"](\\d+)['\"]").find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: return@forEach
        val max = Regex("(?i)\\bmax\\s*=\\s*['\"](\\d+)['\"]").find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: min
        for (col in (min - 1)..minOf(max - 1, 127)) hidden += col
    }
    return hidden
}

internal fun spreadsheetColumnIndex(letters: String): Int {
    var result = 0
    letters.uppercase().forEach { char ->
        if (char !in 'A'..'Z') return@forEach
        result = result * 26 + (char - 'A' + 1)
    }
    return (result - 1).coerceAtLeast(0)
}

internal fun columnLetters(index: Int): String {
    var n = index + 1
    val sb = StringBuilder()
    while (n > 0) {
        val rem = (n - 1) % 26
        sb.append(('A'.code + rem).toChar())
        n = (n - 1) / 26
    }
    return sb.reverse().toString()
}

private fun extractDocxDocument(bytes: ByteArray): LocalAiDocumentText {
    val entries = readRelevantZipEntries(bytes) { name ->
        name == "word/document.xml" || isEmbeddedMediaPath(name, "word/media/")
    }
    val documentXml = entries["word/document.xml"]?.toString(StandardCharsets.UTF_8)
    val embeddedImages = collectEmbeddedImages(entries, "word/media/")
    require(documentXml != null || embeddedImages.isNotEmpty()) { "DOCX 中缺少正文内容或图片" }

    val rawText = if (documentXml != null) {
        parseDocxBodyWithTables(documentXml)
    } else ""
    val combined = buildString {
        if (rawText.isNotBlank()) appendLine(rawText)
        if (embeddedImages.isNotEmpty()) {
            if (isNotEmpty()) appendLine()
            append("【内嵌图片】文档中包含 ${embeddedImages.size} 张真实内嵌图片，请结合图片识别课表。")
        }
    }
    val normalized = normalizeExtractedDocumentText(combined)
    require(normalized.any { !it.isWhitespace() } || embeddedImages.isNotEmpty()) {
        "DOCX 文档中没有可读取文字或图片"
    }
    val hasTables = normalized.contains("<table")
    val summary = buildString {
        append("DOCX 文档")
        if (hasTables || embeddedImages.isNotEmpty()) {
            val notes = buildList {
                if (hasTables) add("保留表格跨行跨列结构")
                if (embeddedImages.isNotEmpty()) add("提取 ${embeddedImages.size} 张内嵌图片")
            }
            append("（${notes.joinToString("，")}）")
        }
    }
    return LocalAiDocumentText(
        text = normalized,
        formatLabel = "DOCX 文档",
        embeddedImages = embeddedImages,
        structuredSummary = summary
    )
}

/** Preserves Word <w:tbl> horizontal (<w:gridSpan>) and vertical (<w:vMerge>) merges as semantic HTML tables. */
private fun parseDocxBodyWithTables(xml: String): String {
    val body = Regex("(?is)<w:body\\b[^>]*>(.*)</w:body>").find(xml)?.groupValues?.get(1) ?: xml
    val out = StringBuilder()
    var cursor = 0
    Regex("(?is)<w:tbl\\b[^>]*>.*?</w:tbl>").findAll(body).forEach { tblMatch ->
        val before = body.substring(cursor, tblMatch.range.first)
            .replace(Regex("(?i)<w:tab\\b[^>]*/>"), "\t")
            .replace(Regex("(?i)</w:p>"), "\n")
            .let(::xmlMarkupToText)
            .trim()
        if (before.isNotBlank()) out.appendLine(before)
        val tableHtml = parseDocxTable(tblMatch.value)
        if (tableHtml.isNotBlank()) out.appendLine(tableHtml)
        cursor = tblMatch.range.last + 1
    }
    val after = body.substring(cursor)
        .replace(Regex("(?i)<w:tab\\b[^>]*/>"), "\t")
        .replace(Regex("(?i)</w:p>"), "\n")
        .let(::xmlMarkupToText)
        .trim()
    if (after.isNotBlank()) out.appendLine(after)
    return out.toString()
}

private fun parseDocxTable(tblXml: String): String {
    data class DocxCell(val text: String, val colStart: Int, val colSpan: Int, val vMerge: String?)
    val gridRows = mutableListOf<List<DocxCell>>()
    Regex("(?is)<w:tr\\b[^>]*>(.*?)</w:tr>").findAll(tblXml).forEach { trMatch ->
        val cells = mutableListOf<DocxCell>()
        var col = 0
        Regex("(?is)<w:tc\\b[^>]*>(.*?)</w:tc>").findAll(trMatch.groupValues[1]).forEach { tcMatch ->
            val tcBody = tcMatch.groupValues[1]
            val tcPr = Regex("(?is)<w:tcPr\\b[^>]*>(.*?)</w:tcPr>").find(tcBody)?.groupValues?.get(1).orEmpty()
            val gridSpan = Regex("(?is)<w:gridSpan\\b[^>]*\\bw:val\\s*=\\s*['\"](\\d+)['\"]")
                .find(tcPr)?.groupValues?.get(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val vMergeMatch = Regex("(?is)<w:vMerge\\b([^>]*)/?>").find(tcPr)
            val vMerge = if (vMergeMatch == null) null else {
                Regex("(?i)\\bw:val\\s*=\\s*['\"]([^'\"]+)['\"]").find(vMergeMatch.groupValues[1])
                    ?.groupValues?.get(1)?.lowercase() ?: "continue"
            }
            val cellText = tcBody
                .replace(Regex("(?i)</w:p>"), " / ")
                .let(::xmlMarkupToText)
                .replace(Regex("\\s+/\\s+"), " / ")
                .trim(' ', '/')
            cells += DocxCell(cellText, col, gridSpan, vMerge)
            col += gridSpan
        }
        if (cells.isNotEmpty()) gridRows += cells
    }
    if (gridRows.isEmpty()) return ""

    // Compute exact rowspan for each vMerge="restart" cell.
    val rowSpans = HashMap<Pair<Int, Int>, Int>()
    val skipCells = HashSet<Pair<Int, Int>>()
    for (r in gridRows.indices) {
        gridRows[r].forEachIndexed { idx, cell ->
            if (cell.vMerge == "continue") {
                skipCells += (r to idx)
            } else if (cell.vMerge == "restart") {
                var span = 1
                var nextRow = r + 1
                while (nextRow < gridRows.size) {
                    val below = gridRows[nextRow].firstOrNull { it.colStart == cell.colStart }
                    if (below != null && below.vMerge == "continue") {
                        span++
                        nextRow++
                    } else break
                }
                rowSpans[r to idx] = span
            }
        }
    }
    return buildString {
        appendLine("<table>")
        gridRows.forEachIndexed { r, cells ->
            append("<tr>")
            cells.forEachIndexed { idx, cell ->
                if ((r to idx) in skipCells) return@forEachIndexed
                val rs = rowSpans[r to idx] ?: 1
                val attrs = buildString {
                    if (rs > 1) append(" rowspan=\"$rs\"")
                    if (cell.colSpan > 1) append(" colspan=\"${cell.colSpan}\"")
                }
                append("<td$attrs>${escapeMinimalHtml(cell.text)}</td>")
            }
            appendLine("</tr>")
        }
        append("</table>")
    }
}

private fun extractPptxDocument(bytes: ByteArray): LocalAiDocumentText {
    val entries = readRelevantZipEntries(bytes) { name ->
        (name.startsWith("ppt/slides/slide") && name.endsWith(".xml")) ||
            isEmbeddedMediaPath(name, "ppt/media/")
    }
    val slides = entries.entries
        .filter { (name, _) -> name.startsWith("ppt/slides/slide") && name.endsWith(".xml") }
        .sortedBy { naturalXmlIndex(it.key) }
    val embeddedImages = collectEmbeddedImages(entries, "ppt/media/")
    require(slides.isNotEmpty() || embeddedImages.isNotEmpty()) { "PPTX 中没有可读取的幻灯片或图片" }
    val rawText = buildString {
        slides.take(80).forEachIndexed { index, (_, slide) ->
            val slideText = slide.toString(StandardCharsets.UTF_8)
                .replace(Regex("(?i)<a:br\\b[^>]*/>|</a:p>"), "\n")
                .let(::xmlMarkupToText)
                .trim()
            if (slideText.isNotBlank()) {
                if (isNotEmpty()) appendLine()
                appendLine("【幻灯片 ${index + 1}】")
                append(slideText)
            }
        }
        if (embeddedImages.isNotEmpty()) {
            if (isNotEmpty()) appendLine()
            append("【内嵌图片】演示文稿中包含 ${embeddedImages.size} 张真实内嵌图片，请结合图片核对。")
        }
    }
    val normalized = normalizeExtractedDocumentText(rawText)
    require(normalized.any { !it.isWhitespace() } || embeddedImages.isNotEmpty()) {
        "PPTX 演示文稿中没有可读取文字或图片"
    }
    return LocalAiDocumentText(
        text = normalized,
        formatLabel = "PPTX 演示文稿",
        embeddedImages = embeddedImages,
        structuredSummary = if (embeddedImages.isNotEmpty()) "PPTX 演示文稿（提取 ${embeddedImages.size} 张内嵌图片）" else null
    )
}

private fun extractOdsDocument(bytes: ByteArray): LocalAiDocumentText {
    val entries = readRelevantZipEntries(bytes) { name ->
        name == "content.xml" || isEmbeddedMediaPath(name, "Pictures/")
    }
    val contentXml = entries["content.xml"]?.toString(StandardCharsets.UTF_8)
    val visibleMedia = mutableSetOf<String>()
    val rawText = if (contentXml != null) parseOdsTables(contentXml, visibleMedia) else ""
    val hasHiddenContent = contentXml?.let { odsHidden.containsMatchIn(it) } == true
    val embeddedImages = collectEmbeddedImages(
        if (hasHiddenContent) entries.filterKeys { it in visibleMedia } else entries, "Pictures/"
    )
    require(contentXml != null || embeddedImages.isNotEmpty()) { "ODS 中缺少工作表内容或图片" }
    val combined = buildString {
        if (rawText.isNotBlank()) appendLine(rawText)
        if (embeddedImages.isNotEmpty()) {
            if (isNotEmpty()) appendLine()
            append("【内嵌图片】工作簿中包含 ${embeddedImages.size} 张真实内嵌图片，请结合图片识别课表。")
        }
    }
    val normalized = normalizeExtractedDocumentText(combined)
    require(normalized.any { !it.isWhitespace() } || embeddedImages.isNotEmpty()) {
        "ODS 工作簿中没有可读取文字或图片"
    }
    return LocalAiDocumentText(
        text = normalized,
        formatLabel = "ODS 工作簿",
        embeddedImages = embeddedImages,
        structuredSummary = buildString {
            append("ODS 工作簿")
            if (normalized.contains("<table") || embeddedImages.isNotEmpty()) {
                val notes = buildList {
                    if (normalized.contains("<table")) add("保留合并跨度结构")
                    if (embeddedImages.isNotEmpty()) add("提取 ${embeddedImages.size} 张内嵌图片")
                }
                append("（${notes.joinToString("，")}）")
            }
        }
    )
}

private val odsHidden = Regex("""(?i)table:(?:visibility\s*=\s*['"](?:collapse|filter)|display\s*=\s*['"](?:false|0))['"]""")

private fun parseOdsTables(xml: String, visibleMedia: MutableSet<String>): String {
    val tables = Regex("(?is)<table:table(?=\\s|>)([^>]*)>(.*?)</table:table>").findAll(xml).toList()
    if (tables.isEmpty()) {
        return xml
            .replace(Regex("(?i)</table:table-cell>"), "\t")
            .replace(Regex("(?i)</table:table-row>|</text:p>"), "\n")
            .let(::xmlMarkupToText)
    }
    return buildString {
        tables.take(24).forEachIndexed { idx, tableMatch ->
            if (odsHidden.containsMatchIn(tableMatch.groupValues[1])) return@forEachIndexed
            val name = Regex("(?i)table:name\\s*=\\s*['\"]([^'\"]*)['\"]")
                .find(tableMatch.groupValues[1])?.groupValues?.get(1)?.let(::decodeXmlEntities)
                .orEmpty().ifBlank { "工作表 ${idx + 1}" }
            val body = tableMatch.groupValues[2]
            val hasSpans = Regex("""(?i)table:number-(?:rows|columns)-spanned\s*=\s*['"](?:[2-9]|1\d)""").containsMatchIn(body)
            val hiddenColumns = mutableListOf<IntRange>()
            var nextColumn = 0
            Regex("(?is)<table:table-column(?=\\s|/?>)([^>]*)>").findAll(body).forEach { column ->
                val attrs = column.groupValues[1]
                val count = attrs.xmlAttr("table:number-columns-repeated")?.toIntOrNull()?.coerceIn(1, 16384) ?: 1
                if (odsHidden.containsMatchIn(attrs)) hiddenColumns += nextColumn until nextColumn + count
                nextColumn += count
            }
            val rowsOut = mutableListOf<String>()
            Regex("(?is)<table:table-row(?=\\s|/?>)([^>]*?)(?:/>|>(.*?)</table:table-row>)").findAll(body).forEach { rowMatch ->
                val rowAttrs = rowMatch.groupValues[1]
                if (odsHidden.containsMatchIn(rowAttrs)) return@forEach
                val cellItems = mutableListOf<String>()
                var rowHasText = false
                var column = 0
                Regex("(?is)<table:(table-cell|covered-table-cell)\\b([^>]*?)(?:/>|>(.*?)</table:\\1>)")
                    .findAll(rowMatch.groupValues[2]).forEach cell@{ cellMatch ->
                    val attrs = cellMatch.groupValues[2]
                    val repeated = attrs.xmlAttr("table:number-columns-repeated")?.toIntOrNull()?.coerceIn(1, 16384) ?: 1
                    val first = column
                    column += repeated
                    if (cellMatch.groupValues[1] == "covered-table-cell") return@cell
                    val visible = repeated - hiddenColumns.sumOf {
                        (minOf(it.last + 1, column) - maxOf(it.first, first)).coerceAtLeast(0)
                    }
                    if (visible <= 0) return@cell
                    val rs = Regex("(?i)table:number-rows-spanned\\s*=\\s*['\"](\\d+)['\"]")
                        .find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                    val cs = Regex("(?i)table:number-columns-spanned\\s*=\\s*['\"](\\d+)['\"]")
                        .find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                    val content = cellMatch.groupValues[3]
                    Regex("""xlink:href\s*=\s*['"](?:\./)?(Pictures/[^'"]+)['"]""").findAll(content)
                        .forEach { visibleMedia += decodeXmlEntities(it.groupValues[1]) }
                    val text = content
                        .replace(Regex("(?i)</text:p>"), " / ")
                        .let(::xmlMarkupToText)
                        .trim(' ', '/')
                    if (text.isNotBlank()) rowHasText = true
                    val emitCount = if (text.isBlank()) minOf(visible, 128) else minOf(visible, 16)
                    repeat(emitCount) {
                        if (hasSpans) {
                            val spanAttrs = buildString {
                                if (rs > 1) append(" rowspan=\"$rs\"")
                                if (cs > 1) append(" colspan=\"$cs\"")
                            }
                            cellItems += "<td$spanAttrs>${escapeMinimalHtml(text)}</td>"
                        } else {
                            cellItems += text
                        }
                    }
                }
                if (rowHasText) {
                    rowsOut += if (hasSpans) "<tr>${cellItems.joinToString("")}</tr>"
                    else cellItems.dropLastWhile(String::isBlank).joinToString("\t")
                }
            }
            if (rowsOut.isNotEmpty()) {
                if (isNotEmpty()) appendLine()
                appendLine("【$name】")
                if (hasSpans) {
                    appendLine("<table>")
                    rowsOut.forEach { appendLine(it) }
                    append("</table>")
                } else {
                    rowsOut.forEach { appendLine(it) }
                }
            }
        }
    }
}

private fun isEmbeddedMediaPath(path: String, prefix: String): Boolean {
    if (!path.startsWith(prefix, ignoreCase = true)) return false
    val ext = path.substringAfterLast('.', "").lowercase()
    return ext in setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")
}

private fun collectEmbeddedImages(
    entries: Map<String, ByteArray>,
    prefix: String
): List<ExtractedEmbeddedImage> {
    var totalBytes = 0
    return entries.entries
        .filter { (name, data) -> isEmbeddedMediaPath(name, prefix) && data.isNotEmpty() }
        .sortedBy { naturalXmlIndex(it.key) }
        .mapNotNull { (name, data) ->
            if (totalBytes + data.size > MaxEmbeddedImagesTotalBytes) return@mapNotNull null
            val mime = when (name.substringAfterLast('.', "").lowercase()) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "bmp" -> "image/bmp"
                else -> "image/jpeg"
            }
            totalBytes += data.size
            ExtractedEmbeddedImage(name.substringAfterLast('/'), mime, data)
        }
        .take(MaxEmbeddedImagesPerDoc)
}

private fun escapeMinimalHtml(value: String): String = value
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

private fun xmlMarkupToText(xml: String): String {
    val withText = Regex("(?is)<(?:[A-Za-z0-9_-]+:)?t\\b[^>]*>(.*?)</(?:[A-Za-z0-9_-]+:)?t>")
        .replace(xml) { decodeXmlEntities(it.groupValues[1]) }
    return decodeXmlEntities(withText.replace(Regex("(?s)<[^>]+>"), ""))
}

private fun extractXmlTextNodes(fragment: String): List<String> =
    Regex("(?is)<(?:[A-Za-z0-9_-]+:)?t\\b[^>]*>(.*?)</(?:[A-Za-z0-9_-]+:)?t>")
        .findAll(fragment)
        .map { decodeXmlEntities(it.groupValues[1]) }
        .toList()

private fun decodeXmlEntities(value: String): String {
    val numericDecoded = Regex("&#(x[0-9a-fA-F]+|[0-9]+);").replace(value) { match ->
        val raw = match.groupValues[1]
        val codePoint = if (raw.startsWith('x', true)) raw.drop(1).toIntOrNull(16) else raw.toIntOrNull()
        codePoint?.takeIf(Character::isValidCodePoint)?.let(StringBuilder()::appendCodePoint)?.toString()
            ?: match.value
    }
    return numericDecoded
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}

private fun normalizeExtractedDocumentText(value: String): String = value
    .replace("\r\n", "\n")
    .replace('\r', '\n')
    .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), " ")
    .lines()
    .map { it.trimEnd() }
    .joinToString("\n")
    .replace(Regex("\n{4,}"), "\n\n\n")
    .trim()
    .take(MaxAiExtractedDocumentChars)

private fun readRelevantZipEntries(
    bytes: ByteArray,
    include: (String) -> Boolean
): Map<String, ByteArray> {
    val result = linkedMapOf<String, ByteArray>()
    var entryCount = 0
    var relevantBytes = 0
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            entryCount++
            require(entryCount <= MaxZipEntries) { "文档内部文件数量异常，已停止解析" }
            val normalizedName = entry.name.replace('\\', '/').removePrefix("/")
            if (!entry.isDirectory && include(normalizedName)) {
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var entryBytes = 0
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    entryBytes += count
                    relevantBytes += count
                    require(entryBytes <= MaxRelevantZipEntryBytes && relevantBytes <= MaxRelevantZipBytes) {
                        "文档展开后过大，已停止解析"
                    }
                    output.write(buffer, 0, count)
                }
                result[normalizedName] = output.toByteArray()
            }
            zip.closeEntry()
        }
    }
    return result
}

private fun naturalXmlIndex(path: String): Int =
    Regex("(\\d+)(?=\\.[A-Za-z0-9]+$)").find(path)?.value?.toIntOrNull() ?: Int.MAX_VALUE
