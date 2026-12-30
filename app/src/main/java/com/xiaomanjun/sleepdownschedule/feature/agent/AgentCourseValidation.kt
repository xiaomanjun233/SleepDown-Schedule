package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.domain.schedule.followsTeachingCalendar
import com.xiaomanjun.sleepdownschedule.domain.schedule.normalizeCourseClock
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentActionScope
import java.time.LocalTime

internal fun currentCourseActionWeek(facts: DayAgentFacts, course: CourseEntity?, weekday: Int? = null): Int {
    if (course != null && !course.followsTeachingCalendar) {
        return facts.today.firstOrNull { it.course.id == course.id }?.teachingWeek ?: facts.currentWeek
    }
    if (!facts.todayIsAdjusted) return facts.currentWeek
    val teachingDate = facts.currentTeachingDate ?: return facts.currentWeek
    if (teachingDate == facts.date) return facts.currentWeek
    val isTodaySource = if (course != null) facts.today.any { it.course.id == course.id }
        else weekday == teachingDate.dayOfWeek.value
    return if (isTodaySource) facts.currentTeachingWeek else facts.currentWeek
}

internal fun validateAgentCoursePatch(
    patch: AgentCoursePatch?,
    base: CourseEntity?,
    facts: DayAgentFacts,
    validPeriods: Set<Int>,
    scope: AgentActionScope,
    targetWeek: Int = facts.currentWeek
): CourseEntity? {
    patch ?: return null
    val name = patch.name?.trim()?.takeIf { it.isNotBlank() } ?: base?.name ?: return null
    val weekday = patch.weekday ?: base?.weekday ?: return null
    if (patch.periods?.any { it !in validPeriods } == true || patch.weeks?.any { it !in 1..facts.totalWeeks } == true) return null
    if (patch.weeks != null && patch.weeks.isEmpty()) return null
    val periods = (patch.periods ?: base?.periods.orEmpty()).distinct().sorted()
    val requestedWeeks = patch.weeks.orEmpty()
    val weeks = when {
        requestedWeeks.isNotEmpty() -> requestedWeeks
        base != null -> base.weeks
        scope == AgentActionScope.CURRENT_WEEK -> listOf(targetWeek)
        else -> (1..facts.totalWeeks).toList()
    }.distinct().sorted()
    if (weekday !in 1..7 || periods.isEmpty() || weeks.isEmpty()) return null
    val parity = patch.weekParity?.let { runCatching { WeekParity.valueOf(it.uppercase()) }.getOrNull() ?: return null }
        ?: base?.weekParity ?: WeekParity.ALL
    val cleared = patch.clearFields.orEmpty().map { wire ->
        val name = wire.trim()
        AgentClearableCourseField.entries.firstOrNull { it.wireName.equals(name, ignoreCase = true) } ?: return null
    }.toSet()
    val customRange = if (AgentClearableCourseField.CUSTOM_TIME in cleared) {
        null to null
    } else {
        normalizeAgentCustomTimeRange(
            start = patch.customStartTime,
            end = patch.customEndTime,
            base = base
        ) ?: return null
    }
    val periodTimes = when {
        AgentClearableCourseField.CUSTOM_TIME in cleared -> null
        base != null && periods == base.periods && customRange == (base.customStartTime to base.customEndTime) -> base.customPeriodTimes
        else -> null
    }
    val clock = runCatching {
        normalizeCourseClock(customRange.first, customRange.second, periodTimes, periods)
    }.getOrNull() ?: return null
    val color = normalizeAgentColor(patch.customColorArgb)
        .getOrElse { return null }
    fun teacher(): String? = when {
        AgentClearableCourseField.TEACHER in cleared -> null
        patch.teacher == null -> base?.teacher
        else -> patch.teacher.trim().takeIf { it.isNotBlank() } ?: base?.teacher
    }
    fun location(): String? = when {
        AgentClearableCourseField.LOCATION in cleared -> null
        patch.location == null -> base?.location
        else -> patch.location.trim().takeIf { it.isNotBlank() } ?: base?.location
    }
    fun note(): String? = when {
        AgentClearableCourseField.NOTE in cleared -> null
        patch.note == null -> base?.note
        else -> patch.note.trim().takeIf(String::isNotBlank)
    }
    fun colour(): Long? = color ?: base?.customColorArgb
    return if (base != null) {
        val updatedExternalKey = resolveUpdatedEventExternalKey(
            base = base,
            weekday = weekday,
            weeks = weeks,
            parity = parity,
            facts = facts,
        ) ?: return null
        base.copy(
            name = name,
            teacher = teacher(),
            location = location(),
            weekday = weekday,
            periods = periods,
            weeks = weeks,
            weekParity = parity,
            // Omitted/null means unchanged; an explicit empty string or clearFields clears the note.
            note = note(),
            customStartTime = clock.start,
            customEndTime = clock.end,
            customPeriodTimes = clock.periodTimes,
            originalPeriodTimes = base.originalPeriodTimes?.takeIf {
                periods == base.periods && customRange == (base.customStartTime to base.customEndTime)
            },
            customColorArgb = colour(),
            externalKey = updatedExternalKey.value,
            scheduleId = facts.scheduleId
        )
    } else {
        CourseEntity(
            name = name,
            teacher = teacher(),
            location = location(),
            weekday = weekday,
            periods = periods,
            weeks = weeks,
            weekParity = parity,
            note = note(),
            customStartTime = clock.start,
            customEndTime = clock.end,
            customPeriodTimes = clock.periodTimes,
            customColorArgb = colour(),
            scheduleId = facts.scheduleId
        )
    }
}

