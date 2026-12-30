package com.xiaomanjun.sleepdownschedule.feature.reminder
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateKind
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateSegment
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.feature.experimental.XiaomiSuperIsland
import org.json.JSONObject

class NotificationSchedulingTest {
    @Test fun alignmentModeAndEffectiveSegmentsInvalidateOldAlarmsEvenWithTheSameAnchors() {
        val bells = listOf(PeriodEntity(1, "08:00", "08:45"))
        val raw = CourseEntity(7, "课程", null, null, 1, listOf(3, 4), listOf(1), WeekParity.ALL, null,
            customPeriodTimes = "4,08:10-08:20", originalPeriodTimes = "3,08:01-08:09;4,08:10-08:20")
        val index = defaultConfig()
        val time = index.copy(periodAlignmentMode = com.xiaomanjun.sleepdownschedule.model.PeriodAlignmentMode.TIME)
        val byIndex = com.xiaomanjun.sleepdownschedule.domain.schedule.projectCourseArrangement(raw, index, bells)
        val byTime = com.xiaomanjun.sleepdownschedule.domain.schedule.projectCourseArrangement(raw, time, bells)
        assertEquals(byIndex.periods, byTime.periods)
        assertNotEquals(ReminderPlan.scheduleSignature(AppState(courses = listOf(byIndex), config = index, periods = bells)),
            ReminderPlan.scheduleSignature(AppState(courses = listOf(byTime), config = time, periods = bells)))
    }
    @Test
    fun lateNightPreviewRemainsVisibleUntilTomorrowInsteadOfExpiringImmediately() {
        val zone = ZoneId.of("Asia/Shanghai")
        val now = LocalDate.of(2026, 9, 12).atTime(23, 44, 2).atZone(zone)
        val payload = NotificationScheduler.liveUpdatePreviewPayload(
            defaultConfig().copy(notificationLeadMinutes = 30), now
        )
        val start = LocalDate.of(2026, 9, 13).atTime(0, 14).atZone(zone).toInstant().toEpochMilli()
        val end = LocalDate.of(2026, 9, 13).atTime(0, 59).atZone(zone).toInstant().toEpochMilli()

        assertEquals(listOf(LiveUpdateSegment(start, end)), payload.segments)
        assertEquals("00:14 - 00:59", payload.timeText)
        assertEquals(start, payload.expiresAtMillis)
        assertFalse(payload.shouldStop(now.toInstant().toEpochMilli()))
        assertEquals(30, payload.statusAt(now.toInstant().toEpochMilli()).minutesToTransition)
        assertFalse(payload.shouldStop(start - 1))
        assertTrue(payload.shouldStop(start))
    }

    @Test
    fun previewWhoseEndCrossesMidnightStillHasAValidCountdown() {
        val now = ZonedDateTime.parse("2026-09-12T23:40:10+08:00[Asia/Shanghai]")
        val payload = NotificationScheduler.liveUpdatePreviewPayload(
            defaultConfig().copy(notificationLeadMinutes = 10), now
        )
        val segment = payload.segments.single()

        assertEquals("23:50 - 00:35", payload.timeText)
        assertEquals(45 * 60_000L, segment.endAtMillis - segment.startAtMillis)
        assertEquals(10, payload.statusAt(now.toInstant().toEpochMilli()).minutesToTransition)
        assertFalse(payload.shouldStop(now.toInstant().toEpochMilli()))
    }

    @Test
    fun previewAtYearBoundaryClampsZeroLeadAndRetainsFutureExpiry() {
        val now = ZonedDateTime.parse("2026-12-31T23:59:59+08:00[Asia/Shanghai]")
        val payload = NotificationScheduler.liveUpdatePreviewPayload(
            defaultConfig().copy(notificationLeadMinutes = 0), now
        )
        val start = ZonedDateTime.parse("2027-01-01T00:00:00+08:00[Asia/Shanghai]")
            .toInstant().toEpochMilli()

        assertEquals(start, payload.expiresAtMillis)
        assertEquals("00:00 - 00:45", payload.timeText)
        assertFalse(payload.shouldStop(now.toInstant().toEpochMilli()))
        assertEquals(1, payload.statusAt(now.toInstant().toEpochMilli()).minutesToTransition)
    }

