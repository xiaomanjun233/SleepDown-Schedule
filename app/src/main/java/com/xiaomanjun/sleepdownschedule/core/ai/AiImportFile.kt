package com.xiaomanjun.sleepdownschedule.core.ai

import android.net.Uri

data class AiImportFile(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val bytes: ByteArray
) {
    val sizeBytes: Int get() = bytes.size
    internal val documentKind: AiImportDocumentKind get() = classifyAiImportDocument(displayName, mimeType)
    val isPdf: Boolean get() = documentKind == AiImportDocumentKind.PDF
    val isImage: Boolean get() = documentKind == AiImportDocumentKind.IMAGE
    val isText: Boolean get() = documentKind == AiImportDocumentKind.PLAIN_TEXT
    val isLocalTextDocument: Boolean get() = documentKind in setOf(
        AiImportDocumentKind.PLAIN_TEXT,
        AiImportDocumentKind.XLSX,
        AiImportDocumentKind.DOCX,
        AiImportDocumentKind.PPTX,
        AiImportDocumentKind.ODS
    )
    val isIcs: Boolean get() = mimeType.equals("text/calendar", ignoreCase = true) ||
        mimeType.equals("application/ics", ignoreCase = true) ||
        displayName.endsWith(".ics", ignoreCase = true) ||
        bytes.copyOfRange(0, minOf(bytes.size, 256)).toString(Charsets.UTF_8).contains("BEGIN:VCALENDAR", ignoreCase = true)
    val isJson: Boolean get() = mimeType.equals("application/json", ignoreCase = true) ||
        displayName.endsWith(".json", ignoreCase = true)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiImportFile) return false
        return uri == other.uri &&
            displayName == other.displayName &&
            mimeType == other.mimeType &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = uri.hashCode()
        result = 31 * result + displayName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}