/**
 * Whole-field replacement. Unlike [validateAgentCoursePatch], a `null` value here is meaningful:
 * teacher/location/note stay null (for new rows) or are explicitly cleared; the pair of custom
 * times and the colour keep the "null means preserve" rule so a full replacement cannot silently
 * wipe existing values the model did not see.
 */
internal fun validateAgentCourseReplacement(
    patch: AgentCoursePatch?,
    base: CourseEntity?,
    facts: DayAgentFacts,
    validPeriods: Set<Int>,
    targetWeek: Int = facts.currentWeek
): CourseEntity? {
    patch ?: return null
    val name = patch.name?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val weekday = patch.weekday ?: return null
    val periods = patch.periods?.distinct()?.sorted() ?: return null
    if (periods.any { it !in validPeriods } || patch.weeks?.any { it !in 1..facts.totalWeeks } == true) return null
    if (patch.weeks != null && patch.weeks.isEmpty()) return null
    val requestedWeeks = patch.weeks.orEmpty()
    val weeks = when {
        requestedWeeks.isNotEmpty() -> requestedWeeks
        base != null -> base.weeks
        else -> (1..facts.totalWeeks).toList()
    }.distinct().sorted()
    if (weekday !in 1..7 || periods.isEmpty() || weeks.isEmpty()) return null
    val parity = patch.weekParity?.let { runCatching { WeekParity.valueOf(it.uppercase()) }.getOrNull() ?: return null }
        ?: base?.weekParity ?: WeekParity.ALL
    val customRange = normalizeAgentCustomTimeRange(
        start = patch.customStartTime,
        end = patch.customEndTime,
        base = base
    ) ?: return null
    val periodTimes = when {
        base != null && periods == base.periods && customRange == (base.customStartTime to base.customEndTime) -> base.customPeriodTimes
        else -> null
    }
    val clock = runCatching {
        normalizeCourseClock(customRange.first, customRange.second, periodTimes, periods)
    }.getOrNull() ?: return null
    // Replacement treats missing note/teacher/location as explicit null (a full re-write), unlike
    // the patch path where absence means "preserve the base value".
    val note = patch.note?.trim()?.takeIf(String::isNotBlank)
    val teacher = patch.teacher?.trim()?.takeIf { it.isNotBlank() }
    val location = patch.location?.trim()?.takeIf { it.isNotBlank() }
    val color = normalizeAgentColor(patch.customColorArgb).getOrElse { return null }
    val baseEntity = base ?: CourseEntity(
        name = name,
        teacher = null,
        location = null,
        weekday = weekday,
        periods = periods,
        weeks = weeks,
        weekParity = parity,
        note = null,
        scheduleId = facts.scheduleId
    )
    val updatedExternalKey = if (base != null) {
        resolveUpdatedEventExternalKey(
            base = base,
            weekday = weekday,
            weeks = weeks,
            parity = parity,
            facts = facts,
        ) ?: return null
    } else UpdatedExternalKey(baseEntity.externalKey)
    return baseEntity.copy(
        name = name,
        teacher = teacher,
        location = location,
        weekday = weekday,
        periods = periods,
        weeks = weeks,
        weekParity = parity,
        note = note,
        customStartTime = clock.start,
        customEndTime = clock.end,
        customPeriodTimes = clock.periodTimes,
        originalPeriodTimes = base?.originalPeriodTimes?.takeIf {
            periods == base.periods && customRange == (base.customStartTime to base.customEndTime)
        },
        customColorArgb = color ?: base?.customColorArgb,
        externalKey = updatedExternalKey.value,
        scheduleId = facts.scheduleId
    )
}

private data class UpdatedExternalKey(val value: String?)

