package com.xiaomanjun.sleepdownschedule.feature.reminder

import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateKind
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdatePayload
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateSegment
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseEndTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseReminderSessions
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseStartTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeSegments
import com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.resolveTimetable
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Course clocks and payload selection shared by alarm scheduling and immediate recovery. */
internal object ReminderPlan {
    const val HORIZON_DAYS = 8L
    internal const val STANDARD_EARLY_TOLERANCE_MILLIS = 30_000L
    private const val EVENT_COURSE = "course"
    private const val EVENT_TOMORROW = "tomorrow"

    data class Alarm(val trigger: Long, val requestCode: Int, val payload: LiveUpdatePayload, val event: String)

    private data class Day(val date: LocalDate, val periods: List<PeriodEntity>, val courses: List<CourseEntity>)
    private data class TomorrowReminder(val trigger: Long, val payload: LiveUpdatePayload)

    private fun AppState.day(date: LocalDate): Day = Day(
        date,
        resolveTimetable(config, periods, timetableCatalog, date).periods.ifEmpty { periods },
        coursesForDate(this, date)
    )

    /** Emit in registration order without retaining eight days of notification payloads. */
    fun forEachAlarm(
        state: AppState,
        preferences: LiveUpdatePreferencesSnapshot,
        today: LocalDate,
        now: Long,
        zone: ZoneId,
        cloudHandlesPreClass: Boolean,
        register: (Alarm) -> Unit
    ) {
        val config = state.config
        val live = config.notificationMode == NotificationMode.LIVE_UPDATE
        var previous: Day? = null
        for (offset in 0L..HORIZON_DAYS) {
            val day = state.day(today.plusDays(offset))
            for ((course, payload) in day.payloads(config, preferences, zone)) {
                val start = payload.startAtMillis() ?: continue
                val end = payload.endAtMillis() ?: start
                val effectiveLead = if (payload.leadMinutes >= 0) payload.leadMinutes else config.notificationLeadMinutes
                val trigger = notificationTriggerEpochMillis(start, effectiveLead)
                fun alarm(at: Long, index: Int) = Alarm(
                    at, eventRequestCode(day.date, course.id, index, "$EVENT_COURSE:$start"), payload, EVENT_COURSE
                )
                // Speculative retries consume the same Doze quota as the next class boundary.
                val suppressedByCloud = cloudHandlesPreClass && payload.kind == LiveUpdateKind.COURSE
                if (trigger > now && trigger < end && !suppressedByCloud) register(alarm(trigger, 0))
                if (live) {
                    payload.refreshBoundaries().filter { it > now && it != trigger }
                        .forEachIndexed { index, at -> register(alarm(at, 20 + index)) }
                }
            }
            val tomorrowCourses = day.courses.filter { it.itemType == CourseItemType.COURSE }
            if (live && config.notificationsEnabled && previous != null &&
                preferences.tomorrowReminderEnabled && tomorrowCourses.isNotEmpty()
            ) {
                val (trigger, payload) = tomorrowReminder(previous, day.copy(courses = tomorrowCourses), preferences, zone)
                fun alarm(at: Long, index: Int) = Alarm(
                    at, eventRequestCode(day.date, 0L, index, EVENT_TOMORROW), payload, EVENT_TOMORROW
                )
                if (trigger > now) register(alarm(trigger, 0))
                if (payload.expiresAtMillis > now) register(alarm(payload.expiresAtMillis, 1))
            }
            previous = day
        }
    }

    fun maintenanceCode(today: LocalDate): Int = eventRequestCode(today.plusDays(1), 0L, 99, "refresh")

    private fun eventRequestCode(date: LocalDate, courseId: Long, eventIndex: Int, event: String): Int =
        listOf(date.toEpochDay(), courseId, eventIndex, event).hashCode() and Int.MAX_VALUE

