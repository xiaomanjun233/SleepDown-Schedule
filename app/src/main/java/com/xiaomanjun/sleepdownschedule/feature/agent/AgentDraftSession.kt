package com.xiaomanjun.sleepdownschedule.feature.agent

import kotlinx.serialization.json.*

/** Only these two operations are available to the assistant while revising an unconfirmed draft. */
internal interface AgentDraftSession {
    fun execute(call: AgentToolCall): AgentToolResult
    fun validateAnswer(answer: String): String?
}

internal const val ImportDraftTaskStage = """[导入工作区任务]
使用本轮提供的 READ_IMPORT_JSON 和 PATCH_IMPORT_JSON 编辑草稿；材料不清晰时可使用已提供的 READ_IMPORT_MATERIAL、VIEW_IMPORT_DETAIL 读取原文、裁切放大细节。先读取完整 JSON 及 revision，再根据用户目标分阶段编辑；每次补丁必须形成完整可用课表。成功后可以继续下一阶段，不能把成功补丁当作任务结束。
operationsJson 是 JSON 数组字符串，每项为 {"op":"replace|add|remove","path":"/courses/0/location","value":"新地点"}。路径相对于 draft；数组索引从 0 开始。revision 必须等于读取或上次成功补丁返回的版本。
可改 scheduleConfig 的 totalWeeks、periodAlignmentMode、periods 及每节 index/startTime/endTime；可改课程 name、teacher、location、weekday、periods、weeks、weekParity、note、customStartTime、customEndTime、customColorArgb。新增课程用 add /courses/-，删除用 remove /courses/索引；只改需要的字段，不整体覆盖课程列表。课程真实起止时间必须同时提供或同时置 null。
拆分周次可用 {"op":"copy","from":"/courses/0","path":"/courses/-"} 复制已有课程，再在同一批补丁里调整原行和新行的 weeks、目标字段；本地会保留真实来源铃声并分配新 ID。
_courseId、customPeriodTimes、originalPeriodTimes 是只读来源数据，不能生成或伪造逐节铃声。未涉及的课程、周次和字段原样保留。仅本周修改需拆分保留其他周；全局作息变化不能冒充仅本周。
本地报错表示整批未应用；依据错误修正，必要时重新读取新 JSON，不要求用户修 JSON。所有阶段只是待确认草稿，不能宣称已保存、写入数据库或修改应用设置。最终用简短正文说明实际完成的阶段和仍缺少的信息，不输出内部协议。"""

internal fun agentImportToolDefinitions(strict: Boolean): JsonArray = buildJsonArray {
    listOf(AgentToolName.READ_IMPORT_JSON, AgentToolName.PATCH_IMPORT_JSON).forEach { name ->
        add(buildJsonObject {
            put("type", "function")
            put("function", buildJsonObject {
                put("name", name.name)
                put("description", if (name == AgentToolName.READ_IMPORT_JSON) "读取当前完整导入 JSON 和版本号，供精确编辑。"
                    else "原子应用 JSON 补丁并本地校验整个草稿。成功后发布可选的完整阶段，继续后续编辑；不会保存到数据库。")
                put("parameters", buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject {
                        if (name == AgentToolName.PATCH_IMPORT_JSON) {
                            put("revision", buildJsonObject { put("type", "integer"); put("description", "读取或上次成功编辑返回的 revision") })
                            put("operationsJson", buildJsonObject { put("type", "string"); put("description", "完整 JSON Patch 数组字符串，支持 add/replace/remove，拆分课程可 copy 已有行") })
                            put("summary", buildJsonObject { put("type", "string"); put("description", "该阶段完成的具体改动，简短说明") })
                        }
                    })
                    put("required", buildJsonArray {
                        if (name == AgentToolName.PATCH_IMPORT_JSON) listOf("revision", "operationsJson", "summary").forEach { add(JsonPrimitive(it)) }
                    })
                    put("additionalProperties", false)
                })
                if (strict) put("strict", true)
            })
        })
    }
}
