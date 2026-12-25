package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.core.ai.AgentImageAttachment
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatusIcon
import java.net.URI
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * Provider-independent read-tool protocol.
 *
 * Providers with native function calling can map their calls to these objects later. Text-only
 * providers receive the same deterministic results as compact system messages, so the rest of the
 * Agent never depends on one vendor's wire format.
 */
enum class AgentToolName {
    TASK_WORKSPACE,
    EDU_WORKSPACE,
    READ_IMPORT_MATERIAL,
    VIEW_IMPORT_DETAIL,
    READ_IMPORT_JSON,
    PATCH_IMPORT_JSON,
    GET_ACTION_GUIDE,
    PROPOSE_ACTIONS,
    GET_CURRENT_OVERVIEW,
    SEARCH_COURSES,
    GET_WEEK_SCHEDULE,
    GET_SEMESTER_SCHEDULE,
    GET_PERIODS,
    GET_SETTINGS,
    GET_SCHEDULE_ADJUSTMENTS,
    GET_SCHEDULES,
    GET_CAMPUS_EXAMS,
    GET_CAMPUS_GRADES,
    GET_CAMPUS_CREDITS,
    UPDATE_MEMORY,
    UNKNOWN
}

data class AgentToolCall(
    val id: String,
    val name: AgentToolName,
    val arguments: Map<String, String> = emptyMap(),
    val requestedName: String = name.name,
    val validationError: String? = null
)

data class AgentToolResult(
    val callId: String,
    val name: AgentToolName,
    val success: Boolean,
    val content: String,
    val proposedAnswer: String? = null,
    val images: List<AgentImageAttachment> = emptyList()
)

internal fun AgentToolName.runStatus(): AgentRunStatus = when (this) {
    AgentToolName.TASK_WORKSPACE -> AgentRunStatus(AgentRunStatusIcon.SEARCH, "处理本次任务文件")
    AgentToolName.EDU_WORKSPACE -> AgentRunStatus(AgentRunStatusIcon.SEARCH, "核对教务数据与适配")
    AgentToolName.READ_IMPORT_MATERIAL -> AgentRunStatus(AgentRunStatusIcon.SEARCH, "读取原始材料")
    AgentToolName.VIEW_IMPORT_DETAIL -> AgentRunStatus(AgentRunStatusIcon.SEARCH, "放大核对图片细节")
    AgentToolName.READ_IMPORT_JSON -> AgentRunStatus(AgentRunStatusIcon.SCHEDULE, "读取导入 JSON 草稿")
    AgentToolName.PATCH_IMPORT_JSON -> AgentRunStatus(AgentRunStatusIcon.SCHEDULE, "编辑并校验导入草稿")
    AgentToolName.GET_ACTION_GUIDE -> AgentRunStatus(AgentRunStatusIcon.SETTINGS, "确认操作能力")
    AgentToolName.PROPOSE_ACTIONS -> AgentRunStatus(AgentRunStatusIcon.SCHEDULE, "准备变更预览")
    AgentToolName.UNKNOWN -> AgentRunStatus(AgentRunStatusIcon.THINKING, "修正工具调用")
    AgentToolName.GET_CURRENT_OVERVIEW ->
        AgentRunStatus(AgentRunStatusIcon.OVERVIEW, "读取当前日程")
    AgentToolName.SEARCH_COURSES ->
        AgentRunStatus(AgentRunStatusIcon.SEARCH, "查找课程")
    AgentToolName.GET_WEEK_SCHEDULE ->
        AgentRunStatus(AgentRunStatusIcon.SCHEDULE, "读取本周课表")
    AgentToolName.GET_SEMESTER_SCHEDULE ->
        AgentRunStatus(AgentRunStatusIcon.SCHEDULE, "读取学期课表")
    AgentToolName.GET_PERIODS ->
        AgentRunStatus(AgentRunStatusIcon.PERIOD, "读取节次时间")
    AgentToolName.GET_SETTINGS ->
        AgentRunStatus(AgentRunStatusIcon.SETTINGS, "读取应用设置")
    AgentToolName.GET_SCHEDULE_ADJUSTMENTS ->
        AgentRunStatus(AgentRunStatusIcon.SCHEDULE, "读取调休安排")
    AgentToolName.GET_SCHEDULES ->
        AgentRunStatus(AgentRunStatusIcon.SETTINGS, "读取课表列表")
    AgentToolName.GET_CAMPUS_EXAMS ->
        AgentRunStatus(AgentRunStatusIcon.SCHEDULE, "读取考试安排")
    AgentToolName.GET_CAMPUS_GRADES ->
        AgentRunStatus(AgentRunStatusIcon.OVERVIEW, "读取成绩记录")
    AgentToolName.GET_CAMPUS_CREDITS ->
        AgentRunStatus(AgentRunStatusIcon.OVERVIEW, "读取学分进度")
    AgentToolName.UPDATE_MEMORY ->
        AgentRunStatus(AgentRunStatusIcon.SETTINGS, "更新助理记忆")
}