    fun scheduleSignature(
        state: AppState,
        today: LocalDate = LocalDate.now(),
        liveUpdatePreferences: LiveUpdatePreferencesSnapshot? = null
    ): String {
        val config = state.config
        val periods = state.periods
        val coursePart = state.courses
            .sortedBy { it.id }
            .joinToString(";") {
                listOf(
                    it.id,
                    it.name,
                    it.location.orEmpty(),
                    it.weekday,
                    it.periods.joinToString(","),
                    it.weeks.joinToString(","),
                    it.customStartTime.orEmpty(),
                    it.customEndTime.orEmpty(),
                    // A fixed clock can match today's bells but differ from a future date rule.
                    it.customPeriodTimes.orEmpty(),
                    it.independentPeriodSchemeId,
                    courseTimeSegments(it, periods).joinToString(",") { bell -> "${bell.index},${bell.start}-${bell.end}" },
                    it.weekParity.name,
                    it.itemType.name,
                    it.reminderEnabled,
                    it.reminderLeadMinutes
                ).joinToString(":")
            }
        val periodPart = periods.joinToString(";") { "${it.periodIndex},${it.startTime},${it.endTime}" }
        val catalog = state.timetableCatalog
        val combo = catalog.combos.firstOrNull { it.id == config.activeTimetableComboId }
        val rules = catalog.rules.filter { it.comboId == combo?.id }.sortedBy { it.position }
        val usedSchemeIds = buildSet {
            combo?.let { add(it.baseSchemeId) }
            rules.forEach { add(it.schemeId) }
            state.courses.mapNotNullTo(this) { it.independentPeriodSchemeId }
        }
        val rulesPart = rules.joinToString(";") { "${it.position},${it.schemeId},${it.startDate},${it.endDate}" }
        val schemeTimesPart = catalog.times.filter { it.schemeId in usedSchemeIds }
            .sortedWith(compareBy({ it.schemeId }, { it.periodIndex }))
            .joinToString(";") { "${it.schemeId},${it.periodIndex},${it.startTime},${it.endTime}" }
        return listOf(
            "live-update-boundaries-v7-exam-todo-reminders",
            today.toString(),
            ZoneId.systemDefault().id,
            config.totalWeeks,
            config.currentWeek,
            config.termStartDate.orEmpty(),
            config.autoCurrentWeek,
            config.weekStartsOnSunday,
            encodeScheduleAdjustments(decodeScheduleAdjustments(config.scheduleAdjustmentsJson)),
            config.notificationsEnabled,
            config.notificationLeadMinutes,
            config.notificationMode.name,
            config.periodAlignmentMode.name,
            config.liveUpdateActionsEnabled,
            config.liveUpdateChipTextMode.name,
            liveUpdatePreferences?.duringClassEnabled,
            liveUpdatePreferences?.breakStatusEnabled,
            liveUpdatePreferences?.tomorrowReminderEnabled,
            liveUpdatePreferences?.tomorrowReminderTime,
            liveUpdatePreferences?.examReminderEnabled,
            liveUpdatePreferences?.examLeadMinutes,
            config.activeTimetableComboId,
            combo?.baseSchemeId,
            rulesPart,
            schemeTimesPart,
            coursePart,
            periodPart
        ).joinToString("|")
    }

    fun notificationTriggerEpochMillis(startMillis: Long, leadMinutes: Int): Long =
        startMillis - leadMinutes.coerceAtLeast(0) * 60_000L

    fun coursePayloadsForDate(
        state: AppState,
        date: LocalDate,
        preferences: LiveUpdatePreferencesSnapshot,
        zone: ZoneId,
    ): List<LiveUpdatePayload> = state.day(date).payloads(state.config, preferences, zone).map { it.second }

    private fun Day.payloads(
        config: ScheduleConfigEntity,
        preferences: LiveUpdatePreferencesSnapshot,
        zone: ZoneId,
    ): List<Pair<CourseEntity, LiveUpdatePayload>> = courses.flatMap { courseReminderSessions(it, periods) }
        .mapNotNull { course -> coursePayload(date, course, config, periods, preferences, zone)?.let { course to it } }

    fun selectImmediateCoursePayload(
        payloads: List<LiveUpdatePayload>,
        nowMillis: Long,
        leadMinutes: Int
    ): LiveUpdatePayload? = payloads
            .filter { payload ->
                val start = payload.startAtMillis() ?: return@filter false
                val end = payload.endAtMillis() ?: start
                val effectiveLead = if (payload.leadMinutes >= 0) payload.leadMinutes else leadMinutes
                val visibleEnd = when {
                    payload.duringClassEnabled -> end
                    effectiveLead == 0 -> minOf(end, start + LiveUpdatePayload.ON_TIME_WINDOW_MILLIS)
                    else -> start
                }
                nowMillis >= start - effectiveLead.coerceAtLeast(0) * 60_000L &&
                    nowMillis < visibleEnd
            }
            .minWithOrNull(compareBy<LiveUpdatePayload> {
                when {
                    it.segments.any { segment -> nowMillis >= segment.startAtMillis && nowMillis < segment.endAtMillis } -> 0
                    nowMillis < (it.startAtMillis() ?: Long.MAX_VALUE) -> 1
                    else -> 2
                }
            }.thenBy { it.startAtMillis() })

