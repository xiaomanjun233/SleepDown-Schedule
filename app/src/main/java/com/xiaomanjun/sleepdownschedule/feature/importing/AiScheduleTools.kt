package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import com.xiaomanjun.sleepdownschedule.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportProgressPrompt
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiProviderTextResult
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.ScheduleImportToolName
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.collectResponsesReasoning
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.importProgressSummary
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.optionalArray
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.parseChatCompletionTextResult
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.responsesOutputText


fun aiSchedulePrompt(): String = """
识别输入中的真实课表，并调用 IMPORT_SCHEDULE 工具提交结果。
以可见的表头、星期、节次、课程块和周次为准；不要重复长图接缝处的课程。
使用拾光字段：day、position、weeks、startSection/endSection 或 isCustomTime/customStartTime/customEndTime；基准作息写入 timeSlots，学期写入 config。weeks 列出实际有效周次，单双周直接展开。普通课程需要有效节次；纯自定义时间课的节次为 null。缺少决定排课的星期、时间、周次或总周数，且用户要求也未补充时，调用 ASK_IMPORT_DETAILS 提出最多三个清晰问题并等待回答，不要生成占位数据或猜测。
教师、教室等非必填信息可留空，不为此打断导入。开学周由应用在导入后引导用户确认，不根据学校名称或日期猜测。
如果原始课表给出了课程自己的真实起止时间，填写 customStartTime 和 customEndTime（HH:mm）。同节次在不同教学区域可能有不同时间和课间；按各自课程原文填写整体起止时间，不得按统一课间推算。节次作息只是默认值，不能覆盖课程真实时间。逐节铃声只能由真实教务适配器提供，不要自行生成。
没有独立时间意图且课程时刻与默认作息相同时，isCustomTime=false，使用节次；时间不同或用户明确要求固定自定义时间时，isCustomTime=true，保留真实时刻。已有草稿的自定义时间意图不能因恰好匹配网格而丢弃。已知学分填写 credit，备注填写 remark；未知信息不猜测。日期作息使用 comboSchedule，只有原文明确给出日期范围才填写。
changeSummary 必须用简洁中文说明本次识别或修改了哪些课程字段，不能只写“已完成”。
$AiImportProgressPrompt
""".trimIndent()


/** The model's submission schema uses the same ShiGuang fields as files and official adapters. */
private fun scheduleJsonSchemaBody(): JsonObject {
    fun typed(type: String) = buildJsonObject { put("type",JsonPrimitive(type)) }
    fun nullable(type: String) = buildJsonObject { put("type",JsonArray(listOf(type,"null").map(::JsonPrimitive))) }
    fun objectSchema(properties: Map<String,JsonObject>) = buildJsonObject {
        put("type",JsonPrimitive("object"));put("additionalProperties",JsonPrimitive(false))
        put("required",JsonArray(properties.keys.map(::JsonPrimitive)));put("properties",JsonObject(properties))
    }
    fun array(items: JsonObject) = buildJsonObject { put("type",JsonPrimitive("array"));put("items",items) }
    val slot = objectSchema(linkedMapOf("number" to typed("integer"),"startTime" to typed("string"),
        "endTime" to typed("string"),"alias" to nullable("string")))
    val rule = objectSchema(linkedMapOf("name" to typed("string"),"startDate" to typed("string"),"endDate" to typed("string"),
        "defaultClassDuration" to typed("integer"),"defaultBreakDuration" to typed("integer"),"timeSlots" to array(slot)))
    val combo = objectSchema(linkedMapOf("name" to nullable("string"),"publicSchedules" to array(rule)))
    return objectSchema(linkedMapOf(
        "courses" to array(objectSchema(linkedMapOf(
            "name" to typed("string"),"teacher" to typed("string"),"position" to typed("string"),"day" to typed("integer"),
            "startSection" to nullable("integer"),"endSection" to nullable("integer"),"weeks" to integerArraySchema(),
            "isCustomTime" to typed("boolean"),"customStartTime" to nullable("string"),"customEndTime" to nullable("string"),
            "remark" to nullable("string"),"credit" to nullable("number"),"color" to nullable("integer")))),
        "timeSlots" to array(slot),
        "config" to objectSchema(linkedMapOf("semesterStartDate" to nullable("string"),"semesterTotalWeeks" to typed("integer"),
            "defaultClassDuration" to typed("integer"),"defaultBreakDuration" to typed("integer"),"firstDayOfWeek" to typed("integer"))),
        "comboSchedule" to JsonObject(combo + ("type" to JsonArray(listOf("object","null").map(::JsonPrimitive)))),
        "changeSummary" to typed("string")))
}

private fun integerArraySchema(): JsonObject = buildJsonObject {
    put("type", JsonPrimitive("array"))
    put("items", buildJsonObject { put("type", JsonPrimitive("integer")) })
}

internal fun scheduleImportChatTool(): JsonObject = buildJsonObject {
    put("type", JsonPrimitive("function"))
    put("function", buildJsonObject {
        put("name", JsonPrimitive(ScheduleImportToolName))
        put("description", JsonPrimitive("提交识别完成并可由 SleepDown 本地校验的课程表"))
        put("strict", JsonPrimitive(true))
        put("parameters", scheduleJsonSchemaBody())
    })
}

internal fun scheduleImportResponsesTool(): JsonObject = buildJsonObject {
    put("type", JsonPrimitive("function"))
    put("name", JsonPrimitive(ScheduleImportToolName))
    put("description", JsonPrimitive("提交识别完成并可由 SleepDown 本地校验的课程表"))
    put("strict", JsonPrimitive(true))
    put("parameters", scheduleJsonSchemaBody())
}

internal fun parseScheduleToolResult(response: String): AiProviderTextResult? {
    val root = runCatching { Json.parseToJsonElement(response).jsonObject }.getOrNull() ?: return null
    val chatCall = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
        ?.get("message")?.jsonObject
        ?.optionalArray("tool_calls")?.firstOrNull()?.jsonObject
        ?.get("function")?.jsonObject
    val responseCall = root.optionalArray("output")
        ?.mapNotNull { it as? JsonObject }
        ?.firstOrNull { it["type"]?.jsonPrimitive?.contentOrNull == "function_call" }
    val call = chatCall ?: responseCall ?: return null
    if (call["name"]?.jsonPrimitive?.contentOrNull != ScheduleImportToolName) return null
    val arguments = call["arguments"]?.let { value ->
        if (value is JsonPrimitive) value.contentOrNull else value.toString()
    }?.trim().orEmpty()
    if (arguments.isBlank()) return null
    val modelReasoning = runCatching {
        if (root.containsKey("choices")) {
            parseChatCompletionTextResult(response, requireContent = false).reasoning
        } else {
            collectResponsesReasoning(root).joinToString("\n\n")
                .ifBlank { importProgressSummary(responsesOutputText(root)) }
        }
    }.getOrDefault("")
    val changeSummary = runCatching {
        Json.parseToJsonElement(arguments).jsonObject["changeSummary"]
            ?.jsonPrimitive?.contentOrNull.orEmpty()
    }.getOrDefault("")
    val reasoning = listOf(changeSummary, modelReasoning)
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
    return AiProviderTextResult(arguments, reasoning, "tool_call")
}