/** Immutable snapshot reads only need to be exposed once per user turn. */
internal val AgentToolName.isOneShotPerTurn: Boolean
    get() = this !in setOf(AgentToolName.SEARCH_COURSES, AgentToolName.GET_ACTION_GUIDE,
        AgentToolName.PROPOSE_ACTIONS, AgentToolName.UNKNOWN,
        AgentToolName.READ_IMPORT_JSON, AgentToolName.PATCH_IMPORT_JSON,
        AgentToolName.READ_IMPORT_MATERIAL, AgentToolName.VIEW_IMPORT_DETAIL,
        AgentToolName.TASK_WORKSPACE, AgentToolName.EDU_WORKSPACE)

internal fun AgentToolCall.cacheKey(): String = buildString {
    append(if (name == AgentToolName.UNKNOWN) requestedName else name.name)
    validationError?.let { append('\u0000').append(it) }
    normalizedAgentArguments(name, arguments).toSortedMap().forEach { (key, value) ->
        append('\u0000').append(key).append('=').append(value.trim())
    }
}

/**
 * OpenAI-compatible function declarations. The model, not Kotlin keyword rules, chooses which
 * tools to call. Local code only validates the selected name/arguments and executes it against the
 * active schedule-scoped fact snapshot.
 */
internal fun agentToolDefinitions(
    includeMiMoWebSearch: Boolean = false,
    forceMiMoWebSearch: Boolean = false,
    includeMemoryTool: Boolean = false,
    strictFunctions: Boolean = false,
    excludedTools: Set<AgentToolName> = emptySet(),
    importWorkspace: Boolean = false,
    materialSource: Boolean = false,
    materialImages: Boolean = false,
    workspaceTools: List<kotlinx.serialization.json.JsonObject> = emptyList()
): JsonArray = buildJsonArray {
    workspaceTools.forEach { add(it) }
    if (materialSource) add(com.xiaomanjun.sleepdownschedule.feature.ai.files.materialToolDefinition("READ_IMPORT_MATERIAL", false))
    if (materialImages) add(com.xiaomanjun.sleepdownschedule.feature.ai.files.materialToolDefinition("VIEW_IMPORT_DETAIL", false))
    if (importWorkspace) {
        agentImportToolDefinitions(strictFunctions).forEach { add(it) }
        return@buildJsonArray
    }
    add(agentPlanningToolDefinition(AgentToolName.GET_ACTION_GUIDE, strictFunctions))
    add(agentPlanningToolDefinition(AgentToolName.PROPOSE_ACTIONS, strictFunctions))
    if (AgentToolName.GET_CURRENT_OVERVIEW !in excludedTools) add(agentToolDefinition(
        AgentToolName.GET_CURRENT_OVERVIEW,
        "当前日期、时间、学期状态、有效教学周、今天/明天的完整课程记录与实际发生时间、原教学周和天气。",
        strict = strictFunctions
    ))
    if (AgentToolName.SEARCH_COURSES !in excludedTools) add(agentToolDefinition(
        AgentToolName.SEARCH_COURSES,
        "一次组合条件定位当前课表的课程，返回完整记录和真实 ID。query 模糊检索，其余条件精确匹配且同时满足；至少提供一项。定位后直接组合字段修改，无需按字段重复查询。最多展示 24 条，截断时用完整学期快照处理批量目标。",
        courseSearch = true,
        strict = strictFunctions
    ))
    if (AgentToolName.GET_WEEK_SCHEDULE !in excludedTools) add(agentToolDefinition(
        AgentToolName.GET_WEEK_SCHEDULE,
        "当前教学周完整日程，用于空档、冲突和本周安排。",
        strict = strictFunctions
    ))
    if (AgentToolName.GET_SEMESTER_SCHEDULE !in excludedTools) add(agentToolDefinition(
        AgentToolName.GET_SEMESTER_SCHEDULE,
        "当前课表的全部课程记录，用于课程总览、批量或跨周修改。",
        strict = strictFunctions
    ))
    if (AgentToolName.GET_PERIODS !in excludedTools) add(agentToolDefinition(
        AgentToolName.GET_PERIODS,
        "当前节次拓扑、准确时间和全部作息方案；调整节次或时间前读取。",
        strict = strictFunctions
    ))
    if (AgentToolName.GET_SETTINGS !in excludedTools) add(agentToolDefinition(
        AgentToolName.GET_SETTINGS,
        "可访问设置的键、类型、范围和当前值；回答或修改设置前读取。",
        strict = strictFunctions
    ))
    if (AgentToolName.GET_SCHEDULE_ADJUSTMENTS !in excludedTools) add(agentToolDefinition(
        AgentToolName.GET_SCHEDULE_ADJUSTMENTS,
        "读取当前课表已保存的停课日期、补课日期及原课程日期。用户问调休是哪几天、哪天补哪天时，用结果直接回答；也供修改前读取完整调休表。查询无需打开设置。",
        strict = strictFunctions
    ))
    if (AgentToolName.GET_SCHEDULES !in excludedTools) add(agentToolDefinition(
        AgentToolName.GET_SCHEDULES,
        "全部课表（含 ID、名称、是否当前使用）；多课表切换、删除或创建后读取。",
        strict = strictFunctions
    ))
    if (AgentToolName.GET_CAMPUS_EXAMS !in excludedTools) add(agentToolDefinition(
        AgentToolName.GET_CAMPUS_EXAMS,
        "读取校园生活已缓存的考试安排，包含待考列表（日期、倒计时、时间、考场、座位）及往期考试记录。",
        strict = strictFunctions
    ))
    if (AgentToolName.GET_CAMPUS_GRADES !in excludedTools) add(agentToolDefinition(
        AgentToolName.GET_CAMPUS_GRADES,
        "读取校园生活已缓存的课程成绩汇总，包含加权绩点、加权均分、已修学分、未通过数及各学期成绩明细。",
        strict = strictFunctions
    ))
    if (AgentToolName.GET_CAMPUS_CREDITS !in excludedTools) add(agentToolDefinition(
        AgentToolName.GET_CAMPUS_CREDITS,
        "读取校园生活已缓存的学分进度与课表自动更新状态，包含毕业/公选课学分要求、分类汇总及最近同步摘要。",
        strict = strictFunctions
    ))
    if (includeMemoryTool && AgentToolName.UPDATE_MEMORY !in excludedTools) {
        add(agentMemoryToolDefinition(strictFunctions))
    }
    /*
     * PROPOSE_ACTIONS validates a composite plan without writing schedule data. The validated
     * plan uses the existing confirmation protocol; only the user's confirmation can save it.
     */
    if (includeMiMoWebSearch) {
        /*
         * This is MiMo's server-side tool, not a locally executed function. With force_search
         * disabled and tool_choice=auto in the request, MiMo decides whether fresh public web
         * information is needed and returns the summarized answer itself.
         */
        add(buildJsonObject {
            put("type", "web_search")
            put("max_keyword", 3)
            put("force_search", forceMiMoWebSearch)
            put("limit", 1)
        })
    }
}

