package com.xiaomanjun.sleepdownschedule.feature.agent

import android.content.res.Resources
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.locale.periodsLabel
import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus

private fun agentActionButtonLabel(action: AgentValidatedAction, resources: Resources? = null): String {
    val kinds = agentChangeKinds(action)
    if (resources != null) {
        val joined = kinds.map { it.localizedLabel(resources) }.reduce { acc, item ->
            resources.getString(R.string.assistant_kind_join, acc, item)
        }
        return resources.getString(R.string.assistant_confirm_action, joined)
    }
    return "确认" + kinds.joinToString("并") { it.label }
}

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

internal fun agentPlanSummary(plan: AgentPlan, resources: Resources? = null): String =
    if (plan.actions.size == 1) {
        plan.actions.first().summary
    } else if (plan.actions.all { it.isSettingAction() }) {
        if (plan.actions.all {
                it.type == AgentValidatedActionType.SET_PERIOD_SETTINGS ||
                    AgentSettingRegistry.isPeriodTimeSetting(it.settingKey)
            }) {
            resources?.getString(R.string.assistant_plan_period_settings_count, plan.actions.size)
                ?: "${plan.actions.size} 项节次设置"
        } else {
            resources?.getString(R.string.assistant_plan_settings_count, plan.actions.size)
                ?: "${plan.actions.size} 项设置"
        }
    } else {
        resources?.getString(R.string.assistant_plan_actions_count, plan.actions.size)
            ?: "${plan.actions.size} 项操作"
    }

internal fun agentPlanButtonLabel(plan: AgentPlan, resources: Resources? = null): String {
    if (plan.actions.size == 1) return agentActionButtonLabel(plan.actions.first(), resources)
    val grouped = plan.actions.flatMap(::agentChangeKinds).groupingBy { it }.eachCount().entries
    if (resources != null) {
        val summary = grouped.map { (kind, count) ->
            resources.getString(R.string.assistant_confirm_kind_count, kind.localizedLabel(resources), count)
        }.reduce { acc, item -> resources.getString(R.string.assistant_list_join, acc, item) }
        return resources.getString(R.string.assistant_confirm_action, summary)
    }
    return "确认" + grouped.joinToString("、") { (kind, count) -> "${kind.label}${count}项" }
}

internal fun agentCourseSlotText(course: CourseEntity?, resources: Resources? = null): String {
    if (course == null) return ""
    val periods = course.periods.sorted()
    if (resources != null) {
        val time = if (course.customStartTime != null && course.customEndTime != null) {
            "${course.customStartTime}–${course.customEndTime}"
        } else {
            resources.periodsLabel(periods, resources.getString(R.string.assistant_course_no_periods))
        }
        return "${resources.weekdayName(course.weekday)} $time"
    }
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
