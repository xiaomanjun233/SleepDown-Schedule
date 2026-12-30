package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.validateResolvedPeriodTimes
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentPeriodSettingsPatch
import java.time.LocalDate
import java.time.LocalTime

/**
 * Whole-table 调休 replacement. Validation is delegated to the persistence layer's own
 * [encodeScheduleAdjustments] so the agent can never store a list the settings UI would reject
 * (duplicate dates, sourceDate equal to date, over-long labels, too many entries).
 */
internal fun validateAgentAdjustments(
    drafts: List<AgentAdjustmentDraft>?
): List<ScheduleAdjustment>? {
    if (drafts == null) return null
    val list = drafts.map { draft ->
        val date = runCatching { LocalDate.parse(draft.date.trim()) }.getOrNull() ?: return null
        val sourceDate = draft.sourceDate
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() ?: return null }
        ScheduleAdjustment(date.toString(), sourceDate?.toString(), draft.label.trim())
    }
    return runCatching { encodeScheduleAdjustments(list) }.map { list.sortedBy { it.date } }.getOrNull()
}

// The assistant also opens home overlays, so these protocol names do not mirror SettingsPage.
internal val agentPageLabels = mapOf(
    "GLOW_MATERIALS" to "凝光材质", "AUTO_REFRESH_SCHEDULE" to "课表自动更新",
    "GENERAL" to "通用设置", "PERSONALIZATION" to "首页外观", "LIQUID_GLASS" to "液态玻璃", "WIDGETS" to "小组件",
    "AI_IMPORT" to "AI 服务提供商", "DAY_AGENT" to "AI 助理", "SCHEDULE" to "课表设置", "SCHEDULE_ADJUSTMENTS" to "调休安排",
    "NOTIFICATIONS" to "课程提醒", "SCHEDULE_MANAGER" to "多课表管理", "BACKUP_RESTORE" to "备份与恢复",
    "ABOUT" to "关于", "CHANGELOG" to "更新日志", "DOWNLOAD" to "下载", "DONATE" to "捐赠", "PRIVACY_POLICY" to "隐私政策"
)

internal fun normalizeAgentSettingsPage(value: String?): String? =
    value?.trim()?.uppercase()?.takeIf(agentPageLabels::containsKey)

internal fun normalizeAgentSetting(
    keyValue: String?,
    rawValue: String?,
    facts: DayAgentFacts
): Pair<String, String>? {
    val normalized = AgentSettingRegistry.normalize(keyValue, rawValue) ?: return null
    if (normalized.first == "TIME_SLOT_COURSES" && applySpecialCoursePatch(
            facts.settingSnapshot[normalized.first].orEmpty(), normalized.second) == null) return null
    if (AgentSettingRegistry.isPeriodTimeSetting(normalized.first)) {
        val periodIndex = Regex("PERIOD_(\\d+)_TIME").matchEntire(normalized.first)
            ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        if (facts.periodDefinitions.none { it.periodIndex == periodIndex }) return null
    }
    return normalized
}

internal fun validateAgentPeriodSettings(
    patch: AgentPeriodSettingsPatch?,
    facts: DayAgentFacts
): AgentPeriodSettingsPatch? {
    patch ?: return null
    val mode = patch.mode?.trim()?.uppercase()
    if (mode != null && mode !in setOf("MANUAL", "AUTO_MATCH")) return null
    val counts = listOf(
        patch.morningPeriodCount,
        patch.noonPeriodCount,
        patch.afternoonPeriodCount,
        patch.eveningPeriodCount
    )
    if (counts.filterNotNull().any { it !in 0..30 }) return null
    if (counts.any { it != null } && counts.any { it == null }) return null
    val currentCount = facts.periodDefinitions.size
    val requestedCount = if (counts.any { it != null }) {
        (patch.morningPeriodCount ?: 0) +
            (patch.noonPeriodCount ?: 0) +
            (patch.afternoonPeriodCount ?: 0) +
            (patch.eveningPeriodCount ?: 0)
    } else {
        currentCount
    }
    if (requestedCount !in 1..30) return null
    if (patch.classDurationMinutes != null && patch.classDurationMinutes !in 1..300) return null
    if (patch.breakDurationMinutes != null && patch.breakDurationMinutes !in 0..300) return null
    val startTimes = listOf(
        patch.morningStartTime,
        patch.noonStartTime,
        patch.afternoonStartTime,
        patch.eveningStartTime
    )
    if (startTimes.filterNotNull().any { runCatching { LocalTime.parse(it) }.isFailure }) return null
    if (patch.specialBreaks.orEmpty().any { (key, value) ->
            key.toIntOrNull() !in 1..requestedCount || value !in 0..300
        }) return null
    if (patch.overriddenPeriods.orEmpty().any { it !in 1..requestedCount }) return null
    patch.periods?.let { periods ->
        if (periods.size != requestedCount) return null
        if (periods.map { it.periodIndex }.sorted() != (1..requestedCount).toList()) return null
        val timeline = periods.sortedBy { it.periodIndex }.map {
            PeriodSchemeTimeEntity(
                schemeId = 0,
                periodIndex = it.periodIndex,
                startTime = it.startTime,
                endTime = it.endTime
            )
        }
        if (validateResolvedPeriodTimes(timeline) != null) return null
    }
    return patch.copy(mode = mode)
}
