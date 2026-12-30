package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.domain.agent.agentActionsHaveOverlappingCourseScopes
import com.xiaomanjun.sleepdownschedule.domain.agent.agentPeriodFragment
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.domain.schedule.parityMatches
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentActionScope
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType

/** Check every action against the same source snapshot and the proposed destination timetable. */
internal fun validateAgentActionPlan(
    drafts: List<AgentActionDraft>,
    facts: DayAgentFacts,
    errors: MutableList<AgentValidationError>
): List<AgentValidatedAction> {
    if (drafts.isEmpty()) {
        if (errors.isEmpty()) errors += AgentValidationError(null, "actionsJson", "计划不能为空，且每个动作都必须通过校验")
        return emptyList()
    }
    val validator = ActionValidator(drafts, facts)
    val actions = drafts.mapIndexedNotNull { index, draft ->
        validator.validate(draft) { field, message ->
            errors += AgentValidationError(index, field, message)
        }
    }
    if (agentActionsHaveOverlappingCourseScopes(actions)) {
        errors += AgentValidationError(null, "scope", "同一课程的原周次×节次重复修改；请合并重叠动作，保留其余动作")
    }
    AgentSettingRegistry.conflictingGroup(actions.mapNotNull { it.settingKey })?.let {
        errors += AgentValidationError(null, "settingKey", "设置重复或互相覆盖：$it；同组只保留一个键")
    }
    if (actions.count { it.type == AgentValidatedActionType.SET_ADJUSTMENTS } > 1 ||
        actions.count { it.type == AgentValidatedActionType.SET_PERIOD_SETTINGS } > 1) {
        errors += AgentValidationError(null, "type", "同一计划只能有一份完整调休表和一份节次设置")
    }
    return if (errors.isEmpty()) actions else emptyList()
}

private class ActionValidator(drafts: List<AgentActionDraft>, private val facts: DayAgentFacts) {
    private val plannedTotalWeeks = drafts.singleOrNull { it.type == AgentActionType.SET_SETTING && it.settingKey.equals("TOTAL_WEEKS", true) }
        ?.settingValue?.toIntOrNull()?.takeIf { it in 1..60 } ?: facts.totalWeeks
    private val destinationFacts = facts.copy(totalWeeks = plannedTotalWeeks)
    private val knownCourses = (facts.week.map { it.course } + facts.semesterCourses)
        .map { it.originalArrangement() }
        .distinctBy { it.id }
        .associateBy { it.id }
    private val requestedCount = drafts.singleOrNull { it.type == AgentActionType.SET_PERIOD_SETTINGS }
        ?.periodSettings?.let { patch ->
            listOf(patch.morningPeriodCount, patch.noonPeriodCount, patch.afternoonPeriodCount, patch.eveningPeriodCount)
                .takeIf { counts -> counts.all { it != null } }?.sumOf { it!! }
        }
    private val validPeriods = requestedCount?.takeIf { it in 1..30 }?.let { (1..it).toHashSet() }
        ?: facts.periodDefinitions.mapTo(hashSetOf()) { it.periodIndex }