    @Test
    fun triggerEpochSubtractsOnlyNonNegativeLeadTime() {
        val date = LocalDate.of(2026, 9, 2)
        val time = LocalTime.of(8, 0)
        val zone = ZoneId.of("Asia/Shanghai")
        val expected = date
            .atTime(time)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        assertEquals(
            expected - 10 * 60_000L,
            ReminderPlan.notificationTriggerEpochMillis(expected, 10)
        )
        assertEquals(
            expected,
            ReminderPlan.notificationTriggerEpochMillis(expected, -5)
        )
    }

    @Test
    fun changingOnlyLocationInvalidatesScheduledNotificationPayload() {
        val course = CourseEntity(
            id = 42,
            name = "高等数学",
            teacher = "张老师",
            location = "教学楼 A101",
            weekday = 3,
            periods = listOf(1, 2),
            weeks = listOf(1, 2, 3),
            weekParity = WeekParity.ALL,
            note = null
        )
        val periods = listOf(
            PeriodEntity(1, "08:00", "08:45"),
            PeriodEntity(2, "08:55", "09:40")
        )
        val config = defaultConfig()
        val today = LocalDate.of(2026, 9, 2)

        val before = ReminderPlan.scheduleSignature(
            AppState(courses = listOf(course), config = config, periods = periods),
            today = today
        )
        val after = ReminderPlan.scheduleSignature(
            AppState(courses = listOf(course.copy(location = "教学楼 B202")), config = config, periods = periods),
            today = today
        )

        assertNotEquals(before, after)
    }

    @Test
    fun dateChangeInvalidatesScheduleEvenWhenCoursesAreUnchanged() {
        val config = defaultConfig()
        val periods = listOf(PeriodEntity(1, "08:00", "08:45"))

        val firstDay = ReminderPlan.scheduleSignature(
            AppState(config = config, periods = periods),
            today = LocalDate.of(2026, 9, 2)
        )
        val nextDay = ReminderPlan.scheduleSignature(
            AppState(config = config, periods = periods),
            today = LocalDate.of(2026, 9, 3)
        )

        assertNotEquals(firstDay, nextDay)
    }

    @Test
    fun liveUpdatePreferenceChangeInvalidatesScheduledAlarmWindow() {
        val config = defaultConfig().copy(notificationMode = NotificationMode.LIVE_UPDATE)
        val periods = listOf(PeriodEntity(1, "08:00", "08:45"))
        val today = LocalDate.of(2026, 9, 2)
        val before = LiveUpdatePreferencesSnapshot(
            duringClassEnabled = true,
            breakStatusEnabled = true,
            tomorrowReminderEnabled = true,
            tomorrowReminderTime = LocalTime.of(22, 0)
        )

        val first = ReminderPlan.scheduleSignature(
            AppState(config = config, periods = periods),
            today = today,
            liveUpdatePreferences = before
        )
        val changed = ReminderPlan.scheduleSignature(
            AppState(config = config, periods = periods),
            today = today,
            liveUpdatePreferences = before.copy(tomorrowReminderTime = LocalTime.of(21, 30))
        )

        assertNotEquals(first, changed)
    }

    @Test
    fun tomorrowReminderWaitsUntilLateClassEndsAndNeverCrossesMidnight() {
        val targetDate = LocalDate.of(2026, 9, 3)
        val zone = ZoneId.of("Asia/Shanghai")
        val lateCourse = CourseEntity(
            id = 7,
            name = "晚课",
            teacher = null,
            location = null,
            weekday = 3,
            periods = listOf(1),
            weeks = listOf(1),
            weekParity = WeekParity.ALL,
            note = null
        )

        val afterClass = ReminderPlan.tomorrowReminderTriggerEpochMillis(
            targetDate = targetDate,
            reminderTime = LocalTime.of(22, 0),
            previousDayCourses = listOf(lateCourse),
            periods = listOf(PeriodEntity(1, "21:45", "22:30")),
            zone = zone
        )
        assertEquals(
            targetDate.minusDays(1).atTime(22, 35).atZone(zone).toInstant().toEpochMilli(),
            afterClass
        )

        val capped = ReminderPlan.tomorrowReminderTriggerEpochMillis(
            targetDate = targetDate,
            reminderTime = LocalTime.of(22, 0),
            previousDayCourses = listOf(lateCourse),
            periods = listOf(PeriodEntity(1, "23:30", "23:59")),
            zone = zone
        )
        assertEquals(
            targetDate.atStartOfDay(zone).minusMinutes(5).toInstant().toEpochMilli(),
            capped
        )
    }

