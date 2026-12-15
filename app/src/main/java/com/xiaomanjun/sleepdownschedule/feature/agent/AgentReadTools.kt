package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.*

internal fun executeAgentReadTools(
    calls: List<AgentToolCall>,
    facts: DayAgentFacts
): List<AgentToolResult> {
    /*
     * Every tool must read the same schedule-scoped fact snapshot. Upstream UI transitions may
     * briefly retain slots from the previous pager, so enforce the boundary here rather than
     * trusting any caller. This also makes tool results mutually consistent by construction.
     */
    val scopedSemesterCourses = (
        facts.semesterCourses.asSequence() +
            facts.week.asSequence().map { it.course } +
            facts.today.asSequence().map { it.course } +
            facts.tomorrow.asSequence().map { it.course }
        )
        .filter { it.scheduleId == facts.scheduleId }
        .distinctBy { it.id }
        .toList()
    val courseIds = scopedSemesterCourses.mapTo(hashSetOf()) { it.id }
    val scopedFacts = facts.copy(
        today = facts.today.filter {
            it.course.scheduleId == facts.scheduleId && it.course.id in courseIds
        },
        tomorrow = facts.tomorrow.filter {
            it.course.scheduleId == facts.scheduleId && it.course.id in courseIds
        },
        week = facts.week.filter {
            it.course.scheduleId == facts.scheduleId && it.course.id in courseIds
        },
        periodDefinitions = facts.periodDefinitions.filter { it.scheduleId == facts.scheduleId },
        semesterCourses = scopedSemesterCourses
    )
    return calls.map { call ->
        call.validationError?.let {
            return@map AgentToolResult(call.id, call.name, false, it)
        }
        if (call.name == AgentToolName.PROPOSE_ACTIONS) return@map prepareAgentActions(call, scopedFacts)
        val content = try {
            when (call.name) {
                AgentToolName.READ_IMPORT_JSON, AgentToolName.PATCH_IMPORT_JSON,
                AgentToolName.READ_IMPORT_MATERIAL, AgentToolName.VIEW_IMPORT_DETAIL,
                AgentToolName.TASK_WORKSPACE, AgentToolName.EDU_WORKSPACE ->
                    throw IllegalArgumentException("此工具仅在导入草稿工作区可用")
                AgentToolName.GET_ACTION_GUIDE -> agentActionGuide(call.arguments["area"].orEmpty())
                AgentToolName.PROPOSE_ACTIONS -> error("Handled above")
                AgentToolName.UNKNOWN -> throw IllegalArgumentException("未知工具；请使用本轮 tools 中的函数，修改通过 PROPOSE_ACTIONS 提交预览")
                AgentToolName.GET_CURRENT_OVERVIEW -> agentOverviewResult(scopedFacts)
                AgentToolName.SEARCH_COURSES -> agentCourseSearchResult(call.arguments, scopedFacts)
                AgentToolName.GET_WEEK_SCHEDULE -> agentWeekResult(scopedFacts)
                AgentToolName.GET_SEMESTER_SCHEDULE -> agentSemesterResult(scopedFacts)
                AgentToolName.GET_PERIODS -> agentPeriodResult(scopedFacts)
                AgentToolName.GET_SETTINGS -> AgentSettingRegistry.promptCatalog(currentValues = scopedFacts.settingSnapshot)
                AgentToolName.GET_SCHEDULE_ADJUSTMENTS -> agentAdjustmentsResult(scopedFacts)
                AgentToolName.GET_SCHEDULES -> agentSchedulesResult(scopedFacts)
                AgentToolName.UPDATE_MEMORY -> "记忆更新只能由助手会话层处理"
            }
        } catch (error: IllegalArgumentException) {
            return@map AgentToolResult(call.id, call.name, false, "读取失败：${error.message}；请修正查询条件后重试。")
        }
        AgentToolResult(
            callId = call.id,
            name = call.name,
            success = true,
            content = "读取成功；当前课表ID=${scopedFacts.scheduleId}；事实版本=${scopedFacts.sourceHash}\n$content"
        )
    }
}

private fun agentOverviewResult(facts: DayAgentFacts): String = buildString {
    val weekday = weekdayLabel(facts.date.dayOfWeek.toChineseWeekday())
    appendLine("日期=${facts.date} 星期$weekday；当前时间=${facts.now.toLocalTime()}")
    if (facts.todayIsAdjusted) appendLine(
        facts.currentTeachingDate?.let { "今日调休：补原 $it 第 ${facts.currentTeachingWeek} 周的课程；调整今日课程使用原课程日期和教学周。" }
            ?: "今日调休：停课。"
    )
    val teachingWeek = if (facts.termState in setOf(ScheduleTermState.MANUAL, ScheduleTermState.ACTIVE)) {
        facts.currentWeek.toString()
    } else {
        "无"
    }
    appendLine("课表ID=${facts.scheduleId}；学期状态=${facts.termState.name}（${facts.termStatus}）；" +
        "当前有效教学周=$teachingWeek；总周数=${facts.totalWeeks}")
    appendLine("天气=${facts.weather?.summary ?: "不可用"}")
    appendLine(
        "今日=" + facts.today.joinToString("；") {
            agentDayCourseLine(it)
        }.ifBlank { "无课" }
    )
    appendLine(
        "明日=" + facts.tomorrow.joinToString("；") {
            agentDayCourseLine(it)
        }.ifBlank { "无课" }
    )
}

