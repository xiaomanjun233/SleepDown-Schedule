package com.xiaomanjun.sleepdownschedule.feature.importing

data class AiScheduleImportResult(
    val output: String,
    val routeMessage: String,
    val rawOutput: String = output,
    val reasoningOutput: String = "",
    val managedRouteId: String? = null,
    val verifiedEduDraft: com.xiaomanjun.sleepdownschedule.model.ImportDraft? = null
)