    @Test
    fun tomorrowReminderExpiresFiveMinutesAfterItAppears() {
        val trigger = 1_788_272_400_000L

        assertEquals(
            trigger + 5 * 60_000L,
            ReminderPlan.tomorrowReminderExpiryEpochMillis(trigger)
        )
    }

    @Test
    fun examAndTodoRemindersStayOnIslandEvenWhenCloudHandlesPreClassCourses() {
        val zone = ZoneId.of("Asia/Shanghai")
        val termStart = LocalDate.of(2026, 9, 7)
        val monday = termStart
        val config = defaultConfig().copy(
            termStartDate = termStart.toString(),
            totalWeeks = 16,
            autoCurrentWeek = true,
            notificationsEnabled = true,
            notificationLeadMinutes = 10,
            notificationMode = NotificationMode.LIVE_UPDATE
        )
        val periods = listOf(
            PeriodEntity(1, "08:00", "08:45"),
            PeriodEntity(2, "09:00", "10:30"),
            PeriodEntity(3, "14:00", "14:30")
        )
        val course = CourseEntity(1, "高数", null, "A101", 1, listOf(1), listOf(1), WeekParity.ALL, null)
        val exam = CourseEntity(
            2, "线性代数期末", null, "B201", 1, listOf(2), listOf(1), WeekParity.ALL, null,
            itemType = CourseItemType.EXAM
        )
        val onTimeTodo = CourseEntity(
            3, "提交作业", null, null, 1, listOf(3), listOf(1), WeekParity.ALL, null,
            itemType = CourseItemType.TODO,
            reminderEnabled = true,
            reminderLeadMinutes = 0
        )
        val state = AppState(courses = listOf(course, exam, onTimeTodo), config = config, periods = periods)
        val prefs = LiveUpdatePreferencesSnapshot(
            duringClassEnabled = false,
            breakStatusEnabled = false,
            tomorrowReminderEnabled = false,
            tomorrowReminderTime = LocalTime.of(22, 0),
            examReminderEnabled = true,
            examLeadMinutes = 30
        )
        val now = monday.atTime(7, 0).atZone(zone).toInstant().toEpochMilli()
        val alarms = mutableListOf<ReminderPlan.Alarm>()
        ReminderPlan.forEachAlarm(state, prefs, monday, now, zone, cloudHandlesPreClass = true) { alarms += it }

        // Pre-class course alarm is skipped when FluidCloud handles pre-class courses,
        // while EXAM (30m lead) and TODO (0m lead) pre-start triggers stay scheduled.
        assertFalse(alarms.any { it.payload.kind == LiveUpdateKind.COURSE && it.trigger == monday.atTime(7, 50).atZone(zone).toInstant().toEpochMilli() })
        assertTrue(alarms.any { it.payload.kind == LiveUpdateKind.EXAM && it.trigger == monday.atTime(8, 30).atZone(zone).toInstant().toEpochMilli() })
        assertTrue(alarms.any { it.payload.kind == LiveUpdateKind.TODO && it.trigger == monday.atTime(14, 0).atZone(zone).toInstant().toEpochMilli() })

        // Zero-lead TODO is immediately selectable at its start time even when duringClassEnabled = false.
        val payloads = ReminderPlan.coursePayloadsForDate(state, monday, prefs, zone)
        val atTodoStart = monday.atTime(14, 0).atZone(zone).toInstant().toEpochMilli()
        val selected = ReminderPlan.selectImmediateCoursePayload(payloads, atTodoStart, config.notificationLeadMinutes)
        assertNotNull(selected)
        assertEquals(LiveUpdateKind.TODO, selected?.kind)

        // Blank-location TODO on Xiaomi Super Island falls back to its title and hides empty location label.
        val beforeTodo = atTodoStart - 60_000L
        val islandJson = JSONObject(
            XiaomiSuperIsland.parameters(selected!!, selected.statusAt(beforeTodo), selected.name, beforeTodo)
        ).getJSONObject("param_v2")
        assertEquals("提交作业", islandJson.getJSONObject("param_island")
            .getJSONObject("bigIslandArea").getJSONObject("textInfo").getString("title"))
        assertEquals("", islandJson.getJSONObject("hintInfo").getString("subContent"))
    }