private fun agentDayCourseLine(item: AgentCourseSlot): String =
    "${item.date} ${item.start}-${item.end} ${agentCourseLine(item.course)}" +
        "；teachingWeek=${item.teachingWeek}；originalDate=${item.originalDate ?: item.date}"

private fun agentCourseSearchResult(arguments: Map<String, String>, facts: DayAgentFacts): String {
    require(arguments.keys.all { it in AgentCourseSearchFields }) { "存在不支持的课程筛选字段" }
    val filters = arguments.mapValues { it.value.trim() }.filterValues(String::isNotEmpty)
    require(filters.isNotEmpty()) { "至少提供一个课程筛选条件" }
    fun positiveNumber(key: String, maximum: Long = Long.MAX_VALUE): Long? = filters[key]?.let { raw ->
        requireNotNull(raw.toLongOrNull()?.takeIf { it in 1..maximum }) { "$key 必须是 1 至 $maximum 之间的整数" }
    }
    val id = positiveNumber("courseId")
    val weekday = positiveNumber("weekday", 7)?.toInt()
    val period = positiveNumber("period", Int.MAX_VALUE.toLong())?.toInt()
    val week = positiveNumber("week", facts.totalWeeks.toLong())?.toInt()
    val unique = facts.semesterCourses.distinctBy { it.id }
    val needle = filters["query"].orEmpty()
    /*
     * Match in both directions: the model may pass either a fragment of the course name
     * ("数学" → "高等数学") or a whole user sentence that embeds the full name. One-directional
     * query.contains(name) silently failed the first, far more common case.
     */
    fun fieldMatches(field: String?): Boolean {
        val value = field?.takeIf(String::isNotBlank) ?: return false
        return value.contains(needle, ignoreCase = true) ||
            needle.contains(value, ignoreCase = true)
    }
    fun exact(key: String, value: String?): Boolean = filters[key]?.let { it.equals(value?.trim(), ignoreCase = true) } ?: true
    val matched = unique.filter { course ->
        (needle.isEmpty() || fieldMatches(course.name) || fieldMatches(course.teacher) || fieldMatches(course.location)) &&
            (id == null || course.id == id) && exact("name", course.name) &&
            exact("teacher", course.teacher) && exact("location", course.location) &&
            (weekday == null || course.weekday == weekday) &&
            (period == null || period in course.periods) &&
            (week == null || week in course.weeks && parityMatches(course.weekParity, week))
    }
    if (matched.isEmpty()) return "没有匹配课程"
    return buildString {
        append(matched.take(24).joinToString("\n", transform = ::agentCourseLine))
        if (matched.size > 24) {
            append("\n匹配共 ${matched.size} 条，仅展示前 24 条；批量处理前请读取 GET_SEMESTER_SCHEDULE 的完整记录后筛选，不能把当前结果当作全部目标。")
        }
    }
}

private fun agentWeekResult(facts: DayAgentFacts): String = buildString {
    appendLine("学期状态=${facts.termState.name}（${facts.termStatus}）")
    if (facts.termState !in setOf(ScheduleTermState.MANUAL, ScheduleTermState.ACTIVE)) {
        append("当前没有有效教学周")
    } else {
        append(
            facts.week.joinToString("\n") { item ->
                agentDayCourseLine(item) +
                    if (item.originalDate != null) "（调休：原 ${item.originalDate} 第 ${item.teachingWeek} 周）" else ""
            }.ifBlank { "本周无课" }
        )
    }
}

private fun agentSemesterResult(facts: DayAgentFacts): String = buildString {
    appendLine("学期状态=${facts.termState.name}（${facts.termStatus}）")
    appendLine("课程行=id|名称|星期|节次|周次；可选字段 p=单双周（默认 ALL）、l=地点、t=教师、n=备注（省略表示无备注）、x=自定义时间、c=自定义颜色（#AARRGGBB，省略表示默认）")
    append(
        facts.semesterCourses.distinctBy { it.id }
            .joinToString("\n", transform = ::agentCompactCourseLine)
            .ifBlank { "本学期无课程" }
    )
}

