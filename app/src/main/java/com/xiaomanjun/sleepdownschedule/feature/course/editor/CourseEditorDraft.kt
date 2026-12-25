package com.xiaomanjun.sleepdownschedule.feature.course.editor

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Immutable
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.CourseItemType
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.WeekParity
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseWeeksChanged
import com.xiaomanjun.sleepdownschedule.parityMatches
import com.xiaomanjun.sleepdownschedule.scheduleWeekStartDate
import android.content.res.Resources
import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.core.locale.weeksLabel
import com.xiaomanjun.sleepdownschedule.weekdayLabel
import kotlinx.coroutines.flow.map
import java.time.LocalTime

internal fun courseClockOrigin(periods: List<PeriodEntity>): LocalTime? =
    periods.minByOrNull { it.periodIndex }?.startTime?.let { LocalTime.parse(it) }

internal fun customCourseStartError(start: String?, periodTimes: String?, origin: LocalTime?): String? {
    if (origin == null) return null
    val first = (parseCoursePeriodTimes(periodTimes).map { it.start } +
        listOfNotNull(start?.let(LocalTime::parse))).minOrNull() ?: return null
    return "开始时间不能早于作息起点 $origin".takeIf { first < origin }
}

internal fun manualCourseClockError(course: CourseEntity, original: CourseEntity?, periods: List<PeriodEntity>): String? {
    if (original != null && course.customStartTime == original.customStartTime &&
        course.customEndTime == original.customEndTime && course.customPeriodTimes == original.customPeriodTimes) return null
    return customCourseStartError(course.customStartTime, course.customPeriodTimes, courseClockOrigin(periods))
}

@Immutable
data class CourseEditorFormData(
    val config: ScheduleConfigEntity,
    val periods: List<PeriodEntity>,
    val courses: List<CourseEntity> = emptyList(),
    val timetableCatalog: com.xiaomanjun.sleepdownschedule.model.TimetableCatalog = com.xiaomanjun.sleepdownschedule.model.TimetableCatalog()
)

internal fun isValidCourseCredit(value: String): Boolean =
    value.isBlank() || value.toFloatOrNull()?.let { it.isFinite() && it >= 0f } == true

internal data class CourseEditorDraft(
    val name: String,
    val teacher: String,
    val location: String,
    val weekdays: Set<Int>,
    val periodStart: Int,
    val periodEnd: Int,
    val customStartTime: String?,
    val customEndTime: String?,
    val customColorArgb: Long?,
    val weeks: Set<Int>,
    val parity: WeekParity,
    val note: String,
    val customPeriodTimes: String? = null,
    val customLessonTimesEdited: Boolean = false,
    val periodRangeEdited: Boolean = false,
    val independentPeriodSchemeId: Long? = null,
    val credit: String = "",
    val timingSelectionEdited: Boolean = false,
    val itemType: CourseItemType = CourseItemType.COURSE,
    val externalKey: String? = null,
    val reminderEnabled: Boolean = true,
    val reminderLeadMinutes: Int? = null
)

internal enum class CourseWeekSelectionMode {
    EVERY,
    ODD,
    EVEN,
    CUSTOM
}

internal fun inferCourseWeekSelectionMode(weeks: Collection<Int>): CourseWeekSelectionMode {
    val sorted = weeks.filter { it > 0 }.distinct().sorted()
    if (sorted.isEmpty()) return CourseWeekSelectionMode.CUSTOM
    if (sorted.zipWithNext().all { (first, second) -> second == first + 1 }) {
        return CourseWeekSelectionMode.EVERY
    }
    val range = sorted.first()..sorted.last()
    if (sorted == range.filter { it % 2 == 1 }) return CourseWeekSelectionMode.ODD
    if (sorted == range.filter { it % 2 == 0 }) return CourseWeekSelectionMode.EVEN
    return CourseWeekSelectionMode.CUSTOM
}

internal fun weeksForCourseWeekSelectionMode(
    mode: CourseWeekSelectionMode,
    currentWeeks: Collection<Int>,
    totalWeeks: Int
): Set<Int> {
    val bounded = currentWeeks.filter { it in 1..totalWeeks }.distinct().sorted()
    val start = bounded.firstOrNull() ?: 1
    val end = bounded.lastOrNull() ?: totalWeeks.coerceAtLeast(1)
    val range = start..end
    return when (mode) {
        CourseWeekSelectionMode.EVERY -> range.toSet()
        CourseWeekSelectionMode.ODD -> range.filterTo(linkedSetOf()) { it % 2 == 1 }
        CourseWeekSelectionMode.EVEN -> range.filterTo(linkedSetOf()) { it % 2 == 0 }
        CourseWeekSelectionMode.CUSTOM -> bounded.toSet()
    }
}