    fun validate(rawDraft: AgentActionDraft, onError: (String, String) -> Unit): AgentValidatedAction? {
        fun reject(field: String, message: String): Nothing? {
            onError(field, message)
            return null
        }
        val draft = if (rawDraft.clearFields != null) rawDraft.copy(
            course = (rawDraft.course ?: AgentCoursePatch()).let {
                it.copy(clearFields = (it.clearFields.orEmpty() + rawDraft.clearFields).distinct())
            }
        ) else rawDraft
        val selectedWeeks = draft.sourceWeeks?.distinct()?.sorted().orEmpty()
        if (draft.scope == AgentActionScope.SELECTED_WEEKS &&
            (selectedWeeks.isEmpty() || selectedWeeks.any { it !in 1..maxOf(facts.totalWeeks, plannedTotalWeeks) }))
            return reject("sourceWeeks", "SELECTED_WEEKS 必须提供非空原周次，范围为 1..${maxOf(facts.totalWeeks, plannedTotalWeeks)}")
        if (draft.scope != AgentActionScope.SELECTED_WEEKS && selectedWeeks.isNotEmpty())
            return reject("scope", "提供 sourceWeeks 时 scope 必须是 SELECTED_WEEKS")
        val original = knownCourses[draft.courseId]
        val selectedPeriods = draft.sourcePeriods?.distinct()?.sorted().orEmpty()
        if (draft.sourcePeriods != null && (selectedPeriods.isEmpty() ||
                draft.type !in setOf(AgentActionType.UPDATE_COURSE, AgentActionType.DELETE_COURSE) ||
                original == null || selectedPeriods.any { it !in original.periods }))
            return reject("sourcePeriods", "仅 UPDATE/DELETE 支持非空 sourcePeriods；必须属于原课程节次 ${original?.periods.orEmpty()}")
        val selectedOriginal = if (original != null && selectedPeriods.isNotEmpty()) {
            try { original.agentPeriodFragment(selectedPeriods) } catch (error: IllegalArgumentException) {
                return reject("sourcePeriods", error.message ?: "无法拆分原课程时间")
            }
        } else original
        if (draft.course?.clearFields?.any { field ->
            AgentClearableCourseField.entries.none { it.wireName.equals(field.trim(), ignoreCase = true) }
        } == true) return reject("clearFields", "只支持 teacher、location、note、customTime")
        if (draft.scope == AgentActionScope.CURRENT_WEEK && draft.course?.weeks != null &&
            draft.course.weeks.distinct() != listOf(currentCourseActionWeek(facts, original, draft.course.weekday)))
            return reject("course.weeks", "CURRENT_WEEK 不能指定其他目标周；跨周移动请使用 SELECTED_WEEKS 和真实 sourceWeeks")
        if (draft.type in setOf(AgentActionType.UPDATE_COURSE, AgentActionType.REPLACE_COURSE, AgentActionType.DELETE_COURSE) &&
            draft.scope != AgentActionScope.ALL_WEEKS) {
            val source = if (draft.scope == AgentActionScope.SELECTED_WEEKS) selectedWeeks
                else listOf(currentCourseActionWeek(facts, original))
            if (original == null || source.any { it !in original.weeks || !parityMatches(original.weekParity, it) })
                return reject("sourceWeeks", "原周次没有这门课，或 courseId 不存在；原记录周次=${original?.weeks.orEmpty()}，单双周=${original?.weekParity}")
        }
        fun scopedEdited(edited: CourseEntity): CourseEntity = when (draft.scope) {
            AgentActionScope.SELECTED_WEEKS -> edited.copy(
                weeks = draft.course?.weeks?.distinct()?.sorted() ?: selectedWeeks,
                weekParity = if (draft.course?.weekParity == null) WeekParity.ALL else edited.weekParity
            )
            AgentActionScope.CURRENT_WEEK -> edited.copy(weeks = listOf(currentCourseActionWeek(facts, original, draft.course?.weekday)))
            AgentActionScope.ALL_WEEKS -> edited
        }
        val action = when (draft.type) {
            AgentActionType.ADD_COURSE -> validateAgentCoursePatch(
                patch = draft.course,
                base = null,
                facts = destinationFacts,
                validPeriods = validPeriods,
                scope = draft.scope,
                targetWeek = currentCourseActionWeek(facts, null, draft.course?.weekday)
            )?.let { course ->
                AgentValidatedAction(
                    AgentValidatedActionType.ADD,
                    edited = scopedEdited(course).copy(id = 0, scheduleId = facts.scheduleId),
                    sourceWeeks = selectedWeeks,
                    scope = draft.scope,
                    targetWeek = currentCourseActionWeek(facts, null, draft.course?.weekday),
                    summary = draft.summary.ifBlank { "添加 ${course.name}" }
                )
            }
            AgentActionType.UPDATE_COURSE -> original?.let {
                val targetWeek = currentCourseActionWeek(facts, original)
                validateAgentCoursePatch(draft.course, selectedOriginal, destinationFacts, validPeriods, draft.scope, targetWeek)?.let { edited ->
                    AgentValidatedAction(
                        AgentValidatedActionType.UPDATE,
                        original = original,
                        sourcePeriods = selectedPeriods,
                        edited = scopedEdited(edited).copy(id = original.id, scheduleId = facts.scheduleId),
                        sourceWeeks = selectedWeeks,
                        scope = draft.scope,
                        targetWeek = targetWeek,
                        summary = draft.summary.ifBlank { "修改 ${original.name}" }
                    )
                }
            }
            AgentActionType.REPLACE_COURSE -> original?.let {
                val targetWeek = currentCourseActionWeek(facts, original)
                validateAgentCourseReplacement(draft.course, original, destinationFacts, validPeriods, targetWeek)?.let { edited ->
                    AgentValidatedAction(
                        AgentValidatedActionType.REPLACE,
                        original = original,
                        edited = scopedEdited(edited).copy(id = original.id, scheduleId = facts.scheduleId),
                        sourceWeeks = selectedWeeks,
                        scope = draft.scope,
                        targetWeek = targetWeek,
                        summary = draft.summary.ifBlank { "整体替换 ${original.name}" }
                    )
                }
            }
            AgentActionType.DELETE_COURSE -> original?.let {
                AgentValidatedAction(
                    AgentValidatedActionType.DELETE,
                    original = original,
                    sourcePeriods = selectedPeriods,
                    scope = draft.scope,
                    sourceWeeks = selectedWeeks,
                    targetWeek = currentCourseActionWeek(facts, original),
                    summary = draft.summary.ifBlank { "删除 ${original.name}" }
                )
            }
            AgentActionType.OPEN_SETTINGS -> normalizeAgentSettingsPage(draft.settingsPage)?.let { page ->
                AgentValidatedAction(
                    AgentValidatedActionType.OPEN_SETTINGS,
                    settingsPage = page,
                    targetWeek = facts.currentWeek,
                    summary = draft.summary.ifBlank { "打开相关设置" }
                )
            }
            AgentActionType.OPEN_IMPORT -> AgentValidatedAction(
                AgentValidatedActionType.OPEN_IMPORT,
                importText = draft.importText?.takeIf { it.isNotBlank() && it.length <= 40_000 },
                targetWeek = facts.currentWeek,
                summary = draft.summary.ifBlank { "打开 AI 导入课表" }
            )
            AgentActionType.SET_SETTING -> normalizeAgentSetting(draft.settingKey, draft.settingValue, facts)?.let { (key, value) ->
                AgentValidatedAction(
                    AgentValidatedActionType.SET_SETTING,
                    settingKey = key,
                    settingValue = value,
                    targetWeek = facts.currentWeek,
                    summary = draft.summary.ifBlank { "修改应用设置" }
                )
            }
            AgentActionType.SET_PERIOD_SETTINGS ->
                validateAgentPeriodSettings(draft.periodSettings, facts)?.let { patch ->
                    AgentValidatedAction(
                        type = AgentValidatedActionType.SET_PERIOD_SETTINGS,
                        periodSettings = patch,
                        targetWeek = facts.currentWeek,
                        summary = draft.summary.ifBlank { "修改当前课表的节次设置" }
                    )
                }
            AgentActionType.SET_ADJUSTMENTS -> validateAgentAdjustments(draft.adjustments)?.let { list ->
                AgentValidatedAction(
                    type = AgentValidatedActionType.SET_ADJUSTMENTS,
                    adjustments = list,
                    expectedAdjustmentsBefore = facts.scheduleAdjustments.sortedBy { it.date },
                    targetWeek = facts.currentWeek,
                    summary = draft.summary.ifBlank { "更新调休安排" }
                )
            }
            AgentActionType.CREATE_SCHEDULE -> draft.name?.trim()?.takeIf { it.isNotBlank() }?.let { name ->
                AgentValidatedAction(
                    type = AgentValidatedActionType.CREATE_SCHEDULE,
                    scheduleName = name.take(30),
                    targetWeek = facts.currentWeek,
                    summary = draft.summary.ifBlank { "新建课表 $name" }
                )
            }
            AgentActionType.ACTIVATE_SCHEDULE -> facts.schedules
                .firstOrNull { it.id == draft.scheduleId }
                ?.let { target ->
                    AgentValidatedAction(
                        type = AgentValidatedActionType.ACTIVATE_SCHEDULE,
                        scheduleId = target.id,
                        targetWeek = facts.currentWeek,
                        summary = draft.summary.ifBlank { "切换到课表 ${target.name}" }
                    )
                }
            AgentActionType.DELETE_SCHEDULE -> facts.schedules
                .firstOrNull { it.id == draft.scheduleId }
                ?.let { target ->
                    AgentValidatedAction(
                        type = AgentValidatedActionType.DELETE_SCHEDULE,
                        scheduleId = target.id,
                        targetWeek = facts.currentWeek,
                        summary = draft.summary.ifBlank { "删除课表 ${target.name}" }
                    )
                }
        } ?: return reject(draft.type.name, invalidReason(draft))
        action.edited?.let { course ->
            if (course.weeks.any { it !in 1..plannedTotalWeeks } ||
                course.weeks.none { parityMatches(course.weekParity, it) }) {
                return reject("course.weeks", "目标周次超出 1..$plannedTotalWeeks，或与单双周规则没有交集")
            }
        }
        return action.copy(sourceScheduleId = facts.scheduleId)
    }

