package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction

/** A revision operates only on the preview draft. The host supplies the implementation. */
internal fun interface AiDraftReviser {
    suspend fun revise(
        context: Context,
        draft: ImportDraft,
        instruction: String,
        history: AiEduImportProgress,
        settings: AiImportSettings,
        interaction: AiImportInteraction?,
        onReasoning: (String) -> Unit,
        onCheckpoint: (ImportDraft, String) -> Unit,
        quotaActionId: String?
    ): AiScheduleImportResult
}