internal fun CourseWeekSelectionMode.toWeekParity(): WeekParity = when (this) {
    CourseWeekSelectionMode.ODD -> WeekParity.ODD
    CourseWeekSelectionMode.EVEN -> WeekParity.EVEN
    CourseWeekSelectionMode.EVERY,
    CourseWeekSelectionMode.CUSTOM -> WeekParity.ALL
}

@androidx.annotation.StringRes
internal fun courseWeekSelectionModeLabel(mode: CourseWeekSelectionMode): Int = when (mode) {
    CourseWeekSelectionMode.EVERY -> R.string.course_every
    CourseWeekSelectionMode.ODD -> R.string.course_odd
    CourseWeekSelectionMode.EVEN -> R.string.course_even
    CourseWeekSelectionMode.CUSTOM -> R.string.course_custom
}

@Immutable
internal data class CourseEditorGroup(val courses: List<CourseEntity>) {
    val representative: CourseEntity? get() = courses.firstOrNull()
}

internal data class CourseEditorGroupingKey(
    val scheduleId: Int,
    val name: String,
    val teacher: String,
    val location: String,
    val weekday: Int,
    // Only weekly fragments on the same weekday share an editor page.
    val periods: List<Int>,
    val customStartTime: String?,
    val customEndTime: String?,
    val customPeriodTimes: String?,
    val originalPeriodTimes: String?,
    val customColorArgb: Long?,
    val parity: WeekParity,
    val note: String,
    val independentPeriodSchemeId: Long?,
    val credit: Float?,
    val itemType: CourseItemType,
    val reminderEnabled: Boolean,
    val reminderLeadMinutes: Int?
)

private fun CourseEntity.editorGroupingKey() = CourseEditorGroupingKey(
    scheduleId = scheduleId,
    name = name.trim(),
    teacher = teacher.orEmpty().trim(),
    location = location.orEmpty().trim(),
    weekday = weekday,
    periods = periods.distinct().sorted(),
    customStartTime = customStartTime,
    customEndTime = customEndTime,
    customPeriodTimes = customPeriodTimes,
    originalPeriodTimes = originalPeriodTimes,
    customColorArgb = customColorArgb,
    parity = weekParity,
    note = note.orEmpty().trim(),
    independentPeriodSchemeId = independentPeriodSchemeId,
    credit = credit,
    itemType = itemType,
    reminderEnabled = reminderEnabled,
    reminderLeadMinutes = reminderLeadMinutes
)

internal fun buildCourseEditorGroups(
    initialCourse: CourseEntity?,
    courses: List<CourseEntity>
): List<CourseEditorGroup> {
    if (initialCourse == null) return listOf(CourseEditorGroup(emptyList()))
    val related = (courses + initialCourse).map { it.originalArrangement() }
        .filter {
            it.scheduleId == initialCourse.scheduleId &&
                it.name.trim() == initialCourse.name.trim()
        }
        .distinctBy { it.id }
    return related
        .groupBy(CourseEntity::editorGroupingKey)
        .values
        .map { group ->
            CourseEditorGroup(
                group.sortedWith(
                    compareBy<CourseEntity> { if (it.id == initialCourse.id) 0 else 1 }
                        .thenBy { it.weeks.minOrNull() ?: Int.MAX_VALUE }
                        .thenBy { it.id }
                )
            )
        }
        .sortedWith(
            compareBy<CourseEditorGroup> { it.courses.minOfOrNull(CourseEntity::weekday) ?: 1 }
                .thenBy { it.representative?.periods?.minOrNull() ?: 0 }
                .thenBy { it.representative?.location.orEmpty() }
        )
}

internal data class CourseApplyAllScope(
    val originals: List<CourseEntity>,
    val edited: CourseEntity
)

internal data class CourseEditorEditScope(
    val originals: List<CourseEntity>,
    val edited: List<CourseEntity>
)

