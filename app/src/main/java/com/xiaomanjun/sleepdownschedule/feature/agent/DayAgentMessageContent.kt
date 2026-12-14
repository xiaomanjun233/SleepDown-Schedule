package com.xiaomanjun.sleepdownschedule.feature.agent

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus

private fun agentActionButtonLabel(action: AgentValidatedAction): String =
    "确认" + agentChangeKinds(action).joinToString("并") { it.label }

internal data class AgentMessageParts(
    val reasoning: String,
    val toolResults: List<String>,
    val answer: String,
    val statuses: List<AgentRunStatus> = emptyList()
)

internal fun splitAgentReasoning(content: String): AgentMessageParts {
    val storedMessage = parseAgentStoredMessage(content)
    val visibleContent = storedMessage.content
    val complete = Regex(
        "<(?:think|thinking)[^>]*>([\\s\\S]*?)</(?:think|thinking)>",
        RegexOption.IGNORE_CASE
    )
    val taggedReasoning = complete.findAll(visibleContent)
        .map { it.groupValues[1].trim() }
        .filter(String::isNotBlank)
        .joinToString("\n")
    val toolPrelude = extractAgentToolPrelude(visibleContent)
        .replace(complete, "")
        .trim()
    val reasoning = listOf(taggedReasoning, toolPrelude)
        .filter(String::isNotBlank)
        .distinct()
        .joinToString("\n")
    val withoutComplete = sanitizeAgentToolOutput(visibleContent)
        .replace(complete, "")
        .trim()
    val open = Regex("<(?:think|thinking)[^>]*>", RegexOption.IGNORE_CASE)
        .find(withoutComplete)
    return if (open != null) {
        AgentMessageParts(
            reasoning = listOf(reasoning, withoutComplete.substring(open.range.last + 1).trim())
                .filter(String::isNotBlank)
                .joinToString("\n"),
            toolResults = emptyList(),
            answer = withoutComplete.substring(0, open.range.first).trim(),
            statuses = storedMessage.statuses
        )
    } else {
        AgentMessageParts(
            reasoning = reasoning,
            toolResults = emptyList(),
            answer = withoutComplete,
            statuses = storedMessage.statuses
        )
    }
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