    /** A small set of in-class WorkManager checks repairs a missed boundary alarm. */
    fun nextIslandRecoveryAt(nowMillis: Long, payloads: List<LiveUpdatePayload>): Long? {
        val firstDelay = 2 * 60_000L
        val interval = 20 * 60_000L
        return payloads.asSequence()
            .filter { it.kind != LiveUpdateKind.TOMORROW && it.duringClassEnabled && !it.isPreview() }
            .flatMap { it.segments.asSequence() }
            .mapNotNull { segment ->
                val first = segment.startAtMillis + firstDelay
                val next = if (nowMillis < first) first else {
                    first + ((nowMillis - first) / interval + 1L) * interval
                }
                next.takeIf { it < segment.endAtMillis }
            }
            .minOrNull()
    }

    fun coursePayload(
        date: LocalDate,
        course: CourseEntity,
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        preferences: LiveUpdatePreferencesSnapshot,
        zone: ZoneId = ZoneId.systemDefault()
    ): LiveUpdatePayload? {
        val (kind, leadMinutes, breakStatus) = when (course.itemType) {
            CourseItemType.COURSE -> {
                if (!config.notificationsEnabled) return null
                Triple(LiveUpdateKind.COURSE, config.notificationLeadMinutes.coerceAtLeast(0), preferences.breakStatusEnabled)
            }
            CourseItemType.EXAM -> {
                if (!preferences.examReminderEnabled) return null
                Triple(LiveUpdateKind.EXAM, preferences.examLeadMinutes.coerceAtLeast(0), false)
            }
            CourseItemType.TODO -> {
                if (!course.reminderEnabled) return null
                val lead = (course.reminderLeadMinutes ?: config.notificationLeadMinutes).coerceAtLeast(0)
                Triple(LiveUpdateKind.TODO, lead, false)
            }
        }
        val timeline = courseTimeline(date, course, periods, zone)
        val start = timeline.firstOrNull()?.startAtMillis ?: return null
        val end = timeline.lastOrNull()?.endAtMillis ?: return null
        return LiveUpdatePayload(
            kind = kind,
            name = course.name,
            timeText = courseTimeLabel(course, periods),
            location = course.location.orEmpty(),
            showActions = config.liveUpdateActionsEnabled,
            muteKey = course.muteKey(date, start, end),
            muteUntil = end.toString(),
            chipTextMode = config.liveUpdateChipTextMode,
            segments = timeline,
            duringClassEnabled = preferences.duringClassEnabled,
            breakStatusEnabled = breakStatus,
            expiresAtMillis = end,
            leadMinutes = leadMinutes
        )
    }