    private fun invalidReason(draft: AgentActionDraft): String = when (draft.type) {
        AgentActionType.ADD_COURSE, AgentActionType.UPDATE_COURSE, AgentActionType.REPLACE_COURSE ->
            "课程字段无效：核对真实 courseId、非空名称、星期 1..7、节次 $validPeriods、周次 1..$plannedTotalWeeks；自定义起止时间须成对且结束晚于开始。UPDATE 必须给 course 补丁，REPLACE 必须给完整名称/星期/节次/周次。"
        AgentActionType.DELETE_COURSE -> "courseId 不属于当前课表，请通过 SEARCH_COURSES 读取真实 ID"
        AgentActionType.SET_SETTING -> "设置键或值无效：${draft.settingKey}；请按 GET_SETTINGS 的类型与范围修正"
        AgentActionType.SET_PERIOD_SETTINGS -> "节次设置无效；四时段数量须同时给出，显式 periods 须覆盖全部节次，时间范围须合法。请核对 GET_PERIODS 和 PERIODS 说明"
        AgentActionType.SET_ADJUSTMENTS -> "调休表无效；date/sourceDate 必须为合法日期、日期不能相同或重复，label 不超过80字符；请保留未修改条目"
        AgentActionType.OPEN_SETTINGS -> "settingsPage 无效，请读取 NAVIGATION 说明中的页面名"
        AgentActionType.CREATE_SCHEDULE -> "name 必须是非空课表名"
        else -> "scheduleId 不存在，请用 GET_SCHEDULES 核对真实 ID"
    }
}
