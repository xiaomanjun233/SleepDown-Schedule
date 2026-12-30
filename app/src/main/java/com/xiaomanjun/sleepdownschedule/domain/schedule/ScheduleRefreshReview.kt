package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.*
import kotlinx.serialization.Serializable
import java.security.MessageDigest

/** Persisted pending review, independent of transient grid projections and database row identity. */
@Serializable
internal data class RefreshCourse(
    val id: Long = 0,
    val name: String,
    val teacher: String?,
    val location: String?,
    val weekday: Int,
    val periods: List<Int>,
    val weeks: List<Int>,
    val parity: String,
    val note: String?,
    val start: String?,
    val end: String?,
    val periodTimes: String?,
    val originalTimes: String?,
    val color: Long?,
    val independentPeriodSchemeId: Long? = null,
    val credit: Float? = null,
    val timingReviewReason: String? = null,
    val legacyTimingSourceJson: String? = null,
    val sourcePaletteIndex: Int? = null
) {
    fun entity(scheduleId: Int) = CourseEntity(id = id, name = name, teacher = teacher,
        location = location, weekday = weekday, periods = periods, weeks = weeks,
        weekParity = WeekParity.valueOf(parity), note = note, customStartTime = start,
        customEndTime = end, customPeriodTimes = periodTimes, originalPeriodTimes = originalTimes,
        customColorArgb = color, scheduleId = scheduleId,
        independentPeriodSchemeId = independentPeriodSchemeId, credit = credit,
        timingReviewReason = timingReviewReason, legacyTimingSourceJson = legacyTimingSourceJson,
        sourcePaletteIndex = sourcePaletteIndex)

    fun contentKey() = copy(id = 0, color = null, name = name.trim(),
        teacher = teacher.orEmpty().trim(), location = location.orEmpty().trim(), note = note.orEmpty().trim(),
        periods = periods.distinct().sorted(), weeks = effectiveWeeks(), parity = WeekParity.ALL.name)

    fun effectiveWeeks(): List<Int> {
        val weekParity = WeekParity.valueOf(parity)
        return weeks.filter { it > 0 && parityMatches(weekParity, it) }.distinct().sorted()
    }

    companion object {
        fun from(course: CourseEntity): RefreshCourse = course.originalArrangement().let {
            RefreshCourse(it.id, it.name, it.teacher, it.location, it.weekday, it.periods, it.weeks,
                it.weekParity.name, it.note, it.customStartTime, it.customEndTime,
                it.customPeriodTimes, it.originalPeriodTimes, it.customColorArgb,
                it.independentPeriodSchemeId, it.credit, it.timingReviewReason, it.legacyTimingSourceJson, it.sourcePaletteIndex)
        }
    }
}

@Serializable
internal data class RefreshTerm(val totalWeeks: Int, val startDate: String?) {
    companion object {
        fun from(config: ScheduleConfigEntity) = RefreshTerm(config.totalWeeks, config.termStartDate)
    }
}

internal data class RefreshDifference(
    val before: RefreshCourse?,
    val after: RefreshCourse?,
    // Splitting one stored row: keep its unchanged weeks under its original ID.
    val retainedWeeks: List<Int> = emptyList()
) {
    val displayedBefore: RefreshCourse? get() = if (retainedWeeks.isEmpty()) before
        else before?.copy(weeks = requireNotNull(after).weeks)
}

/** A reviewed row can outlive the bells it was fetched against. Validate only incoming changes. */
internal fun validateRefreshedCourse(
    course: CourseEntity,
    config: ScheduleConfigEntity,
    periods: List<PeriodEntity>,
    catalog: TimetableCatalog,
) {
    normalizeCourseClock(course.customStartTime, course.customEndTime, course.customPeriodTimes, course.periods)
    val weeks = course.weeks.filter { parityMatches(course.weekParity, it) }
    require(course.weekday in 1..7 && weeks.isNotEmpty() && weeks.all { it > 0 }) { "课程星期或周次无效" }
    // Only date rules can change the selected bells between occurrences.
    val weeksToCheck = if (config.activeTimetableComboId == null) weeks.take(1) else weeks
    for (week in weeksToCheck) {
        val date = scheduleWeekStartDate(config, week).plusDays(scheduleWeekdayOffset(config, course.weekday))
        val occurrence = resolveCourseOccurrence(course, config, periods, catalog, date)
        require(occurrence.reviewReason == null) { occurrence.reviewReason.orEmpty() }
    }
}

/** Align a school row spanning several disjoint local week ranges before matching by slot.
 * Keep local IDs and colors per range: a longer last lesson replaces only that week's short lesson.
 * Overlapping lessons or partial coverage don't establish a unique correspondence. */