internal fun courseEditorApplyAllScope(
    originals: List<CourseEntity>,
    edited: List<CourseEntity>,
    courses: List<CourseEntity>
): CourseEditorEditScope {
    val original = originals.singleOrNull()
    val replacement = edited.singleOrNull()
    if (original != null && replacement != null && !courseWeeksChanged(original, replacement)) {
        val scope = courseApplyAllScope(original, replacement, courses)
        return CourseEditorEditScope(scope.originals, listOf(scope.edited))
    }
    return CourseEditorEditScope(originals, edited)
}

internal fun courseEditorHasOccurrence(course: CourseEntity, week: Int): Boolean =
    week > 0 && week in course.weeks && parityMatches(course.weekParity, week)

/** A single selected destination week moves this occurrence; a normal edit keeps its source week. */
internal fun courseEditorSingleDestinationWeek(original: CourseEntity, edited: CourseEntity, sourceWeek: Int): Int? =
    if (!courseWeeksChanged(original, edited)) sourceWeek
    else edited.weeks.filter { parityMatches(edited.weekParity, it) }.distinct().singleOrNull()

internal data class CourseEditorWeekScope(val originals: List<CourseEntity>, val destinationWeek: Int)

internal fun courseEditorWeekScope(
    originals: List<CourseEntity>,
    edited: List<CourseEntity>,
    sourceWeek: Int
): CourseEditorWeekScope? {
    val occurrences = originals.filter { courseEditorHasOccurrence(it, sourceWeek) }
    if (occurrences.isEmpty() || edited.isEmpty()) return null
    val originalWeekdays = originals.map(CourseEntity::weekday).toSet()
    val weekdaysChanged = originalWeekdays != edited.map(CourseEntity::weekday).toSet()
    val destination = edited.singleOrNull()?.let { replacement ->
        val originalWeeks = originals.flatMap(CourseEntity::weeks).distinct()
        val original = occurrences.first().copy(weeks = originalWeeks)
        courseEditorSingleDestinationWeek(original, replacement, sourceWeek)
    } ?: sourceWeek.takeIf { weekdaysChanged }
    return destination?.let { CourseEditorWeekScope(occurrences, it) }
}

internal fun courseEditorOccurrenceLabel(
    course: CourseEntity,
    week: Int,
    config: ScheduleConfigEntity,
    resources: Resources? = null
): String {
    val date = scheduleWeekStartDate(config, week)
        .plusDays(com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset(config, course.weekday))
    return if (resources != null) {
        "${resources.getString(R.string.home_week_number, week)} · ${resources.weekdayName(course.weekday)} · $date"
    } else {
        "第${week}周 · 周${weekdayLabel(course.weekday)} · $date"
    }
}

internal fun courseEditorScopeDescription(
    courses: List<CourseEntity>,
    config: ScheduleConfigEntity,
    resources: Resources? = null
): String = courses.groupBy(CourseEntity::weekday).toSortedMap().entries.joinToString("\n") { (weekday, entries) ->
    val weeks = entries.flatMap { course ->
        course.weeks.filter { courseEditorHasOccurrence(course, it) }
    }.distinct().sorted()
    val separator = resources?.getString(R.string.list_separator) ?: "、"
    val dates = weeks.joinToString(separator) { week ->
        scheduleWeekStartDate(config, week).plusDays(com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset(config, weekday)).toString()
    }
    if (resources != null) {
        "${resources.weekdayName(weekday)} · ${resources.weeksLabel(weeks)}" +
            if (dates.isEmpty()) resources.getString(R.string.course_no_valid_occurrence) else "\n$dates"
    } else {
        "周${weekdayLabel(weekday)} · ${compactWeekSelectionLabel(weeks)}" +
            if (dates.isEmpty()) "（没有有效排课）" else "\n$dates"
    }
}

