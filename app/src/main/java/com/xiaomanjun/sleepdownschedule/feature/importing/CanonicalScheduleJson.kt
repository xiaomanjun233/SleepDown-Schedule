package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.model.*
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.CanonicalScheduleJson

/** Map Room identities into document-local references before sharing or editing a snapshot. */
internal fun ImportDraft.withTimetableCatalog(catalog: TimetableCatalog): ImportDraft {
    val ids = courses.mapNotNull { it.independentPeriodSchemeId?.takeIf { id -> id > 0 } }.distinct()
    if (ids.isEmpty() && config.activeTimetableComboId == null) return this
    fun template(id: Long, start: String? = null, end: String? = null): ImportedTimetable {
        val scheme = requireNotNull(catalog.schemes.firstOrNull { it.id == id }) { "课程引用的作息不存在" }
        val times = catalog.times.filter { it.schemeId == id }.sortedBy { it.periodIndex }
        require(times.isNotEmpty()) { "课程引用的作息没有时间" }
        return ImportedTimetable(scheme.name, times.map { PeriodEntity(it.periodIndex,it.startTime,it.endTime,config.id,it.alias) },
            start,end,scheme.classDurationMinutes,scheme.breakDurationMinutes)
    }
    val offset = timetablePlan.independentTimetables.size
    val mapping = ids.mapIndexed { index, id -> id to -(offset + index + 1).toLong() }.toMap()
    val combo = config.activeTimetableComboId?.let { id -> requireNotNull(catalog.combos.firstOrNull { it.id == id }) { "组合作息不存在" } }
    val dateTables = if (combo == null) timetablePlan.dateTimetables else catalog.rules.filter { it.comboId == combo.id }
        .sortedBy { it.position }.map { template(it.schemeId,it.startDate,it.endDate) }
    return copy(courses = courses.map { course -> course.copy(independentPeriodSchemeId = mapping[course.independentPeriodSchemeId] ?: course.independentPeriodSchemeId) },
        timetablePlan = ImportedTimetablePlan(combo?.name ?: timetablePlan.comboName,dateTables,
            timetablePlan.independentTimetables + ids.map { template(it) }))
}

fun buildCanonicalScheduleJson(config: ScheduleConfigEntity, periods: List<PeriodEntity>, courses: List<CourseEntity>,
    catalog: TimetableCatalog): String {
    require(courses.none { it.timingReviewReason != null }) { "请先确认待处理课程的时间，再分享课表" }
    return CanonicalScheduleJson.encode(ImportDraft(config,periods,courses).withTimetableCatalog(catalog))
        .also { CanonicalScheduleJson.decode(it,config) }
}