/**
 * Keeps explicit event calendar dates (`@YYYY-MM-DD`) synchronized with weekday/week edits on
 * non-course items (exams/to-dos), and rejects reschedules whose target calendar date cannot be
 * expressed unambiguously (such as multi-week or unanchored synced-exam edits).
 */
private fun resolveUpdatedEventExternalKey(
    base: CourseEntity,
    weekday: Int,
    weeks: List<Int>,
    parity: WeekParity,
    facts: DayAgentFacts,
): UpdatedExternalKey? {
    if (base.itemType == com.xiaomanjun.sleepdownschedule.model.CourseItemType.COURSE) {
        return UpdatedExternalKey(base.externalKey)
    }
    val oldKey = base.externalKey
    val existingDate = com.xiaomanjun.sleepdownschedule.domain.schedule.CourseEventDate.extractDate(oldKey)
        ?: return UpdatedExternalKey(oldKey)
    val scheduleChanged = weekday != base.weekday ||
        weeks.distinct().sorted() != base.weeks.distinct().sorted() ||
        parity != base.weekParity
    if (!scheduleChanged) return UpdatedExternalKey(oldKey)

    val distinctWeeks = weeks.distinct().sorted()
    if (distinctWeeks.size != 1 || parity != WeekParity.ALL) return null
    val targetWeek = distinctWeeks.single()
    val termStart = facts.termStartDate?.takeIf { it.isNotBlank() }
        ?: facts.settingSnapshot["TERM_START_DATE"]?.takeIf { it.isNotBlank() && it != "null" && it != "未设置" }
    val parsedStart = com.xiaomanjun.sleepdownschedule.domain.schedule.parseScheduleDate(termStart)
    val targetDate = if (parsedStart != null) {
        val dateConfig = com.xiaomanjun.sleepdownschedule.model.defaultConfig(facts.scheduleId).copy(
            termStartDate = parsedStart.toString(),
            totalWeeks = facts.totalWeeks,
            autoCurrentWeek = true,
            weekStartsOnSunday = facts.weekStartsOnSunday,
        )
        com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekStartDate(dateConfig, targetWeek)
            .plusDays(com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset(dateConfig, weekday))
    } else {
        // Without a term start date, only a same-week shift can be computed unambiguously.
        if (distinctWeeks != base.weeks.distinct().sorted()) return null
        com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleCalendarWeekStart(facts.weekStartsOnSunday, existingDate)
            .plusDays(com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset(facts.weekStartsOnSunday, weekday))
    }
    if (targetDate.dayOfWeek.value != weekday) return null
    return UpdatedExternalKey(
        com.xiaomanjun.sleepdownschedule.domain.schedule.CourseEventDate.withDate(oldKey.orEmpty(), targetDate)
    )
}

/**
 * Parses `#AARRGGBB` / `#RRGGBB` into a Long ARGB. Returns `null` (no change) only when the model
 * omitted the field entirely; an invalid present value is an error so a confirmed colour request
 * can never be stored as the wrong colour.
 */
private fun normalizeAgentColor(value: String?): Result<Long?> {
    val raw = value?.trim()
    if (raw == null || raw.isEmpty() || raw.equals("null", ignoreCase = true)) return Result.success(null)
    val parsed = when {
        raw.length == 9 && raw[0] == '#' -> raw.drop(1).toLongOrNull(16)
        raw.length == 7 && raw[0] == '#' -> ("FF" + raw.drop(1)).toLongOrNull(16)
        else -> null
    }
    return if (parsed == null) Result.failure(IllegalArgumentException("无效的自定义颜色: $raw"))
    else Result.success(parsed)
}

/**
 * Normalize the exact time range used by course-management's custom-time mode.  Agent action
 * fields are optional for updates: when omitted, the existing range is carried forward.  A
 * partial or reversed range is rejected instead of silently falling back to period times, which
 * would make a confirmed "10:10" request appear to succeed while storing a different schedule.
 */
internal fun normalizeAgentCustomTimeRange(
    start: String?,
    end: String?,
    base: CourseEntity?
): Pair<String?, String?>? {
    if (start == null && end == null) {
        return base?.customStartTime to base?.customEndTime
    }
    if (start.isNullOrBlank() || end.isNullOrBlank()) return null
    val parsedStart = parseAgentTime(start) ?: return null
    val parsedEnd = parseAgentTime(end) ?: return null
    if (!parsedEnd.isAfter(parsedStart)) return null
    return parsedStart.toString() to parsedEnd.toString()
}

private fun parseAgentTime(value: String): LocalTime? = runCatching { LocalTime.parse(value) }.getOrNull()
