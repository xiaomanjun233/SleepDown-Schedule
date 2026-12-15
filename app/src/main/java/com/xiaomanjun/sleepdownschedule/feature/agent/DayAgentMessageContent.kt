package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus

private fun agentActionButtonLabel(action: AgentValidatedAction): String =
    "确认" + agentChangeKinds(action).joinToString("并") { it.label }

internal data class AgentMessageParts(
    val answer: String,
    val statuses: List<AgentRunStatus> = emptyList()
)

internal fun agentMessageParts(content: String): AgentMessageParts {
    val storedMessage = parseAgentStoredMessage(content)
    return AgentMessageParts(sanitizeAgentToolOutput(storedMessage.content), storedMessage.statuses)
}

/** Actions that go through the setting execution channel rather than the course transaction. */
private fun AgentValidatedAction.isSettingAction(): Boolean =
    type == AgentValidatedActionType.SET_SETTING ||
        type == AgentValidatedActionType.SET_PERIOD_SETTINGS ||
        type == AgentValidatedActionType.SET_ADJUSTMENTS

internal fun agentPlanSummary(plan: AgentPlan): String =
    if (plan.actions.size == 1) {
        plan.actions.first().summary
    } else if (plan.actions.all { it.isSettingAction() }) {
        if (plan.actions.all {
                it.type == AgentValidatedActionType.SET_PERIOD_SETTINGS ||
                    AgentSettingRegistry.isPeriodTimeSetting(it.settingKey)
            }) {
            "${plan.actions.size} 项节次设置"
        } else {
            "${plan.actions.size} 项设置"
        }
    } else {
        "${plan.actions.size} 项操作"
    }

internal fun agentPlanButtonLabel(plan: AgentPlan): String =
    if (plan.actions.size == 1) agentActionButtonLabel(plan.actions.first())
    else "确认" + plan.actions.flatMap(::agentChangeKinds).groupingBy { it }.eachCount()
        .entries.joinToString("、") { (kind, count) -> "${kind.label}${count}项" }

internal fun agentCourseSlotText(course: CourseEntity?): String {
    if (course == null) return ""
    val periods = course.periods.sorted()
    val periodText = when {
        periods.isEmpty() -> "未设置节次"
        periods.size == 1 -> "第${periods.first()}节"
        else -> "第${periods.joinToString("、")}节"
    }
    val weekday = "一二三四五六日".getOrNull(course.weekday - 1)?.toString()
        ?: course.weekday.toString()
    val time = if (course.customStartTime != null && course.customEndTime != null) {
        "${course.customStartTime}–${course.customEndTime}"
    } else periodText
    return "周$weekday $time"
}
