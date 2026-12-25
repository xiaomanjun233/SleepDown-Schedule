package com.xiaomanjun.sleepdownschedule.feature.ai.transport

import com.xiaomanjun.sleepdownschedule.feature.ai.files.AiMaterialWorkspace

internal const val AiImportLogTag = "AiImport"

enum class AiImportHttpPhase {
    REQUEST_CREATED,
    BODY_WRITE_START,
    BODY_WRITE_END,
    HEADERS_RECEIVED,
    FIRST_EVENT,
    BODY_READ_START,
    STREAM_END
}

internal data class AiImportNetworkContext(
    val inputType: String,
    val imageCount: Int = 0,
    val screenshotCount: Int = 0,
    val onPhase: (AiImportHttpPhase) -> Unit = {},
    val processImportanceProvider: () -> Int? = { null },
    val onReasoningUpdate: ((String) -> Unit)? = null,
    val interaction: AiImportInteraction? = null,
    val assistantMemory: String = "",
    val materials: AiMaterialWorkspace? = null,
    val supplementalFileContext: android.content.Context? = null
)