/** Apply-all includes weekly fragments whose only differing course detail is the exact clock range. */
internal fun courseApplyAllScope(
    original: CourseEntity,
    edited: CourseEntity,
    courses: List<CourseEntity>
): CourseApplyAllScope {
    val changingClock = original.customStartTime != edited.customStartTime ||
        original.customEndTime != edited.customEndTime ||
        original.customPeriodTimes != edited.customPeriodTimes
    val candidates = (courses + original).filter { candidate ->
        candidate.scheduleId == original.scheduleId &&
            candidate.itemType == original.itemType &&
            candidate.name.trim() == original.name.trim() &&
            candidate.teacher.orEmpty().trim() == original.teacher.orEmpty().trim() &&
            candidate.location.orEmpty().trim() == original.location.orEmpty().trim() &&
            candidate.weekday == original.weekday &&
            candidate.periods.distinct().sorted() == original.periods.distinct().sorted() &&
            candidate.weekParity == original.weekParity &&
            candidate.note.orEmpty().trim() == original.note.orEmpty().trim() &&
            candidate.customColorArgb == original.customColorArgb &&
            candidate.reminderEnabled == original.reminderEnabled &&
            candidate.reminderLeadMinutes == original.reminderLeadMinutes &&
            (changingClock || (
                candidate.customStartTime == original.customStartTime &&
                    candidate.customEndTime == original.customEndTime &&
                    candidate.customPeriodTimes == original.customPeriodTimes
            ))
    }.distinctBy(CourseEntity::id)
    val originals = buildList {
        add(original)
        val coveredWeeks = original.weeks.toMutableSet()
        candidates.sortedBy(CourseEntity::id).forEach { candidate ->
            if (candidate.id != original.id && candidate.weeks.none(coveredWeeks::contains)) {
                add(candidate)
                coveredWeeks.addAll(candidate.weeks)
            }
        }
    }
    return CourseApplyAllScope(
        originals = originals,
        edited = edited.copy(weeks = originals.flatMap(CourseEntity::weeks).distinct().sorted())
    )
}

internal fun excludedWeeksInsideCourseRange(course: CourseEntity?): Set<Int> {
    val weeks = course?.weeks?.distinct()?.sorted().orEmpty()
    if (weeks.size < 2) return emptySet()
    return (weeks.first()..weeks.last()).filterNot(weeks.toHashSet()::contains).toSet()
}

internal fun weeksInEditorRange(
    start: Int,
    end: Int,
    excludedWeeks: Set<Int>
): List<Int> {
    if (start > end) return emptyList()
    return (start..end).filterNot(excludedWeeks::contains)
}

internal fun compactWeekSelectionLabel(weeks: List<Int>): String =
    com.xiaomanjun.sleepdownschedule.domain.schedule.compactWeeksLabel(weeks)

internal fun courseEditorDraft(
    courses: List<CourseEntity>,
    periodValues: List<Int>,
    totalWeeks: Int
) : CourseEditorDraft {
    val course = courses.firstOrNull()
    // Existing records retain their weeks even after the term is shortened.
    // A whole-term default belongs only to a genuinely new course.
    val storedWeeks = if (courses.isEmpty()) (1..totalWeeks.coerceAtLeast(1)).toSet()
        else courses.flatMap(CourseEntity::weeks).filter { it > 0 }.toSet()
    val activeWeeks = when (course?.weekParity ?: WeekParity.ALL) {
        WeekParity.ALL -> storedWeeks
        WeekParity.ODD -> storedWeeks.filterTo(linkedSetOf()) { it % 2 == 1 }
        WeekParity.EVEN -> storedWeeks.filterTo(linkedSetOf()) { it % 2 == 0 }
    }
    val selectionMode = inferCourseWeekSelectionMode(activeWeeks)
    return CourseEditorDraft(
        name = course?.name.orEmpty(),
        teacher = course?.teacher.orEmpty(),
        location = course?.location.orEmpty(),
        weekdays = courses.map(CourseEntity::weekday).filter { it in 1..7 }.toSet().ifEmpty { setOf(1) },
        periodStart = course?.periods?.minOrNull() ?: (periodValues.firstOrNull() ?: 1),
        periodEnd = course?.periods?.maxOrNull() ?: (periodValues.firstOrNull() ?: 1),
        customStartTime = course?.customStartTime,
        customEndTime = course?.customEndTime,
        customPeriodTimes = course?.customPeriodTimes,
        customColorArgb = course?.customColorArgb,
        weeks = activeWeeks,
        parity = selectionMode.toWeekParity(),
        note = course?.note.orEmpty(),
        independentPeriodSchemeId = course?.independentPeriodSchemeId,
        credit = course?.credit?.toString().orEmpty(),
        itemType = course?.itemType ?: CourseItemType.COURSE,
        externalKey = course?.externalKey,
        reminderEnabled = course?.reminderEnabled ?: true,
        reminderLeadMinutes = course?.reminderLeadMinutes
    )
}

internal fun courseEditorCopyDraft(
    source: CourseEntity,
    periodValues: List<Int>,
    totalWeeks: Int
): CourseEditorDraft = courseEditorDraft(listOf(source), periodValues, totalWeeks)
    .copy(weekdays = emptySet(), periodStart = 0, periodEnd = 0,
        customStartTime = null, customEndTime = null, customPeriodTimes = null, independentPeriodSchemeId = null)

