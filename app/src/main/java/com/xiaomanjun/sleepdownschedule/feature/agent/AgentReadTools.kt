package com.xiaomanjun.sleepdownschedule.feature.agent
import com.xiaomanjun.sleepdownschedule.domain.schedule.customTimeRangeOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.parityMatches
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayLabel
import com.xiaomanjun.sleepdownschedule.domain.schedule.toChineseWeekday
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleTermState
import com.xiaomanjun.sleepdownschedule.model.WeekParity

import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamAgenda
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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
                AgentToolName.GET_CAMPUS_EXAMS -> agentCampusExamsResult(scopedFacts)
                AgentToolName.GET_CAMPUS_GRADES -> agentCampusGradesResult(scopedFacts)
                AgentToolName.GET_CAMPUS_CREDITS -> agentCampusCreditsResult(scopedFacts)
                AgentToolName.UPDATE_MEMORY -> "记忆更新只能由助理会话层处理"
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
    val weekday = scheduleWeekdayLabel(facts.date.dayOfWeek.toChineseWeekday())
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
    if (facts.week.isEmpty() && facts.termState !in setOf(ScheduleTermState.MANUAL, ScheduleTermState.ACTIVE)) {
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

private val CampusUpdatedAtFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun formatCampusUpdatedAt(updatedAt: Long, zoneId: String): String {
    if (updatedAt <= 0L) return "未同步"
    return runCatching {
        val zone = runCatching { ZoneId.of(zoneId) }.getOrElse { ZoneId.systemDefault() }
        Instant.ofEpochMilli(updatedAt).atZone(zone).format(CampusUpdatedAtFormatter)
    }.getOrDefault("已同步")
}

private fun agentCampusEmptyNotice(packId: String?, label: String): String =
    if (packId.isNullOrBlank()) {
        "当前未绑定校园生活教务账号，暂无已缓存的$label。如需同步，可前往「校园生活 → 学校账号」绑定并刷新。"
    } else {
        "当前已绑定校园服务（$packId），但本地暂无已缓存的$label（可能该校未开放此项或尚未刷新）。"
    }

private fun agentCampusExamsResult(facts: DayAgentFacts): String {
    val campus = facts.campus
    if (campus.exams.isEmpty()) return agentCampusEmptyNotice(campus.packId, "考试安排")
    val agenda = CampusExamAgenda(campus.exams, facts.now)
    val pastCount = agenda.pastByTerm.values.sumOf { it.size }
    return buildString {
        appendLine(
            "校园考试缓存（更新时间=${formatCampusUpdatedAt(campus.examsUpdatedAt, facts.timeZoneId)}；" +
                "共 ${campus.exams.size} 场，待考 ${agenda.upcoming.size} 场，已结束 $pastCount 场）"
        )
        if (agenda.upcoming.isEmpty()) {
            appendLine("待考安排：暂无")
        } else {
            appendLine("待考安排：")
            agenda.upcoming.forEach { dated ->
                val e = dated.entry
                val countdown = when (val d = dated.daysLeft) {
                    null -> ""
                    0 -> "（今天）"
                    1 -> "（明天）"
                    else -> "（还有 ${d} 天）"
                }
                val dateText = e.date.ifBlank { "时间未安排" }
                val time = listOf(e.startTime, e.endTime).filter { it.isNotBlank() }.joinToString("-")
                append("- ${e.title.toAgentCompactField()} | 日期=$dateText$countdown")
                if (time.isNotBlank()) append(" | 时间=$time")
                else if (e.date.isNotBlank()) append(" | 时间=未安排")
                if (e.location.isNotBlank()) append(" | 地点=${e.location.toAgentCompactField()}")
                if (e.seat.isNotBlank()) append(" | 座位=${e.seat.toAgentCompactField()}")
                if (e.note.isNotBlank()) append(" | 备注=${e.note.toAgentCompactField()}")
                appendLine()
            }
        }
        if (agenda.pastByTerm.isNotEmpty()) {
            appendLine("往期考试（按学期）：")
            var shown = 0
            val limit = 40
            for ((term, exams) in agenda.pastByTerm) {
                if (shown >= limit) break
                appendLine("[$term]")
                for (dated in exams) {
                    if (shown >= limit) break
                    val e = dated.entry
                    val time = listOf(e.startTime, e.endTime).filter { it.isNotBlank() }.joinToString("-")
                    append("- ${e.title.toAgentCompactField()} | ${e.date}")
                    if (time.isNotBlank()) append(" $time")
                    if (e.location.isNotBlank()) append(" | ${e.location.toAgentCompactField()}")
                    appendLine()
                    shown++
                }
            }
            if (pastCount > shown) {
                appendLine("……其余 ${pastCount - shown} 场往期考试已省略")
            }
        }
    }.trim()
}

private fun agentCampusGradesResult(facts: DayAgentFacts): String {
    val campus = facts.campus
    if (campus.grades.isEmpty()) return agentCampusEmptyNotice(campus.packId, "成绩记录")
    val summary = CampusCreditsCalculator.summarize(campus.grades)
    val gpa = CampusCreditsCalculator.weightedGpa(campus.grades)
    val avg = CampusCreditsCalculator.averageScore(campus.grades)
    val terms = CampusCreditsCalculator.groupByTerm(campus.grades)
    return buildString {
        appendLine(
            "校园成绩缓存（更新时间=${formatCampusUpdatedAt(campus.gradesUpdatedAt, facts.timeZoneId)}；" +
                "共 ${summary.courseCount} 门，通过 ${summary.passedCount} 门，未通过 ${summary.failedCount} 门；" +
                "已获学分 ${CampusCreditsCalculator.formatCredit(summary.earned)} / 修读 ${CampusCreditsCalculator.formatCredit(summary.total)}；" +
                "加权绩点=${gpa?.let { String.format(Locale.US, "%.2f", it) } ?: "无"}；" +
                "加权均分=${avg?.let { String.format(Locale.US, "%.1f", it) } ?: "无"}）"
        )
        appendLine("明细格式=课程|成绩|学分|绩点|类别")
        var shown = 0
        val limit = 160
        for ((term, records) in terms) {
            if (shown >= limit) break
            appendLine("[${term.ifBlank { "未分学期" }}]")
            for (record in records) {
                if (shown >= limit) break
                val score = CampusCreditsCalculator.scoreOf(record).ifBlank { "-" }.toAgentCompactField()
                val credits = CampusCreditsCalculator.creditsOf(record)?.let(CampusCreditsCalculator::formatCredit) ?: "-"
                val itemGpa = CampusCreditsCalculator.gpaOf(record)?.let { String.format(Locale.US, "%.2f", it) } ?: "-"
                val type = record.value("type", listOf("课程类别", "课程性质", "Type"))
                    .ifBlank { record.value("category", listOf("课程归属", "类别", "Category")) }
                    .toAgentCompactField()
                appendLine(
                    listOfNotNull(
                        record.title.toAgentCompactField(),
                        score,
                        credits,
                        itemGpa,
                        type.takeIf { it.isNotBlank() }
                    ).joinToString("|")
                )
                shown++
            }
        }
        if (campus.grades.size > shown) {
            appendLine("……其余 ${campus.grades.size - shown} 门成绩已省略，上方汇总已涵盖全部 ${campus.grades.size} 门课程。")
        }
    }.trim()
}

private fun agentCampusCreditsResult(facts: DayAgentFacts): String {
    val campus = facts.campus
    val hasSync = campus.timetableUpdatedAt > 0L || campus.timetableIntervalHours > 0
    if (campus.credits.isEmpty() && campus.grades.isEmpty() && !hasSync) {
        return agentCampusEmptyNotice(campus.packId, "学分进度与课表同步信息")
    }
    val summary = CampusCreditsCalculator.summarize(campus.grades)
    val allRequirements = CampusCreditsCalculator.requirements(campus.credits, campus.grades)
    val breakdown = CampusCreditsCalculator.breakdownByType(campus.grades)
    return buildString {
        appendLine(
            "校园学分缓存（学分要求更新时间=${formatCampusUpdatedAt(campus.creditsUpdatedAt, facts.timeZoneId)}；" +
                "成绩更新时间=${formatCampusUpdatedAt(campus.gradesUpdatedAt, facts.timeZoneId)}）"
        )
        if (campus.grades.isNotEmpty()) {
            appendLine(
                "已获总学分=${CampusCreditsCalculator.formatCredit(summary.earned)} / 修读=${CampusCreditsCalculator.formatCredit(summary.total)}" +
                    "（共 ${summary.courseCount} 门，通过 ${summary.passedCount} 门，未通过 ${summary.failedCount} 门）"
            )
        }
        if (allRequirements.isNotEmpty()) {
            appendLine("学分要求进度：")
            allRequirements.groupBy { it.group }.forEach { (group, items) ->
                appendLine("[$group]")
                items.forEach { req ->
                    appendLine(
                        "- ${req.title.toAgentCompactField()}：已修 ${CampusCreditsCalculator.formatCredit(req.earned)} / " +
                            "要求 ${CampusCreditsCalculator.formatCredit(req.required)} 学分" +
                            if (req.remaining > 0.0) "（还差 ${CampusCreditsCalculator.formatCredit(req.remaining)}）" else "（已达标）"
                    )
                }
            }
        } else if (campus.credits.isEmpty()) {
            appendLine("学分要求：当前学校未提供结构化毕业学分要求，仅可参考下方按课程类别汇总。")
        }
        if (breakdown.isNotEmpty()) {
            appendLine("按课程类别汇总：")
            breakdown.forEach { cat ->
                appendLine(
                    "- ${cat.label.toAgentCompactField()}：已获 ${CampusCreditsCalculator.formatCredit(cat.earned)} / " +
                        "修读 ${CampusCreditsCalculator.formatCredit(cat.total)} 学分（${cat.courseCount} 门）"
                )
            }
        }
        appendLine(
            "课表自动更新状态：频率=${if (campus.timetableIntervalHours > 0) "每 ${campus.timetableIntervalHours} 小时" else "关闭"}" +
                (campus.timetableTargetScheduleId?.let { "；目标课表ID=$it" }.orEmpty()) +
                "；最近成功同步=${formatCampusUpdatedAt(campus.timetableUpdatedAt, facts.timeZoneId)}" +
                if (campus.timetableUpdatedAt > 0L) {
                    "（总计 ${campus.timetableLastTotal} 门，新增 ${campus.timetableLastAdded}，变化 ${campus.timetableLastChanged}，移除 ${campus.timetableLastRemoved}）"
                } else ""
        )
    }.trim()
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