    fun courseTimeline(
        date: LocalDate,
        course: CourseEntity,
        periods: List<PeriodEntity>,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<LiveUpdateSegment> {
        return courseTimeSegments(course, periods).map { segment ->
            LiveUpdateSegment(
                date.atTime(segment.start).atZone(zone).toInstant().toEpochMilli(),
                date.atTime(segment.end).atZone(zone).toInstant().toEpochMilli()
            )
        }
    }

    fun tomorrowReminderTriggerEpochMillis(
        targetDate: LocalDate,
        reminderTime: LocalTime,
        previousDayCourses: List<CourseEntity>,
        periods: List<PeriodEntity>,
        zone: ZoneId = ZoneId.systemDefault()
    ): Long {
        val reminderDate = targetDate.minusDays(1)
        val configured = reminderDate.atTime(reminderTime).atZone(zone).toInstant().toEpochMilli()
        val lastCourseEnd = previousDayCourses.mapNotNull { courseEndTime(it, periods) }.maxOrNull()
            ?.let { reminderDate.atTime(it).plusMinutes(5).atZone(zone).toInstant().toEpochMilli() }
            ?: configured
        val latestReasonable = targetDate.atStartOfDay(zone).minusMinutes(5).toInstant().toEpochMilli()
        return maxOf(configured, lastCourseEnd).coerceAtMost(latestReasonable)
    }

    private fun tomorrowReminder(
        previous: Day,
        target: Day,
        preferences: LiveUpdatePreferencesSnapshot,
        zone: ZoneId
    ): TomorrowReminder {
        val trigger = tomorrowReminderTriggerEpochMillis(
            target.date, preferences.tomorrowReminderTime, previous.courses, previous.periods, zone
        )
        return TomorrowReminder(trigger, tomorrowPayload(target.date, target.courses, target.periods, trigger))
    }

    private fun tomorrowPayload(
        targetDate: LocalDate,
        courses: List<CourseEntity>,
        periods: List<PeriodEntity>,
        triggerAtMillis: Long
    ): LiveUpdatePayload {
        val first = courses.minByOrNull { courseStartTime(it, periods) ?: LocalTime.MAX }
        val firstTime = first?.let { courseStartTime(it, periods) }
        val expiry = tomorrowReminderExpiryEpochMillis(triggerAtMillis)
        return LiveUpdatePayload(
            kind = LiveUpdateKind.TOMORROW,
            name = "明天有${courses.size}门课",
            timeText = firstTime?.let { "${it}开始" }.orEmpty(),
            location = first?.location.orEmpty(),
            showActions = true,
            muteKey = "tomorrow:$targetDate",
            muteUntil = expiry.toString(),
            chipTextMode = LiveUpdateChipTextMode.NORMAL,
            expiresAtMillis = expiry,
            tomorrowCourseCount = courses.size,
            tomorrowFirstCourseName = first?.name
        )
    }

    fun tomorrowReminderExpiryEpochMillis(triggerAtMillis: Long): Long =
        triggerAtMillis + 5 * 60_000L

    fun immediateTomorrowPayload(
        state: AppState,
        preferences: LiveUpdatePreferencesSnapshot,
        nowMillis: Long,
        zone: ZoneId
    ): LiveUpdatePayload? {
        if (!state.config.notificationsEnabled || !preferences.tomorrowReminderEnabled) return null
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val tomorrow = state.day(today.plusDays(1))
        val tomorrowCourses = tomorrow.courses.filter { it.itemType == CourseItemType.COURSE }
        if (tomorrowCourses.isEmpty()) return null
        val (trigger, payload) = tomorrowReminder(
            state.day(today),
            tomorrow.copy(courses = tomorrowCourses),
            preferences,
            zone,
        )
        return payload.takeIf { nowMillis >= trigger && !it.shouldStop(nowMillis) }
    }

    /**
     * Re-validates a fired standard-mode broadcast against the current schedule and wall clock.
     * Rejects stale broadcasts from rescheduled/deleted items, broadcasts delivered before the
     * effective lead window, and delayed broadcasts arriving after the session has already ended.
     */
    fun verifyStandardPayload(
        state: AppState,
        preferences: LiveUpdatePreferencesSnapshot,
        incoming: LiveUpdatePayload?,
        expectedScheduleId: Int,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): LiveUpdatePayload? {
        if (incoming == null) return null
        if (expectedScheduleId > 0 && state.config.id != expectedScheduleId) return null
        if (state.config.notificationMode != NotificationMode.STANDARD) return null
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val livePayloads = coursePayloadsForDate(state, today, preferences, zone)
        val incomingStart = incoming.startAtMillis()
        val incomingEnd = incoming.endAtMillis()
        val matched = livePayloads.firstOrNull { candidate ->
            candidate.muteKey == incoming.muteKey &&
                candidate.kind == incoming.kind &&
                (incomingStart == null || candidate.startAtMillis() == incomingStart) &&
                (incomingEnd == null || candidate.endAtMillis() == incomingEnd)
        } ?: return null
        val start = matched.startAtMillis() ?: return null
        val end = matched.endAtMillis() ?: start
        val effectiveLead = if (matched.leadMinutes >= 0) matched.leadMinutes else state.config.notificationLeadMinutes
        val trigger = notificationTriggerEpochMillis(start, effectiveLead)
        if (nowMillis < trigger - STANDARD_EARLY_TOLERANCE_MILLIS || nowMillis >= end) return null
        return matched
    }

    private fun CourseEntity.muteKey(date: LocalDate, startAtMillis: Long, endAtMillis: Long): String =
        "$id:$date:$startAtMillis-$endAtMillis:$name:${weekday}:${periods.joinToString(",")}:${weeks.joinToString(",")}"
}