/**
 * Responses API function tools use a flattened declaration while Chat Completions nests the
 * same fields under `function`. Keep one schema source and adapt only the wire shape.
 */
internal fun agentResponsesToolDefinitions(
    includeMemoryTool: Boolean = false,
    excludedTools: Set<AgentToolName> = emptySet(),
    importWorkspace: Boolean = false,
    materialSource: Boolean = false,
    materialImages: Boolean = false,
    workspaceTools: List<kotlinx.serialization.json.JsonObject> = emptyList()
): JsonArray = buildJsonArray {
    agentToolDefinitions(
        includeMemoryTool = includeMemoryTool,
        strictFunctions = true,
        excludedTools = excludedTools,
        importWorkspace = importWorkspace,
        materialSource = materialSource,
        materialImages = materialImages,
        workspaceTools = workspaceTools
    ).forEach { declaration ->
        val function = declaration.jsonObject["function"]?.jsonObject ?: return@forEach
        add(buildJsonObject {
            put("type", "function")
            function["name"]?.let { put("name", it) }
            function["description"]?.let { put("description", it) }
            function["parameters"]?.let { put("parameters", it) }
            function["strict"]?.let { put("strict", it) }
        })
    }
}

private fun agentMemoryToolDefinition(strict: Boolean) = buildJsonObject {
    put("type", "function")
    put("function", buildJsonObject {
        put("name", AgentToolName.UPDATE_MEMORY.name)
        put(
            "description",
            "谨慎调整长期记忆：先核对当前记忆，只改动有明确依据的条目，保留所有未涉及内容，再提交完整结果。" +
                "不能用本轮摘要或新偏好覆盖整份记忆；整段重写、清空必须有当前用户明确要求，不确定先询问。仅保存跨天仍有价值的稳定偏好或背景；" +
                "不得保存临时任务、当天安排、聊天复述或敏感凭据。没有值得更新的内容时不要调用。"
        )
        put("parameters", buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                put("memory", buildJsonObject {
                    put("type", "string")
                    put(
                        "description",
                        "谨慎合并后的完整记忆文本，未涉及的原有条目必须保留。提交前逐条检查是否遗漏；只有用户明确要求忘记全部内容时才传空字符串。"
                    )
                    put("maxLength", 1200)
                })
            })
            put("required", buildJsonArray { add(JsonPrimitive("memory")) })
            put("additionalProperties", false)
        })
        if (strict) put("strict", true)
    })
}