private fun agentPeriodResult(facts: DayAgentFacts): String =
    buildString {
        appendLine(
            "节次拓扑：上午=${facts.settingSnapshot["MORNING_PERIOD_COUNT"] ?: "UNKNOWN"}；" +
                "中午=${facts.settingSnapshot["NOON_PERIOD_COUNT"] ?: "UNKNOWN"}；" +
                "下午=${facts.settingSnapshot["AFTERNOON_PERIOD_COUNT"] ?: "UNKNOWN"}；" +
                "晚上=${facts.settingSnapshot["EVENING_PERIOD_COUNT"] ?: "UNKNOWN"}"
        )
        appendLine("当前生效的物化节次：")
        appendLine(
            facts.periodDefinitions.sortedBy { it.periodIndex }
                .joinToString("；") { "第${it.periodIndex}节 ${it.startTime}-${it.endTime}" }
                .ifBlank { "没有节次定义" }
        )
        if (facts.periodSchemes.isEmpty()) {
            appendLine("作息方案：数据库暂未返回方案")
        } else {
            appendLine("全部作息方案：")
            facts.periodSchemes.forEach { scheme ->
                appendLine(
                    "- ID=${scheme.id}；名称=${scheme.name}；当前=${scheme.isActive}；" +
                        "模式=${scheme.mode}；单节=${scheme.classDurationMinutes}分钟；" +
                        "普通课间=${scheme.breakDurationMinutes}分钟；" +
                        "时段起点=上午${scheme.morningStartTime}/中午${scheme.noonStartTime}/" +
                        "下午${scheme.afternoonStartTime}/晚上${scheme.eveningStartTime}；" +
                        "特殊课间=${scheme.specialBreaks.ifEmpty { mapOf<Int, Int>() }}；" +
                        "手动覆盖=${scheme.overriddenPeriods.sorted()}"
                )
                appendLine(
                    "  时间线=" + scheme.times.joinToString("；") {
                        "第${it.periodIndex}节 ${it.startTime}-${it.endTime}"
                    }
                )
            }
        }
    }.trim()

/** 调休表：date（调休/放假日），sourceDate（补课来源日，可为空），label。 */
private fun agentAdjustmentsResult(facts: DayAgentFacts): String = buildString {
    appendLine("当前课表已保存的调休安排。直接向用户说明停课日期、补课日期及原课程日期，无需导航：")
    if (facts.scheduleAdjustments.isEmpty()) {
        append("当前课表没有保存调休安排；这不代表学校或法定日历没有调休，不能编造日期。")
    } else {
        facts.scheduleAdjustments.forEach { adjustment ->
            appendLine(
                "- ${if (adjustment.sourceDate == null) "停课" else "补课"} date=${adjustment.date}" +
                    adjustment.sourceDate?.let { "；sourceDate=$it（上该日课程）" }.orEmpty() +
                    "；label=${adjustment.label.ifBlank { "（无说明）" }}"
            )
        }
    }
}

/** 全部课表；isActive 表示当前正在使用的课表。 */
private fun agentSchedulesResult(facts: DayAgentFacts): String = buildString {
    if (facts.schedules.isEmpty()) {
        append("课表ID=${facts.scheduleId}（名称未提供）")
    } else {
        facts.schedules.forEach { schedule ->
            appendLine(
                "- id=${schedule.id}；名称=${schedule.name}；当前使用=${schedule.isActive}"
            )
        }
        trimEnd()
    }
}

private fun agentCourseLine(course: CourseEntity): String =
    "ID=${course.id} ${course.name}；星期=${course.weekday}；节次=${course.periods.joinToString(",")}" +
        "；周次=${course.weeks.joinToString(",")}；单双周=${course.weekParity}" +
        "；地点=${course.location ?: "待确认"}；教师=${course.teacher ?: "待确认"}；备注=${course.note.orEmpty().toAgentCompactField()}" +
        course.customTimeRangeOrNull()?.let { (start, end) ->
            "；自定义时间=${start}-${end}（优先于节次默认时间）"
        }.orEmpty() + course.customColorArgb?.let { "；自定义颜色=${agentColorText(it)}" }.orEmpty()

private fun agentCompactCourseLine(course: CourseEntity): String = buildList {
    add(course.id.toString())
    add(course.name.toAgentCompactField())
    add(course.weekday.toString())
    add(course.periods.toAgentRanges())
    add(course.weeks.toAgentRanges())
    if (course.weekParity != WeekParity.ALL) add("p=${course.weekParity}")
    course.location?.takeIf(String::isNotBlank)?.let { add("l=${it.toAgentCompactField()}") }
    course.teacher?.takeIf(String::isNotBlank)?.let { add("t=${it.toAgentCompactField()}") }
    course.note?.takeIf(String::isNotBlank)?.let { add("n=${it.toAgentCompactField()}") }
    course.customTimeRangeOrNull()?.let { (start, end) -> add("x=$start-$end") }
    course.customColorArgb?.let { add("c=${agentColorText(it)}") }
}.joinToString("|")

private fun agentColorText(color: Long): String = "#" + (color and 0xFFFFFFFFL).toString(16).uppercase().padStart(8, '0')

private fun String.toAgentCompactField(): String = trim()
    .replace('|', '／')
    .replace('\r', ' ')
    .replace('\n', ' ')

private fun List<Int>.toAgentRanges(): String {
    val values = distinct().sorted()
    if (values.isEmpty()) return "-"
    val ranges = mutableListOf<String>()
    var start = values.first()
    var end = start
    values.drop(1).forEach { value ->
        if (value == end + 1) {
            end = value
        } else {
            ranges += if (start == end) "$start" else "$start-$end"
            start = value
            end = value
        }
    }
    ranges += if (start == end) "$start" else "$start-$end"
    return ranges.joinToString(",")
}