private fun alignRefreshWeeks(
    old: MutableList<RefreshCourse>,
    fresh: MutableList<RefreshCourse>,
    changes: MutableList<RefreshDifference>
) {
    fun identity(row: RefreshCourse) = listOf(row.name.trim(), row.weekday,
        row.teacher.orEmpty().trim(), row.location.orEmpty().trim())
    val local = old.groupBy(::identity)
    val incoming = fresh.groupBy(::identity)
    for ((key, rows) in local) {
        val next = incoming[key] ?: continue
        val merging = rows.size > 1 && next.size == 1
        if (!merging && !(rows.size == 1 && next.size > 1)) continue
        val whole = if (merging) next.single() else rows.single()
        val parts = if (merging) rows else next
        if (whole.parity != WeekParity.ALL.name || whole.periods.isEmpty() ||
            parts.any { it.parity != whole.parity || it.weeks.isEmpty() || it.periods.none(whole.periods::contains) }) continue
        val weeks = parts.flatMap { it.weeks }
        if (weeks.size != weeks.toSet().size || weeks.toSet() != whole.weeks.toSet()) continue

        val base = whole.contentKey()
        val changed = parts.filter { it.contentKey().copy(weeks = base.weeks) != base }
        if (changed.size > 1) continue
        if (changed.isNotEmpty()) {
            val exception = changed.single()
            val slice = whole.copy(weeks = exception.weeks)
            changes += if (merging) RefreshDifference(exception, slice)
            else RefreshDifference(whole, exception, retainedWeeks = whole.weeks - exception.weeks.toSet())
        }
        old.removeAll(rows.toSet())
        fresh.removeAll(next.toSet())
    }
}

/** Match exact contents first, then only unambiguous pairs. Repeated lessons never pair arbitrarily. */
internal fun refreshDifferences(
    before: List<RefreshCourse>,
    after: List<RefreshCourse>,
    allowRemovals: Boolean = true,
): List<RefreshDifference> {
    // Consume exact duplicates once. Avoid repeatedly sorting weeks and periods for every pair.
    val available = mutableMapOf<RefreshCourse, ArrayDeque<Int>>()
    after.forEachIndexed { index, row -> available.getOrPut(row.contentKey()) { ArrayDeque() }.addLast(index) }
    val matched = BooleanArray(after.size)
    val old = before.filterTo(mutableListOf()) { row ->
        val match = available[row.contentKey()]?.removeFirstOrNull()
        if (match != null) matched[match] = true
        match == null
    }
    val fresh = after.filterIndexedTo(mutableListOf()) { index, _ -> !matched[index] }
    val result = mutableListOf<RefreshDifference>()
    alignRefreshWeeks(old, fresh, result)
    fun addPaired(previous: RefreshCourse, incoming: RefreshCourse) {
        if (allowRemovals) {
            result += RefreshDifference(previous, incoming)
            return
        }
        val beforeWeeks = previous.effectiveWeeks()
        val afterWeeks = incoming.effectiveWeeks()
        val missingWeeks = beforeWeeks - afterWeeks.toSet()
        if (missingWeeks.isEmpty()) {
            result += RefreshDifference(previous, incoming)
            return
        }
        val combinedWeeks = (afterWeeks + missingWeeks).distinct().sorted()
        val protectedIncoming = incoming.copy(weeks = combinedWeeks, parity = WeekParity.ALL.name)
        val sameNonWeekContent = protectedIncoming.contentKey().copy(weeks = emptyList(), parity = "") ==
            previous.contentKey().copy(weeks = emptyList(), parity = "")
        if (!sameNonWeekContent || combinedWeeks != beforeWeeks) {
            result += RefreshDifference(previous, protectedIncoming)
        }
    }
    fun pairUnique(key: (RefreshCourse) -> Any) {
        val oldGroups = old.groupBy(key)
        val newGroups = fresh.groupBy(key)
        oldGroups.forEach { (identity, rows) ->
            val incoming = newGroups[identity]
            if (rows.size == 1 && incoming?.size == 1) {
                addPaired(rows.single(), incoming.single())
                old.remove(rows.single()); fresh.remove(incoming.single())
            }
        }
    }
    pairUnique { listOf(it.name.trim(), it.weekday, it.periods.sorted()) }
    pairUnique { it.name.trim() }
    if (allowRemovals) {
        result += old.map { RefreshDifference(it, null) }
    }
    result += fresh.map { RefreshDifference(null, it) }
    return result
}

