package com.xiaomanjun.sleepdownschedule.feature.ai.files

import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import kotlinx.serialization.json.*

/** The web workflow can complete only with a locally verified script result. */
internal class EduImportEvidence {
    @Volatile var verifiedScriptDraft: ImportDraft? = null
        private set
    var scriptLimitFailure: String? = null
        private set
    @Volatile var askedTimeSlots: Boolean = false
        private set
    @Volatile var hasUserTurn: Boolean = false
        private set

    fun recordVerifiedScriptDraft(draft: ImportDraft) { verifiedScriptDraft = draft }
    fun takeVerifiedScriptDraft(): ImportDraft? = verifiedScriptDraft.also { verifiedScriptDraft = null }
    fun markTimeSlotsAsked() { askedTimeSlots = true }
    fun markUserTurn() { hasUserTurn = true }
    fun recordScriptLimit(failure: String) { scriptLimitFailure = failure }
    val feedback = "此教务任务以实际脚本试跑结果生成预览。请继续核查当前页面，使用 RUN_SCRIPT 提交完整适配，或运行匹配的已同步适配。"
}
