package com.xiaomanjun.sleepdownschedule.data.repository

import androidx.room.withTransaction
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanRejectedException
import com.xiaomanjun.sleepdownschedule.domain.agent.prepareAgentCoursePlan
import com.xiaomanjun.sleepdownschedule.domain.agent.verifyAgentPlan
import com.xiaomanjun.sleepdownschedule.domain.schedule.conflictsWith
import com.xiaomanjun.sleepdownschedule.domain.schedule.SchedulePeriodSchemesDraft
import com.xiaomanjun.sleepdownschedule.domain.schedule.customTimeRangeOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.followsTeachingCalendar
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.GlobalSettingsPatch
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction

/** Verify the resulting course rows before committing any part of an assistant plan. */
internal class AgentPlanTransactions(
    private val database: AppDatabase,
    private val queries: ScheduleQueries,
    private val schemeEdits: PeriodSchemeTransactions,
    private val courseEdits: CourseTransactions,
    private val profiles: ScheduleProfileTransactions,
    private val settings: ScheduleSettingsTransactions,
) {
    private val courseDao = database.courseDao()
    private val configDao = database.configDao()

    suspend fun commitAgentSettingPlan(
        before: AppState,
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        schemes: SchedulePeriodSchemesDraft?,
        name: String?,
        courseActions: List<AgentValidatedAction>,
        expectedAdjustmentsBefore: List<com.xiaomanjun.sleepdownschedule.model.ScheduleAdjustment>? = null,
    ): Pair<AgentPlanExecutionResult, AppState> = database.withTransaction {
        val current = queries.snapshot()
        require(config.id == before.config.id) { "计划与原课表不匹配" }
        if (expectedAdjustmentsBefore != null) {
            val liveAdjustments = com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(
                current.config.scheduleAdjustmentsJson
            ).sortedBy { it.date }
            require(liveAdjustments == expectedAdjustmentsBefore.sortedBy { it.date }) {
                "调休安排在预览后已发生变化，请重新生成预览后再确认"
            }
        }
        require(current.matchesPlanSource(before, checkName = name != null)) {
            "课表在确认期间发生变化，请重新生成计划"
        }
        // The explicit plan owns course migrations. Temporarily detach its rows inside this same
        // transaction so detail COW cannot remap them a second time or reject a planned deletion.
        // Any later plan failure rolls the complete transaction back, including the public copy.
        if (courseActions.isNotEmpty()) courseDao.deleteBySchedule(config.id)
        schemes?.let { schemeEdits.saveScheduleDetail(config, it) }
            ?: schemeEdits.saveConfigForSchedule(config.id, config, periods)
        if (courseActions.isNotEmpty()) courseDao.insertCourses(current.courses.map { it.originalArrangement() })
        name?.let { profiles.renameSchedule(config.id, it) }
        val result = if (courseActions.isEmpty()) AgentPlanExecutionResult(true, null, true, "设置已保存")
            else executeAgentPlan(AgentPlan(courseActions)).also { check(it.success && it.verified) { it.message } }
        val globalChanges = GlobalSettingsPatch.diffGlobal(before.config, config)
        if (!globalChanges.isEmpty) settings.saveGlobalSettingsPatch(globalChanges)
        val stored = queries.snapshot()
        val oldById = before.courses.associateBy { it.id }
        val indexes = stored.periods.map { it.periodIndex }.toSet()
        val previousIndexes = before.periods.map { it.periodIndex }.toSet()
        require(stored.courses.all { course ->
            val source = course.originalArrangement()
            val previous = oldById[course.id]?.originalArrangement()
            // A previously hidden lesson may remain hidden. Never introduce a new missing bell.
            (source.periods.isNotEmpty() || source.customTimeRangeOrNull() != null) &&
                source.periods.all { index ->
                    index in indexes || (index !in previousIndexes && previous?.periods?.contains(index) == true)
                } && course.weeks.all { week ->
                    week > 0 && (!course.followsTeachingCalendar || week <= stored.config.totalWeeks)
                }
        }) { "新设置会使课程周次或节次越界，请在同一计划中调整受影响课程" }
        val retained = stored.courses.filter { it.id in oldById }
        require(retained.indices.none { i -> (i+1 until retained.size).any { j ->
            retained[i].weeks.any { week -> retained[i].conflictsWith(retained[j],week,stored.periods) &&
                !oldById.getValue(retained[i].id).conflictsWith(oldById.getValue(retained[j].id),week,before.periods) }
        } }) { "新设置产生时间冲突，请在同一计划中调整课程" }
        result to stored
    }

    suspend fun restoreAgentSettingPlan(
        expected: AppState, before: AppState, schemes: SchedulePeriodSchemesDraft, name: String?
    ) = database.withTransaction {
        val current = queries.snapshot()
        require(before.config.id == expected.config.id) { "撤销记录与目标课表不匹配" }
        require(current.matchesPlanSource(expected, checkName = name != null)) {
            "课表已有后续修改，无法覆盖撤销"
        }
        // Undo re-selects the previous public identity; it never rewrites that shared record.
        courseDao.deleteBySchedule(before.config.id)
        schemeEdits.saveScheduleDetail(before.config, schemes.copy(topologyOperations = emptyList(),
            originalActiveSchemeId = current.config.activePeriodSchemeId))
        val globalChanges = GlobalSettingsPatch.diffGlobal(expected.config, before.config)
        if (!globalChanges.isEmpty) settings.saveGlobalSettingsPatch(globalChanges)
        courseDao.insertCourses(before.courses.map { it.originalArrangement() })
        name?.let { profiles.renameSchedule(before.config.id, it) }
    }

    suspend fun executeAgentPlan(plan: AgentPlan): AgentPlanExecutionResult {
        return runCatching {
            database.withTransaction {
                val scheduleId = queries.activeScheduleId()
                val before = courseDao.getCourses(scheduleId)
                val config = configDao.getConfig(scheduleId) ?: error("课表配置不存在")
                val periodDefinitions = configDao.getPeriods(scheduleId)
                val prepared = prepareAgentCoursePlan(plan, scheduleId, before, config, periodDefinitions)
                prepared.replacements.forEach { (id, fragments) ->
                    if (fragments.isEmpty()) courseDao.deleteCourse(id)
                    else {
                        // Fragment clocks were prepared against their logical source selection.
                        // Reuse the physical ID only after normalization, so retained lessons are
                        // not mistaken for an explicit edit of the old whole-course arrangement.
                        val normalized = courseEdits.normalizeCoursesForSchedule(fragments.map { it.copy(id = 0) },
                            scheduleId, periodDefinitions)
                        courseDao.updateCourse(normalized.first().copy(id = id))
                        normalized.drop(1).forEach { fragment ->
                            courseDao.insertCourse(fragment)
                        }
                    }
                }
                prepared.additions.forEach { course ->
                    courseDao.insertCourse(courseEdits.normalizeCoursesForSchedule(listOf(course.copy(id = 0)), scheduleId, periodDefinitions).single())
                }
                courseEdits.mergeCompatibleCourseFragments(scheduleId)
                val after = courseDao.getCourses(scheduleId)
                if (!verifyAgentPlan(after, plan, before, periodDefinitions, config)) {
                    throw AgentPlanRejectedException("数据库写入后的真实状态与操作计划不一致")
                }
                AgentPlanExecutionResult(
                    success = true,
                    preview = prepared.preview,
                    verified = true,
                    message = "操作已完成并验证"
                )
            }
        }.getOrElse { error ->
            AgentPlanExecutionResult(
                success = false,
                preview = null,
                verified = false,
                message = error.message ?: "操作失败，所有修改已回滚"
            )
        }
    }

    private fun AppState.matchesPlanSource(source: AppState, checkName: Boolean): Boolean =
        config == source.config && periods == source.periods && courses == source.courses &&
            (!checkName || schedules.single { it.id == config.id }.name ==
                source.schedules.single { it.id == source.config.id }.name)
}
