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
    val draft = ImportDraft(config, periods, courses).withTimetableCatalog(catalog)
    return CanonicalScheduleJson.encode(draft).also { encoded ->
        val restored = CanonicalScheduleJson.decode(encoded, defaultConfig(config.id))
        require(restored.courses.size == courses.size) { "分享课表校验失败：日程数量不一致" }
        require(
            com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(restored.config.scheduleAdjustmentsJson) ==
                com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(config.scheduleAdjustmentsJson)
        ) { "分享课表校验失败：调休安排不一致" }
        restored.courses.zip(courses).forEach { (actual, expected) ->
            require(
                actual.itemType == expected.itemType &&
                    actual.reminderEnabled == expected.reminderEnabled &&
                    actual.reminderLeadMinutes == expected.reminderLeadMinutes
            ) { "分享课表校验失败：日程类型或提醒设置不一致" }
        }
    }
}
