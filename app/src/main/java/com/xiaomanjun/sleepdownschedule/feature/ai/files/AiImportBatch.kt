package com.xiaomanjun.sleepdownschedule.feature.ai.files

import android.content.Context
import android.net.Uri
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiInputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.StructuredOutputMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val MaxAiImportFiles = 20
internal const val MaxAiImportBatchBytes = 40 * 1024 * 1024

internal suspend fun loadAiImportFiles(context: Context, uris: List<Uri>): List<AiImportFile> {
    val selected = uris.distinct()
    require(selected.size in 1..MaxAiImportFiles) { "每次请选择 1–$MaxAiImportFiles 个文件" }
    var bytes = 0L
    return selected.map { uri ->
        loadAiImportFile(context, uri).getOrThrow().also {
            bytes += it.bytes.size
            require(bytes <= MaxAiImportBatchBytes) { "这组文件总大小不能超过 40MB，请分批选择" }
        }
    }
}

internal data class AiImportBatchPreview(
    val text: String,
    val images: List<RenderedPageImage>,
    val pdfs: List<AiScheduleInput.RawFile>,
    val requiresVision: Boolean = images.isNotEmpty() || pdfs.isNotEmpty(),
    val confirmationMessage: String = "",
    val routeMessage: String = ""
) {
    fun input() = if (images.isEmpty() && pdfs.isEmpty()) AiScheduleInput.ExtractedText(text, "多文件课表")
    else AiScheduleInput.Attachments(images, "多文件课表", text, pdfs)
}

internal suspend fun prepareAiImportBatch(
    context: Context,
    files: List<AiImportFile>,
    directPdf: Boolean = false,
    config: AiProviderConfig? = null
): AiImportBatchPreview = withContext(Dispatchers.IO) {
    val effectiveConfig = config ?: AiProviderConfig(
        providerId = "batch-preview",
        displayName = "batch-preview",
        apiKey = "",
        baseUrl = "",
        model = "",
        endpointStyle = AiEndpointStyle.RESPONSES,
        structuredOutputMode = StructuredOutputMode.JSON_SCHEMA,
        supportsVision = true,
        supportsFileUpload = directPdf,
        supportsPdfDirect = directPdf,
        supportsResponses = true,
        inputMode = AiInputMode.AUTO,
        reasoningEffort = AiReasoningEffort.MEDIUM
    )
    val planned = AiMaterialPlanner.plan(context, files, effectiveConfig)
    AiImportBatchPreview(
        text = planned.previewText,
        images = planned.previewImages,
        pdfs = planned.pdfs,
        requiresVision = planned.requiresVision,
        confirmationMessage = planned.confirmationMessage,
        routeMessage = planned.routeMessage
    )
}
