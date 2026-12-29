package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaExceededException
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiVersionBlockedException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import com.xiaomanjun.sleepdownschedule.feature.ai.files.AiMaterialReply
import com.xiaomanjun.sleepdownschedule.feature.ai.files.AiMaterialWorkspace
import com.xiaomanjun.sleepdownschedule.feature.ai.files.EduPrimaryTools
import com.xiaomanjun.sleepdownschedule.feature.ai.files.EduWorkspaceTool
import com.xiaomanjun.sleepdownschedule.feature.ai.files.TaskWorkspaceTool
import com.xiaomanjun.sleepdownschedule.feature.ai.files.ViewImportDetailTool
import com.xiaomanjun.sleepdownschedule.feature.ai.files.eduToolOperation
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.ScheduleImportToolName

internal data class ImportMaterialCall(val id: String, val name: String, val arguments: String)

/** Only local operation labels go to the timeline. Arguments and tool replies stay in the protocol. */
internal suspend fun executeImportMaterialCall(
    call: ImportMaterialCall,
    materials: AiMaterialWorkspace?,
    supportsVision: Boolean,
    interaction: AiImportInteraction?
): AiMaterialReply {
    val evidence = materials?.taskWorkspace?.eduEvidence
    if (evidence?.verifiedScriptDraft != null && (call.name != EduWorkspaceTool ||
            runCatching { eduToolOperation(call.name, Json.parseToJsonElement(call.arguments).jsonObject) }
                .getOrNull() != "OFFER_SAVE")) {
        return AiMaterialReply("课表已通过本地校验，本批次后续工具已跳过。")
    }
    if (call.name == ScheduleImportToolName) return AiMaterialReply(evidence?.feedback
        ?: "读取材料与提交课表请分步调用；先核对工具结果，再单独调用 IMPORT_SCHEDULE。")
    if (call.name == "ASK_IMPORT_DETAILS" && interaction?.hasSteering() == true) {
        return AiMaterialReply("用户已补充信息，请读取下一条要求后继续核对。")
    }
    var label = "核对工具请求"
    val reply = try {
        require(materials != null && call.name in materials.toolNames) { "本轮未提供此工具" }
        require(call.name != ViewImportDetailTool || supportsVision) { "当前模型不支持图片输入" }
        val arguments = Json.parseToJsonElement(call.arguments).jsonObject
        label = "工具调用 · " + materialOperationLabel(call.name, eduToolOperation(call.name, arguments))
        interaction?.publishActivity(label)
        materials.executeSuspend(call.name, arguments)
    } catch (error: Exception) {
        if (error is CancellationException || error is FreeAiQuotaExceededException ||
            error is FreeAiVersionBlockedException) throw error
        interaction?.reportExecutionStep(label, AgentItemPhase.FAILED)
        return AiMaterialReply("工具未完成：${error.message.orEmpty().take(300)}")
    }
    interaction?.reportExecutionStep(label)
    return reply
}

private fun materialOperationLabel(name: String, operation: String): String = when (name) {
    ViewImportDetailTool -> "放大核对原材料细节"
    TaskWorkspaceTool -> when (operation) { "WRITE", "EDIT" -> "编辑本次任务脚本"; "RUN" -> "本地处理任务数据"; else -> "读取本次任务文件" }
    in EduPrimaryTools, EduWorkspaceTool -> when (operation) {
        "NET_LOG" -> "查看页面网络请求"
        "RELOAD_PAGE" -> "刷新页面并捕获请求"
        "RUN_SCRIPT", "RUN_ADAPTER" -> "运行拾光适配并校验课表"
        "PROBE_SCRIPT" -> "探测网页数据并核对结果"
        "VIEW_PAGE" -> "查看当前网页视口"
        "SCROLL" -> "滚动查看网页"
        "REQUEST" -> "查询当前教务接口"
        "OFFER_SAVE" -> "建议保存为自用适配"
        else -> "核对教务页面与本机适配"
    }
    else -> "读取原材料内容"
}