internal fun courseEditorOriginalForWeekday(
    originals: List<CourseEntity>,
    weekday: Int,
    selectedWeekdayCount: Int
): CourseEntity? = originals
    .filter { it.weekday == weekday }
    .minByOrNull(CourseEntity::id)
    ?: originals.singleOrNull().takeIf { selectedWeekdayCount == 1 }

internal fun CourseEditorDraft.toCourses(
    originals: List<CourseEntity>,
    periodValues: List<Int>,
    allowCustomColorOverride: Boolean
): List<CourseEntity> {
    val originalWeekdays = originals.map(CourseEntity::weekday).toSet()
    val originalWeeks = originals.flatMap { original ->
        original.weeks.filter { parityMatches(original.weekParity, it) }
    }.toSet()
    val keepOriginalDistribution = weekdays == originalWeekdays && weeks == originalWeeks
    val originalsByWeekday = originals.groupBy(CourseEntity::weekday)
    val selectedPeriods = if (customLessonTimesEdited) parseCoursePeriodTimes(customPeriodTimes).map { it.index }
        else periodValues.filter { it in periodStart..periodEnd }
    return weekdays.sorted().mapNotNull { weekday ->
        val weekdayOriginals = originalsByWeekday[weekday].orEmpty()
        val original = courseEditorOriginalForWeekday(originals, weekday, weekdays.size)
        val periods = if (customStartTime != null && customPeriodTimes.isNullOrBlank()) original?.periods.orEmpty() else original?.periods?.takeIf {
            !customLessonTimesEdited && !periodRangeEdited &&
            it.minOrNull() == periodStart && it.maxOrNull() == periodEnd
        } ?: selectedPeriods
        val timingUnchanged = original != null && original.periods == periods &&
            original.customStartTime == customStartTime && original.customEndTime == customEndTime &&
            original.customPeriodTimes == customPeriodTimes && original.independentPeriodSchemeId == independentPeriodSchemeId
        val targetWeeks = if (keepOriginalDistribution && originals.isNotEmpty()) {
            weekdayOriginals.flatMap(CourseEntity::weeks).distinct().sorted()
        } else {
            weeks.distinct().sorted()
        }
        if (targetWeeks.isEmpty()) return@mapNotNull null
        val isSpecial = itemType != CourseItemType.COURSE
        CourseEntity(
            id = original?.id ?: 0,
            name = name.trim(),
            teacher = if (isSpecial) null else teacher.trim().ifBlank { null },
            location = location.trim().ifBlank { null },
            weekday = weekday,
            periods = periods,
            weeks = targetWeeks,
            weekParity = if (keepOriginalDistribution) original?.weekParity ?: parity else parity,
            note = note.trim().ifBlank { null },
            customStartTime = customStartTime,
            customEndTime = customEndTime,
            originalPeriodTimes = original?.originalPeriodTimes?.takeIf { timingUnchanged },
            customPeriodTimes = customPeriodTimes?.takeIf {
                customLessonTimesEdited || (original?.independentPeriodSchemeId != null && independentPeriodSchemeId == null) ||
                    (original?.periods == periods && original.customStartTime == customStartTime &&
                    original.customEndTime == customEndTime)
            },
            customColorArgb = if (allowCustomColorOverride) {
                customColorArgb
            } else {
                original?.customColorArgb ?: originals.firstOrNull()?.customColorArgb
            },
            scheduleId = original?.scheduleId ?: originals.firstOrNull()?.scheduleId ?: 0,
            independentPeriodSchemeId = independentPeriodSchemeId,
            credit = if (isSpecial) null else credit.toFloatOrNull(),
            timingReviewReason = original?.timingReviewReason?.takeIf { timingUnchanged && !timingSelectionEdited },
            legacyTimingSourceJson = original?.legacyTimingSourceJson,
            sourcePaletteIndex = original?.sourcePaletteIndex,
            itemType = itemType,
            externalKey = externalKey ?: original?.externalKey,
            reminderEnabled = if (itemType == CourseItemType.TODO) reminderEnabled else original?.reminderEnabled ?: true,
            reminderLeadMinutes = if (itemType == CourseItemType.TODO) reminderLeadMinutes else original?.reminderLeadMinutes
        )
    }
}
