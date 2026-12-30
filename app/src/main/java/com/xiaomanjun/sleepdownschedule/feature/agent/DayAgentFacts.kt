package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment
import com.xiaomanjun.sleepdownschedule.domain.schedule.adjustedTeachingWeekForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseEndTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseStartTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.derivedScheduleTermState
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.domain.schedule.resolveTimetable
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleCalendarWeekStart
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleTermStatusDescription
import com.xiaomanjun.sleepdownschedule.domain.schedule.followsTeachingCalendar
import com.xiaomanjun.sleepdownschedule.domain.schedule.occurrenceDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.teachingDateForSchedule
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeMode
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleTermState
import com.xiaomanjun.sleepdownschedule.model.TimetableCatalog
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

data class AgentWeatherSnapshot(
    val summary: String,
    val temperature: Int,
    val apparentTemperature: Int,
    val precipitationProbability: Int,
    val windSpeed: Int,
    val fetchedAt: Long
) {
    val hasAlert: Boolean
        get() = precipitationProbability >= 60 || temperature >= 35 || temperature <= 5 || windSpeed >= 35
}

data class AgentCourseSlot(
    val course: CourseEntity,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val originalDate: LocalDate? = null,
    val teachingWeek: Int? = null
)

data class DayAgentFacts(
    val date: LocalDate,
    val now: LocalDateTime,
    val today: List<AgentCourseSlot>,
    val tomorrow: List<AgentCourseSlot>,
    val week: List<AgentCourseSlot>,
    val weather: AgentWeatherSnapshot?,
    val sourceHash: String,
    val periodDefinitions: List<PeriodEntity> = emptyList(),
    val totalWeeks: Int = 20,
    val termStartDate: String? = null,
    val scheduleId: Int = 1,
    val currentWeek: Int = 1,
    val termState: ScheduleTermState = ScheduleTermState.MANUAL,
    val termStatus: String = "手动设置 · 第 1 周",
    val settingSnapshot: Map<String, String> = emptyMap(),
    val semesterCourses: List<CourseEntity> = emptyList(),
    val periodSchemes: List<AgentPeriodSchemeSnapshot> = emptyList(),
    val activePeriodSchemeId: Long? = null,
    val currentTeachingDate: LocalDate? = date,
    val currentTeachingWeek: Int = currentWeek,
    val todayIsAdjusted: Boolean = false,
    /** Current 调休/补课 table for the active schedule, decoded from `scheduleAdjustmentsJson`. */
    val scheduleAdjustments: List<ScheduleAdjustment> = emptyList(),
    /** All schedules the app knows about, used to validate switch/delete targets. */
    val schedules: List<AgentScheduleSummary> = emptyList(),
    /** Device wall-clock zone captured with [now] for deterministic relative-date answers. */
    val timeZoneId: String = ZoneId.systemDefault().id,
    val utcOffset: String = now.atZone(ZoneId.systemDefault()).offset.id,
    val weekStartsOnSunday: Boolean = false,
    /** Read-only snapshot of locally cached Campus Life data (never contains credentials). */
    val campus: AgentCampusSnapshot = AgentCampusSnapshot()
)

data class AgentCampusSnapshot(
    val packId: String? = null,
    val examsUpdatedAt: Long = 0L,
    val gradesUpdatedAt: Long = 0L,
    val creditsUpdatedAt: Long = 0L,
    val timetableUpdatedAt: Long = 0L,
    val timetableIntervalHours: Int = 0,
    val timetableTargetScheduleId: Int? = null,
    val timetableLastAdded: Int = 0,
    val timetableLastRemoved: Int = 0,
    val timetableLastChanged: Int = 0,
    val timetableLastTotal: Int = 0,
    val exams: List<CampusExamEntry> = emptyList(),
    val grades: List<CampusRecord> = emptyList(),
    val credits: List<CampusRecord> = emptyList()
)

internal fun loadAgentCampusSnapshot(context: android.content.Context): AgentCampusSnapshot {
    val meta = CampusCacheStore.loadMeta(context)
    val selected = meta.selectedPackId?.takeIf { it.isNotBlank() }
    val examsCache = CampusCacheStore.loadExams(context).takeIf { selected != null && it.packId == selected }
    val gradesCache = CampusCacheStore.loadGrades(context).takeIf { selected != null && it.packId == selected }
    val creditsCache = CampusCacheStore.loadCredits(context).takeIf { selected != null && it.packId == selected }
    return AgentCampusSnapshot(
        packId = selected,
        examsUpdatedAt = examsCache?.updatedAt ?: 0L,
        gradesUpdatedAt = gradesCache?.updatedAt ?: 0L,
        creditsUpdatedAt = creditsCache?.updatedAt ?: 0L,
        timetableUpdatedAt = meta.update.lastUpdatedAt,
        timetableIntervalHours = meta.update.intervalHours,
        timetableTargetScheduleId = meta.update.targetScheduleId,
        timetableLastAdded = meta.update.lastAdded,
        timetableLastRemoved = meta.update.lastRemoved,
        timetableLastChanged = meta.update.lastChanged,
        timetableLastTotal = meta.update.lastTotal,
        exams = examsCache?.exams.orEmpty(),
        grades = gradesCache?.records.orEmpty(),
        credits = creditsCache?.records.orEmpty()
    )
}

/** Minimal schedule descriptor exposed to the agent for multi-schedule actions. */
data class AgentScheduleSummary(
    val id: Int,
    val name: String,
    val isActive: Boolean
)

