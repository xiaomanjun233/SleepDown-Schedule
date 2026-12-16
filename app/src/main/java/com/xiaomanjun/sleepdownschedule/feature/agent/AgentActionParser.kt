package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.domain.schedule.normalizeCourseClock
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentActionScope
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import kotlinx.serialization.json.Json

private val AgentJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

// A misspelled selection field must never silently widen a destructive operation.
private val AgentActionJson = Json(AgentJson) { ignoreUnknownKeys = false }

fun parseAgentActions(content: String, facts: DayAgentFacts): ParsedAgentActions {
    val actionMarker = Regex(
        "<agent_actions\\s*>([\\s\\S]*?)(?:</agent_actions\\s*>|$)",
        RegexOption.IGNORE_CASE
    )
    val legacy = parseAgentCourseDraft(content, facts)
    val markerMatch = actionMarker.find(content)
    val payload = markerMatch?.groupValues?.getOrNull(1)
        ?: extractLooseAgentActionPayload(content)
    val displayText = legacy.displayText
        .replace(actionMarker, "")
        .let { text -> if (markerMatch == null && payload != null) text.replace(payload, "") else text }
        .replace(Regex("```(?:json)?\\s*\\s*```", RegexOption.IGNORE_CASE), "")
        .trim()
    if (payload == null) {
        val course = legacy.course ?: return ParsedAgentActions(displayText, emptyList())
        val action = AgentValidatedAction(
            sourceScheduleId = facts.scheduleId,
            type = AgentValidatedActionType.ADD,
            edited = course,
            targetWeek = facts.currentWeek,
            scope = AgentActionScope.ALL_WEEKS,
            summary = "添加 ${course.name}"
        )
        return ParsedAgentActions(displayText, listOf(action))
    }
    val errors = mutableListOf<AgentValidationError>()
    val drafts = decodeAgentActionDrafts(payload) { message ->
        errors += AgentValidationError(null, "actionsJson", message)
    }
    val actions = validateAgentActionPlan(drafts, facts, errors)
    return if (errors.isEmpty()) ParsedAgentActions(displayText, actions)
    else ParsedAgentActions(
        "$displayText\n\n这份操作计划未通过本地校验，尚未执行任何修改。".trim(),
        emptyList(), errors
    )
}

private fun decodeAgentActionDrafts(payload: String, onError: (String) -> Unit): List<AgentActionDraft> {
    val unfenced = payload.trim()
        .removePrefix("```json")
        .removePrefix("```JSON")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
    val decoded = runCatching { AgentJson.parseToJsonElement(normalizeLooseAgentActionJson(unfenced)) }
    val element = decoded.getOrNull() ?: run {
        onError(decoded.exceptionOrNull()?.message.orEmpty().substringBefore("JSON input:").take(600))
        return emptyList()
    }
    val actions = (element as? kotlinx.serialization.json.JsonObject)?.get("actions") ?: element
    // Validate the complete container; never salvage a nested item from a broken plan.
    return when (actions) {
        is kotlinx.serialization.json.JsonArray -> runCatching {
            AgentActionJson.decodeFromString<List<AgentActionDraft>>(actions.toString())
        }.onFailure { onError(it.message.orEmpty().substringBefore("JSON input:").take(600)) }.getOrDefault(emptyList())
        is kotlinx.serialization.json.JsonObject -> runCatching {
            listOf(AgentActionJson.decodeFromString<AgentActionDraft>(actions.toString()))
        }.onFailure { onError(it.message.orEmpty().substringBefore("JSON input:").take(600)) }.getOrDefault(emptyList())
        else -> emptyList<AgentActionDraft>().also { onError("操作必须是 JSON 对象或数组") }
    }
}

