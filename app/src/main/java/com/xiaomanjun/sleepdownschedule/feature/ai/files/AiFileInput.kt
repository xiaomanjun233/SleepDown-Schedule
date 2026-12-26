package com.xiaomanjun.sleepdownschedule.feature.ai.files

import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile

internal const val MaxAiImportFileBytes = 20 * 1024 * 1024

sealed interface AiScheduleInput {
    data class ExtractedText(
        val text: String,
        val sourceName: String
    ) : AiScheduleInput

    data class ImageBase64(
        val mimeType: String,
        val base64: String,
        val sourceName: String
    ) : AiScheduleInput

    data class Attachments(
        val images: List<RenderedPageImage>,
        val sourceName: String,
        val text: String = "",
        val pdfs: List<RawFile> = emptyList(),
    ) : AiScheduleInput

    data class CapturedPage(
        val text: String,
        val images: List<RenderedPageImage>,
        val sourceName: String,
        val warnings: List<String>
    ) : AiScheduleInput

    data class RawFile(
        val mimeType: String,
        val fileName: String,
        val bytes: ByteArray
    ) : AiScheduleInput
}

internal fun AiImportFile.asPdfInput(): AiScheduleInput.RawFile {
    require(isPdf)
    return AiScheduleInput.RawFile("application/pdf", displayName, bytes)
}

data class RenderedPageImage(
    val pageIndex: Int,
    val mimeType: String,
    val base64: String
) {
    val dataUrl: String get() = "data:$mimeType;base64,$base64"
}

sealed interface PreprocessResult {
    val routeMessage: String

    data class Text(
        val text: String,
        override val routeMessage: String
    ) : PreprocessResult

    data class Images(
        val images: List<RenderedPageImage>,
        override val routeMessage: String,
        val text: String = ""
    ) : PreprocessResult

    data class Raw(
        val file: AiImportFile,
        val bytes: ByteArray,
        override val routeMessage: String
    ) : PreprocessResult
}