internal fun mergeReviewedRefresh(
    before: List<RefreshCourse>,
    differences: List<RefreshDifference>,
    useIncoming: Set<Int>,
    allowRemovals: Boolean = true,
): List<RefreshCourse> {
    require(useIncoming.all { it in differences.indices }) { "课表差异选择已失效，请重新核对" }
    if (useIncoming.isEmpty()) return before
    val selected = differences.filterIndexed { index, _ -> index in useIncoming }
    if (!allowRemovals) {
        require(selected.none { it.before != null && it.after == null }) { "课表解析不完整，已禁止据此删除课程" }
        selected.forEach { change ->
            val previous = change.before ?: return@forEach
            val beforeWeeks = previous.effectiveWeeks().toSet()
            val afterWeeks = buildSet {
                if (change.retainedWeeks.isNotEmpty()) {
                    addAll(previous.copy(weeks = change.retainedWeeks).effectiveWeeks())
                }
                change.after?.let { addAll(it.effectiveWeeks()) }
            }
            require(afterWeeks.containsAll(beforeWeeks)) { "课表解析不完整，已禁止据此缩短课程周次" }
        }
    }
    val replacedIds = selected.mapNotNull { it.before?.id }.toSet()
    return buildList {
        addAll(before.filterNot { it.id in replacedIds })
        for (change in selected) {
            val previous = change.before
            if (change.retainedWeeks.isNotEmpty()) {
                add(requireNotNull(previous).copy(weeks = change.retainedWeeks))
            }
            change.after?.let { row ->
                add(row.copy(
                    id = if (change.retainedWeeks.isEmpty()) previous?.id ?: 0 else 0,
                    color = previous?.color ?: row.color
                ))
            }
        }
    }
}

/** Ignore appearance changes, but protect clocks, date rules, teaching weeks and adjustments during review. */
internal fun refreshTimingKey(
    config: ScheduleConfigEntity,
    periods: List<PeriodEntity>,
    catalog: TimetableCatalog = TimetableCatalog(),
): String {
    val combo = catalog.combos.firstOrNull { it.id == config.activeTimetableComboId }
    val rules = if (combo == null) emptyList()
        else catalog.rules.filter { it.comboId == combo.id }.sortedBy { it.position }
    val usedSchemeIds = buildSet {
        config.activePeriodSchemeId?.let(this::add)
        combo?.let { add(it.baseSchemeId) }
        rules.forEach { add(it.schemeId) }
    }
    val schemeTimes = catalog.times
        .filter { it.schemeId in usedSchemeIds }
        .sortedWith(compareBy({ it.schemeId }, { it.periodIndex }))
        .map { listOf(it.schemeId, it.periodIndex, it.startTime, it.endTime, it.alias.orEmpty()) }
    return refreshDigest(listOf(
        config.totalWeeks,
        config.termStartDate,
        config.weekStartsOnSunday,
        config.periodAlignmentMode,
        config.scheduleAdjustmentsJson,
        config.activePeriodSchemeId,
        config.activeTimetableComboId,
        combo?.baseSchemeId,
        rules.map { listOf(it.position, it.schemeId, it.startDate, it.endDate) },
        schemeTimes,
        periods.sortedBy { it.periodIndex }.map { listOf(it.periodIndex, it.startTime, it.endTime, it.alias.orEmpty()) },
    ).toString())
}

internal fun refreshDigest(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

/**
 * Full version fingerprint for import overwrite confirmation: captures term rules, normalized
 * adjustments, active timetable/periods, and every course/exam/todo row in the target schedule.
 */
fun importOverwriteVersion(
    config: ScheduleConfigEntity,
    periods: List<PeriodEntity>,
    courses: List<CourseEntity>,
    catalog: TimetableCatalog = TimetableCatalog(),
): String {
    val normalizedAdjustments = encodeScheduleAdjustments(decodeScheduleAdjustments(config.scheduleAdjustmentsJson))
    val normalizedCourses = courses
        .map { it.originalArrangement() }
        .sortedBy { it.id }
        .map { c ->
            listOf(
                c.id, c.name, c.teacher.orEmpty(), c.location.orEmpty(), c.weekday,
                c.periods.distinct().sorted(), c.weeks.distinct().sorted(), c.weekParity.name,
                c.note.orEmpty(), c.customStartTime.orEmpty(), c.customEndTime.orEmpty(),
                c.customPeriodTimes.orEmpty(), c.originalPeriodTimes.orEmpty(),
                c.independentPeriodSchemeId, c.itemType.name, c.externalKey.orEmpty(),
                c.reminderEnabled, c.reminderLeadMinutes, c.credit, c.customColorArgb,
            )
        }
    return refreshDigest(
        listOf(
            config.id,
            config.currentWeek,
            normalizedAdjustments,
            refreshTimingKey(config.copy(scheduleAdjustmentsJson = normalizedAdjustments), periods, catalog),
            normalizedCourses,
        ).toString()
    )
}

internal class ScheduleRefreshStaleException : IllegalStateException("课表在核对期间有新修改，已重新生成差异，请再次选择")