private fun extractLooseAgentActionPayload(content: String): String? {
    if (!Regex("\\\"type\\\"\\s*:\\s*\\\"(?:ADD_COURSE|UPDATE_COURSE|REPLACE_COURSE|DELETE_COURSE|OPEN_SETTINGS|OPEN_IMPORT|SET_SETTING|SET_PERIOD_SETTINGS|SET_ADJUSTMENTS|CREATE_SCHEDULE|ACTIVATE_SCHEDULE|DELETE_SCHEDULE)", RegexOption.IGNORE_CASE)
            .containsMatchIn(content)) return null
    val fenced = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        .findAll(content)
        .map { it.groupValues[1] }
        .firstOrNull { it.contains("\"type\"", ignoreCase = true) }
    if (fenced != null) return fenced
    val start = content.indexOfFirst { it == '[' || it == '{' }
    if (start < 0) return null
    val end = content.lastIndexOf(if (content[start] == '[') ']' else '}')
    // Preserve the outer container even when truncated, so validation can report the failure.
    return if (end > start) content.substring(start, end + 1) else content.substring(start)
}

private fun normalizeLooseAgentActionJson(raw: String): String {
    var normalized = raw.trim()
    listOf("type", "scope", "weekParity").forEach { key ->
        normalized = Regex("(\\\"$key\\\"\\s*:\\s*\\\")([^\\\"]+)(\\\")", RegexOption.IGNORE_CASE)
            .replace(normalized) { match ->
                match.groupValues[1] + match.groupValues[2].trim().uppercase() + match.groupValues[3]
            }
    }
    normalized = Regex("(\\\"settingValue\\\"\\s*:\\s*)(true|false|-?\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE)
        .replace(normalized) { match -> match.groupValues[1] + "\"" + match.groupValues[2].uppercase() + "\"" }
    return normalized
}

fun parseAgentCourseDraft(content: String, facts: DayAgentFacts): ParsedAgentCourseDraft {
    val marker = Regex("<course_draft>([\\s\\S]*?)</course_draft>")
    val json = marker.find(content)?.groupValues?.getOrNull(1)
    val displayText = content
        .replace(marker, "")
        .substringBefore("<course_draft>")
        .trim()
    if (json.isNullOrBlank()) return ParsedAgentCourseDraft(displayText, null)
    val draft = runCatching { AgentJson.decodeFromString<AgentCourseDraft>(json) }.getOrNull()
        ?: return ParsedAgentCourseDraft(displayText, null)
    val validPeriodIndexes = facts.periodDefinitions.mapTo(hashSetOf()) { it.periodIndex }
    val periods = draft.periods.distinct().sorted().filter { it in validPeriodIndexes }
    val weeks = draft.weeks.distinct().sorted().filter { it in 1..facts.totalWeeks }
    val customRange = normalizeAgentCustomTimeRange(
        start = draft.customStartTime,
        end = draft.customEndTime,
        base = null
    )
    if (draft.name.isBlank() || draft.weekday !in 1..7 || periods.isEmpty() || weeks.isEmpty()) {
        return ParsedAgentCourseDraft(displayText, null)
    }
    if ((draft.customStartTime != null || draft.customEndTime != null) && customRange == null) {
        return ParsedAgentCourseDraft(displayText, null)
    }
    val clock = runCatching {
        normalizeCourseClock(customRange?.first, customRange?.second, null, periods)
    }.getOrNull() ?: return ParsedAgentCourseDraft(displayText, null)
    val parity = runCatching { WeekParity.valueOf(draft.weekParity.uppercase()) }.getOrDefault(WeekParity.ALL)
    return ParsedAgentCourseDraft(
        displayText = displayText,
        course = CourseEntity(
            name = draft.name.trim(),
            teacher = draft.teacher?.trim()?.takeIf(String::isNotBlank),
            location = draft.location?.trim()?.takeIf(String::isNotBlank),
            weekday = draft.weekday,
            periods = periods,
            weeks = weeks,
            weekParity = parity,
            note = draft.note?.trim()?.takeIf(String::isNotBlank),
            customStartTime = clock.start,
            customEndTime = clock.end,
            customPeriodTimes = clock.periodTimes,
            scheduleId = facts.scheduleId
        )
    )
}
