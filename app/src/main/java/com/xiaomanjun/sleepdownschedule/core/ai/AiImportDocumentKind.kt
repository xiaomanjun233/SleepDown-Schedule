package com.xiaomanjun.sleepdownschedule.core.ai

internal enum class AiImportDocumentKind {
    PLAIN_TEXT,
    XLSX,
    DOCX,
    PPTX,
    ODS,
    PDF,
    IMAGE,
    ICS,
    UNKNOWN
}

private val PlainTextExtensions = setOf(
    "txt", "csv", "tsv", "md", "markdown", "json", "xml", "html", "htm", "log", "yaml", "yml"
)

private const val XlsxMime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
private const val DocxMime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
private const val PptxMime = "application/vnd.openxmlformats-officedocument.presentationml.presentation"
private const val OdsMime = "application/vnd.oasis.opendocument.spreadsheet"

internal fun normalizeAiImportMimeType(displayName: String, reportedMimeType: String?): String {
    val reported = reportedMimeType?.substringBefore(';')?.trim().orEmpty()
    if (reported.isNotBlank() && !reported.equals("application/octet-stream", true)) return reported
    return when (displayName.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "gif" -> "image/gif"
        "heic" -> "image/heic"
        "heif" -> "image/heif"
        "xlsx" -> XlsxMime
        "docx" -> DocxMime
        "pptx" -> PptxMime
        "ods" -> OdsMime
        "csv" -> "text/csv"
        "tsv" -> "text/tab-separated-values"
        "txt", "md", "markdown", "log" -> "text/plain"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "html", "htm" -> "text/html"
        "yaml", "yml" -> "application/yaml"
        "ics" -> "text/calendar"
        else -> reported.ifBlank { "application/octet-stream" }
    }
}

internal fun classifyAiImportDocument(
    displayName: String,
    mimeType: String
): AiImportDocumentKind {
    val extension = displayName.substringAfterLast('.', "").lowercase()
    val mime = mimeType.substringBefore(';').trim().lowercase()
    return when {
        extension == "ics" || mime == "text/calendar" || mime == "application/ics" -> AiImportDocumentKind.ICS
        extension == "pdf" || mime == "application/pdf" -> AiImportDocumentKind.PDF
        mime.startsWith("image/") || extension in setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif") -> AiImportDocumentKind.IMAGE
        extension == "xlsx" || mime == XlsxMime -> AiImportDocumentKind.XLSX
        extension == "docx" || mime == DocxMime -> AiImportDocumentKind.DOCX
        extension == "pptx" || mime == PptxMime -> AiImportDocumentKind.PPTX
        extension == "ods" || mime == OdsMime -> AiImportDocumentKind.ODS
        extension in PlainTextExtensions || mime.startsWith("text/") || mime in setOf(
            "application/json",
            "application/xml",
            "application/csv",
            "application/x-csv",
            "application/yaml"
        ) -> AiImportDocumentKind.PLAIN_TEXT
        else -> AiImportDocumentKind.UNKNOWN
    }
}