data class AgentPeriodSchemeSnapshot(
    val id: Long,
    val name: String,
    val mode: PeriodSchemeMode,
    val isActive: Boolean,
    val classDurationMinutes: Int,
    val breakDurationMinutes: Int,
    val morningStartTime: String,
    val noonStartTime: String,
    val afternoonStartTime: String,
    val eveningStartTime: String,
    val specialBreaks: Map<Int, Int>,
    val overriddenPeriods: Set<Int>,
    val times: List<PeriodSchemeTimeEntity>
)

fun buildDayAgentFacts(
    courses: List<CourseEntity>,
    periods: List<PeriodEntity>,
    config: ScheduleConfigEntity,
    date: LocalDate,
    weather: AgentWeatherSnapshot?,
    scheduleName: String? = null,
    now: LocalDateTime = LocalDateTime.now(),
    settingContext: android.content.Context? = null,
    schedules: List<AgentScheduleSummary> = emptyList(),
    timetableCatalog: TimetableCatalog = TimetableCatalog(),
    campus: AgentCampusSnapshot = AgentCampusSnapshot()
): DayAgentFacts {
    val scheduleCourses = courses.filter { it.scheduleId == config.id }
    val schedulePeriods = periods.filter { it.scheduleId == config.id }
    val termState = derivedScheduleTermState(config, date)
    val termStatus = scheduleTermStatusDescription(config, date)
    val currentTeachingDate = teachingDateForSchedule(config, date)
    val currentWeek = effectiveCurrentWeek(config, date)
    val currentTeachingWeek = if (currentTeachingDate != null && currentTeachingDate != date)
        adjustedTeachingWeekForDate(config, currentTeachingDate)
            ?: effectiveCurrentWeek(config, date) else effectiveCurrentWeek(config, date)
    val schedule = AppState(config = config, courses = scheduleCourses, periods = schedulePeriods,
        timetableCatalog = timetableCatalog)
    fun slotsFor(targetDate: LocalDate): List<AgentCourseSlot> {
        val day = occurrenceDate(config, targetDate)
        val dayPeriods = resolveTimetable(config, schedulePeriods, timetableCatalog, targetDate)
            .periods.ifEmpty { schedulePeriods }
        return coursesForDate(schedule, targetDate)
            .mapNotNull { course ->
                val start = courseStartTime(course, dayPeriods)
                val end = courseEndTime(course, dayPeriods)
                if (start == null || end == null) null else AgentCourseSlot(course, targetDate, start, end,
                    day.teachingDate?.takeIf { course.followsTeachingCalendar && it != targetDate },
                    day.weekFor(course) ?: return@mapNotNull null)
            }
    }
    val weekStart = scheduleCalendarWeekStart(config, date)
    val days = (0L..6L).associate { offset ->
        val day = weekStart.plusDays(offset)
        day to slotsFor(day)
    }
    val week = days.values.flatten()
    val today = days.getValue(date)
    val tomorrow = days[date.plusDays(1)] ?: slotsFor(date.plusDays(1))
    val settingsSnapshot = AgentSettingRegistry.snapshot(config, scheduleName, settingContext, date)
    val source = buildString {
        append(config).append('|').append(settingsSnapshot.toSortedMap()).append('|')
        append(scheduleCourses.sortedBy { it.id }).append('|').append(schedulePeriods.sortedBy { it.periodIndex })
        append('|').append(schedules.sortedBy { it.id }).append('|').append(weather).append('|')
        append(config.id).append('|').append(date).append('|').append(termState).append(':')
            .append(currentWeek).append('|').append(config.scheduleAdjustmentsJson).append('|')
        (week + tomorrow).forEach { slot ->
            append(slot.date).append(':').append(slot.course.id).append(':').append(slot.course.name).append(':')
            append(slot.start).append('-').append(slot.end).append(':')
            append(slot.course.location.orEmpty()).append('|')
        }
        if (campus.packId != null || campus.exams.isNotEmpty() || campus.grades.isNotEmpty() || campus.credits.isNotEmpty()) {
            append(campus.packId.orEmpty()).append(':')
                .append(campus.examsUpdatedAt).append(':').append(campus.exams.size).append(':')
                .append(campus.gradesUpdatedAt).append(':').append(campus.grades.size).append(':')
                .append(campus.creditsUpdatedAt).append(':').append(campus.credits.size).append(':')
                .append(campus.timetableUpdatedAt).append(':').append(campus.timetableLastTotal).append('|')
        }
    }
    return DayAgentFacts(
        date = date,
        now = now,
        today = today,
        tomorrow = tomorrow,
        week = week,
        weather = weather,
        sourceHash = source.sha256(),
        periodDefinitions = schedulePeriods.sortedBy { it.periodIndex },
        totalWeeks = config.totalWeeks,
        termStartDate = config.termStartDate,
        weekStartsOnSunday = config.weekStartsOnSunday,
        scheduleId = config.id,
        currentWeek = currentWeek,
        currentTeachingDate = currentTeachingDate,
        currentTeachingWeek = currentTeachingWeek,
        todayIsAdjusted = currentTeachingDate != date,
        termState = termState,
        termStatus = termStatus,
        settingSnapshot = settingsSnapshot,
        semesterCourses = scheduleCourses
            .sortedWith(compareBy<CourseEntity> { it.name }.thenBy { it.weekday }.thenBy { it.periods.minOrNull() ?: Int.MAX_VALUE }),
        scheduleAdjustments = runCatching {
            decodeScheduleAdjustments(config.scheduleAdjustmentsJson)
        }.getOrDefault(emptyList()),
        schedules = schedules,
        campus = campus
    )
}

private fun String.sha256(): String = MessageDigest.getInstance("SHA-256")
    .digest(toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(it) }