    @Test
    fun adjustedLessonMovesButExamAlarmKeepsItsDateAndExactClock() {
        val zone = ZoneId.of("Asia/Shanghai")
        val rest = LocalDate.of(2026, 3, 11)
        val makeup = rest.plusDays(10)
        val config = defaultConfig().copy(
            autoCurrentWeek = true, termStartDate = "2026-03-02", notificationsEnabled = true,
            notificationMode = NotificationMode.LIVE_UPDATE,
            scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(
                ScheduleAdjustment(rest.toString(), allDayPlaceholder = true),
                ScheduleAdjustment(makeup.toString(), rest.toString()),
            )),
        )
        val lesson = CourseEntity(1, "高数", null, null, 3, listOf(1), listOf(2), WeekParity.ALL, null)
        val exam = lesson.copy(id = 2, itemType = CourseItemType.EXAM,
            customStartTime = "06:45", customEndTime = "07:45")
        val state = AppState(courses = listOf(lesson, exam), config = config,
            periods = listOf(PeriodEntity(1, "08:00", "08:45")))
        val prefs = LiveUpdatePreferencesSnapshot(
            duringClassEnabled = true, breakStatusEnabled = false, tomorrowReminderEnabled = false,
            tomorrowReminderTime = LocalTime.of(22, 0), examReminderEnabled = true, examLeadMinutes = 30,
        )
        val payload = ReminderPlan.coursePayloadsForDate(state, rest, prefs, zone).single()
        assertEquals(LiveUpdateKind.EXAM, payload.kind)
        assertEquals(rest.atTime(6, 45).atZone(zone).toInstant().toEpochMilli(), payload.startAtMillis())
        assertEquals(rest.atTime(7, 45).atZone(zone).toInstant().toEpochMilli(), payload.endAtMillis())
        assertEquals(LiveUpdateKind.COURSE, ReminderPlan.coursePayloadsForDate(state, makeup, prefs, zone).single().kind)
    }

    @Test
    fun postTermExamSchedulesLiveUpdateWhilePostTermCourseDoesNot() {
        val zone = ZoneId.of("Asia/Shanghai")
        val termStart = LocalDate.of(2026, 9, 7)
        val week17Monday = termStart.plusWeeks(16)
        val config = defaultConfig().copy(
            termStartDate = termStart.toString(),
            totalWeeks = 16,
            autoCurrentWeek = true,
            notificationsEnabled = true,
            notificationMode = NotificationMode.LIVE_UPDATE
        )
        val periods = listOf(PeriodEntity(1, "09:00", "11:00"))
        val postTermCourse = CourseEntity(1, "普通课", null, "A101", 1, listOf(1), listOf(17), WeekParity.ALL, null)
        val postTermExam = CourseEntity(
            2, "概率论期末", null, "考场302", 1, listOf(1), listOf(17), WeekParity.ALL, null,
            itemType = CourseItemType.EXAM
        )
        val state = AppState(courses = listOf(postTermCourse, postTermExam), config = config, periods = periods)
        val prefs = LiveUpdatePreferencesSnapshot(
            duringClassEnabled = true,
            breakStatusEnabled = false,
            tomorrowReminderEnabled = false,
            tomorrowReminderTime = LocalTime.of(22, 0),
            examReminderEnabled = true,
            examLeadMinutes = 30
        )
        val payloads = ReminderPlan.coursePayloadsForDate(state, week17Monday, prefs, zone)
        assertEquals(listOf(LiveUpdateKind.EXAM), payloads.map { it.kind })
        assertEquals("概率论期末", payloads.single().name)
    }

    @Test
    fun singleWeekOverrideDeduplicatesBothDisplayDayAndReminderPayloads() {
        val zone = ZoneId.of("Asia/Shanghai")
        val termStart = LocalDate.of(2026, 9, 7)
        val config = defaultConfig().copy(
            termStartDate = termStart.toString(),
            totalWeeks = 16,
            autoCurrentWeek = true,
            notificationsEnabled = true,
            notificationMode = NotificationMode.STANDARD,
        )
        val periods = listOf(PeriodEntity(1, "08:00", "08:45"), PeriodEntity(2, "08:55", "09:40"))
        val regular = CourseEntity(1, "高数", "王老师", "旧教室101", 1, listOf(1, 2), listOf(1, 2, 3), WeekParity.ALL, null)
        val override = CourseEntity(2, "高数", "王老师", "新教室202", 1, listOf(1, 2), listOf(1), WeekParity.ALL, null)
        val state = AppState(courses = listOf(regular, override), config = config, periods = periods)
        val prefs = LiveUpdatePreferencesSnapshot(
            duringClassEnabled = false,
            breakStatusEnabled = false,
            tomorrowReminderEnabled = false,
            tomorrowReminderTime = LocalTime.of(22, 0),
        )

        val dayCourses = com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate(state, termStart)
        assertEquals(1, dayCourses.size)
        assertEquals("新教室202", dayCourses.single().location)

        val payloads = ReminderPlan.coursePayloadsForDate(state, termStart, prefs, zone)
        assertEquals(1, payloads.size)
        assertEquals("新教室202", payloads.single().location)
    }

    @Test
    fun singleWeekExamWithoutTermStartDateDoesNotRepeatAcrossConsecutiveWeeks() {
        val today = LocalDate.now()
        val thisMonday = com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleCalendarWeekStart(false, today)
        val config = defaultConfig().copy(termStartDate = null, currentWeek = 1, autoCurrentWeek = true)
        val periods = listOf(PeriodEntity(1, "09:00", "11:00"))
        val exam = CourseEntity(
            1, "数据结构期末", null, "考场101", 1, listOf(1), listOf(1), WeekParity.ALL, null,
            itemType = CourseItemType.EXAM,
        )
        val state = AppState(courses = listOf(exam), config = config, periods = periods)

        val counts = listOf(
            com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate(state, thisMonday).size,
            com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate(state, thisMonday.plusWeeks(1)).size,
            com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate(state, thisMonday.plusWeeks(2)).size,
        )
        assertEquals(listOf(1, 0, 0), counts)
    }

    @Test
    fun verifyStandardPayloadRejectsPostClassDelayedBroadcastAndRescheduledCourse() {
        val zone = ZoneId.of("Asia/Shanghai")
        val monday = LocalDate.of(2026, 9, 7)
        val periods = listOf(PeriodEntity(1, "08:00", "08:45"), PeriodEntity(2, "10:00", "10:45"))
        val config = defaultConfig().copy(
            termStartDate = monday.toString(),
            totalWeeks = 16,
            autoCurrentWeek = true,
            notificationsEnabled = true,
            notificationLeadMinutes = 15,
            notificationMode = NotificationMode.STANDARD,
        )
        val course = CourseEntity(10, "高等数学", "王老师", "A101", 1, listOf(1), listOf(1), WeekParity.ALL, null)
        val state = AppState(courses = listOf(course), config = config, periods = periods)
        val prefs = LiveUpdatePreferencesSnapshot(false, false, false, LocalTime.of(22, 0))
        val scheduled = ReminderPlan.coursePayloadsForDate(state, monday, prefs, zone).single()
        fun at(hour: Int, minute: Int) = monday.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

        // Valid inside [07:45, 08:45)
        assertNotNull(ReminderPlan.verifyStandardPayload(state, prefs, scheduled, config.id, at(7, 45), zone))
        assertNotNull(ReminderPlan.verifyStandardPayload(state, prefs, scheduled, config.id, at(8, 5), zone))

        // Delayed past end time (08:45 / 09:00) -> rejected
        assertNull(ReminderPlan.verifyStandardPayload(state, prefs, scheduled, config.id, at(8, 45), zone))
        assertNull(ReminderPlan.verifyStandardPayload(state, prefs, scheduled, config.id, at(9, 0), zone))

        // Lead time shortened (15m -> 5m): old 07:45 broadcast is now too early for 07:55 trigger -> rejected
        val shorterLeadState = state.copy(config = config.copy(notificationLeadMinutes = 5))
        assertNull(ReminderPlan.verifyStandardPayload(shorterLeadState, prefs, scheduled, config.id, at(7, 45), zone))

        // Course moved later (custom time 10:00-10:45): old 07:45 broadcast must NOT match new slot
        val movedLater = course.copy(customStartTime = "10:00", customEndTime = "10:45")
        val movedState = state.copy(courses = listOf(movedLater))
        assertNull(ReminderPlan.verifyStandardPayload(movedState, prefs, scheduled, config.id, at(7, 45), zone))
        assertNull(ReminderPlan.verifyStandardPayload(movedState, prefs, scheduled, config.id, at(9, 45), zone))
    }
}