/**
 * MiMo's web_search extension is intentionally sent only to the documented official endpoint and
 * supported model names. Custom OpenAI-compatible services frequently reject unknown tool types.
 */
internal fun supportsMiMoOfficialWebSearch(
    providerId: String,
    baseUrl: String,
    model: String
): Boolean {
    @Suppress("UNUSED_VARIABLE")
    val configuredProviderId = providerId
    val host = runCatching { URI(baseUrl.trim()).host.orEmpty().lowercase() }.getOrDefault("")
    // Xiaomi currently documents the server-side web_search plugin only on the pay-as-you-go
    // Chat Completions endpoint. Token Plan is deliberately not treated as equivalent here.
    if (host != "api.xiaomimimo.com") return false
    return model.trim().lowercase() in setOf("mimo-v2.5-pro", "mimo-v2.5")
}

internal val AgentCourseSearchFields = linkedMapOf(
    "query" to "课程名、教师或地点的模糊检索词；已有精确条件时可省略",
    "courseId" to "已知真实课程记录 ID，十进制整数",
    "name" to "完整课程名称，精确匹配",
    "teacher" to "当前教师姓名，精确匹配",
    "location" to "当前上课地点，精确匹配",
    "weekday" to "原始课表星期，整数 1（周一）至 7（周日）；实际补课日期请使用日程工具定位",
    "period" to "课程包含的节次，正整数",
    "week" to "课程实际开课的教学周，正整数，考虑单双周"
)

private fun agentToolDefinition(
    name: AgentToolName,
    description: String,
    courseSearch: Boolean = false,
    strict: Boolean = false
) = buildJsonObject {
    put("type", "function")
    put("function", buildJsonObject {
        put("name", name.name)
        put("description", description)
        put("parameters", buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                if (courseSearch) {
                    AgentCourseSearchFields.forEach { (key, description) ->
                        put(key, buildJsonObject {
                            put("type", buildJsonArray { add(JsonPrimitive("string")); add(JsonPrimitive("null")) })
                            put("description", description)
                        })
                    }
                }
            })
            put("required", buildJsonArray {
                // Strict providers require all declared fields; unused filters are JSON null.
                if (courseSearch && strict) AgentCourseSearchFields.keys.forEach { add(JsonPrimitive(it)) }
            })
            put("additionalProperties", false)
        })
        if (strict) put("strict", true)
    })
}
