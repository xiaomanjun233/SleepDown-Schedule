package com.xiaomanjun.sleepdownschedule.feature.importing
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods

import com.xiaomanjun.sleepdownschedule.feature.ai.files.buildIcsAiDigest

import java.time.LocalDate
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsScheduleCodecTest {
    @Test fun sundayFirstCalendarRoundTripRetainsSundayWeeksAndActualDates() {
        val config = defaultConfig().copy(totalWeeks = 3, termStartDate = "2026-10-05",
            autoCurrentWeek = true, weekStartsOnSunday = true)
        val course = CourseEntity(name = "周日课程", teacher = null, location = null, weekday = 7,
            periods = listOf(1), weeks = listOf(2, 3), weekParity = WeekParity.ALL, note = null)
        val text = IcsScheduleCodec.export("测试", config, defaultPeriods(), listOf(course), LocalDate.parse("2026-10-05"))
        assertTrue(Regex("DTSTART(?:;[^:]*)?:20261011T080000").containsMatchIn(text))
        val restored = IcsScheduleCodec.parse(text.toByteArray(), defaultConfig()).getOrThrow()
        assertTrue(restored.config.weekStartsOnSunday)
        assertEquals(listOf(2, 3), restored.courses.single().weeks)
        assertEquals(7, restored.courses.single().weekday)
    }

    @Test fun localCalendarPickerNeverFallsThroughToAiEvenForInvalidFiles() {
        val config = defaultConfig()
        val external = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            DTSTART:20260907T080000
            DTEND:20260907T090000
            SUMMARY:课程
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().toByteArray()
        assertTrue(parseCalendarLocally(external, config, localCalendarOnly = true, aiConfigured = true)?.isSuccess == true)
        assertTrue(parseCalendarLocally(byteArrayOf(), config, localCalendarOnly = true, aiConfigured = true)?.isFailure == true)
        assertTrue(parseCalendarLocally(external, config, localCalendarOnly = false, aiConfigured = false)?.isSuccess == true)
        assertTrue(parseCalendarLocally(external, config, localCalendarOnly = false, aiConfigured = true) == null)
    }
    @Test fun alarmTextAndAttachmentsStayOutOfLocalNotesAndAiDigest() {
        val bytes = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            DTSTART:20260907T080000
            DTEND:20260907T090000
            SUMMARY:线性
             代数
            BEGIN:VALARM
            ACTION:DISPLAY
            DESCRIPTION:私人提醒
            DURATION:PT10M
            END:VALARM
            ATTACH;ENCODING=BASE64:private
             attachment
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().replace("\n", "\r\n").toByteArray()
        val course = IcsScheduleCodec.parse(bytes, defaultConfig()).getOrThrow().courses.single()
        assertEquals("线性代数", course.name)
        assertTrue(course.note.isNullOrBlank())
        val digest = buildIcsAiDigest(bytes).text
        assertTrue("线性代数" in digest)
        assertTrue("私人提醒" !in digest && "private" !in digest)

        // When VALARM precedes DESCRIPTION or DTEND is missing, alarm fields must not leak into VEVENT.
        val nestedFirst = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            DTSTART:20260907T080000
            SUMMARY:高等数学
            BEGIN:VALARM
            ACTION:DISPLAY
            DESCRIPTION:闹钟文本
            DURATION:PT15M
            END:VALARM
            DESCRIPTION:正式备注
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().replace("\n", "\r\n").toByteArray()
        val nestedDigest = buildIcsAiDigest(nestedFirst).text
        assertTrue("缺少结束时间" in nestedDigest)
        assertTrue("闹钟文本" !in nestedDigest)
    }

    @Test fun overlappingClockRangesOnDifferentDaysCreateNonOverlappingGrid() {
        val bytes = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            DTSTART:20260907T080000
            DTEND:20260907T093000
            SUMMARY:周一课程
            END:VEVENT
            BEGIN:VEVENT
            DTSTART:20260908T083000
            DTEND:20260908T100000
            SUMMARY:周二课程
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().toByteArray()
        val draft = IcsScheduleCodec.parse(bytes, defaultConfig()).getOrThrow()
        assertEquals(listOf("08:00", "08:30", "09:30"), draft.periods.map { it.startTime })
        assertEquals(listOf(listOf(1, 2), listOf(2, 3)), draft.courses.map { it.periods })
        assertTrue(draft.notices.isNotEmpty())
    }

    @Test fun sleepDownCalendarPreservesTermOriginEvenWhenFirstLessonIsWeekFive() {
        val config = defaultConfig().copy(totalWeeks = 10, termStartDate = "2026-09-07", autoCurrentWeek = true)
        val periods = listOf(PeriodEntity(1, "08:00", "08:45"), PeriodEntity(2, "08:55", "09:40"))
        val course = CourseEntity(name = "课程", teacher = null, location = null, weekday = 1,
            periods = listOf(2), weeks = listOf(5, 6), weekParity = WeekParity.ALL, note = null)
        val bytes = IcsScheduleCodec.export("测试", config, periods, listOf(course), LocalDate.parse("2026-09-07")).toByteArray()
        assertTrue(IcsScheduleCodec.isSleepDown(bytes))
        val restored = requireNotNull(parseCalendarLocally(bytes, defaultConfig(), localCalendarOnly = false, aiConfigured = true)).getOrThrow()
        assertEquals(listOf(5, 6), restored.courses.single().weeks)
        assertEquals(periods, restored.periods)
        assertTrue(restored.notices.isEmpty())
    }

    @Test fun unsupportedRecurrenceDoesNotSilentlyImportOnlyFirstOccurrence() {
        val bytes = "BEGIN:VCALENDAR\nBEGIN:VEVENT\nDTSTART:20260907T080000\nDTEND:20260907T090000\nRRULE:FREQ=MONTHLY;COUNT=4\nEND:VEVENT\nEND:VCALENDAR".toByteArray()
        assertTrue(IcsScheduleCodec.parse(bytes, defaultConfig()).isFailure)
    }
    @Test fun exportUsesEffectiveMappedLessonsAndExactPartialCustomClocks() {
        val config = defaultConfig().copy(autoCurrentWeek = true, termStartDate = "2026-09-07", totalWeeks = 1)
        val bells = listOf(PeriodEntity(1, "08:00", "08:45"), PeriodEntity(2, "08:55", "09:40"))
        val raw = CourseEntity(7, "课程", null, null, 1, listOf(1, 2, 3), listOf(1), WeekParity.ALL, null,
            customPeriodTimes = "3,12:01-12:29", originalPeriodTimes = "1,08:00-08:45;2,08:55-09:40;3,10:00-10:45")
        val projected = com.xiaomanjun.sleepdownschedule.domain.schedule.projectCourseArrangement(raw, config, bells)
        val text = IcsScheduleCodec.export("测试", config, bells, listOf(projected), LocalDate.parse("2026-09-07"))
        assertTrue(text.contains("20260907T080000"))
        assertTrue(text.contains("20260907T094000"))
        assertTrue(text.contains("20260907T120100"))
        assertTrue(text.contains("20260907T122900"))
        val imported = IcsScheduleCodec.parse(text.toByteArray(), defaultConfig()).getOrThrow()
        assertTrue(imported.courses.isNotEmpty())
    }
    @Test
    fun parseWeeklyEventCreatesWeeksAndPeriods() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            DTSTART;TZID=Asia/Shanghai:20260907T080000
            DTEND;TZID=Asia/Shanghai:20260907T094000
            RRULE:FREQ=WEEKLY;COUNT=4;BYDAY=MO
            SUMMARY:高等数学
            LOCATION:A101
            DESCRIPTION:教师：张老师
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val draft = IcsScheduleCodec.parse(
            ics.toByteArray(),
            defaultConfig(),
            targetZone = java.time.ZoneId.of("Asia/Shanghai"),
        ).getOrThrow()

        assertEquals("2026-09-07", draft.config.termStartDate)
        assertEquals(4, draft.config.totalWeeks)
        assertEquals(listOf(1, 2, 3, 4), draft.courses.single().weeks)
        assertEquals(1, draft.courses.single().weekday)
        assertEquals("张老师", draft.courses.single().teacher)
        assertEquals("08:00", draft.periods.single().startTime)
        assertEquals("09:40", draft.periods.single().endTime)
    }

    @Test
    fun exportedCalendarCanBeImportedAgain() {
        val config = defaultConfig().copy(
            totalWeeks = 4,
            currentWeek = 1,
            termStartDate = "2026-09-07",
            autoCurrentWeek = true,
            morningPeriodCount = 2,
            noonPeriodCount = 0,
            afternoonPeriodCount = 0,
            eveningPeriodCount = 0
        )
        val periods = listOf(
            PeriodEntity(1, "08:00", "08:45"),
            PeriodEntity(2, "08:55", "09:40")
        )
        val courses = listOf(
            CourseEntity(
                id = 10,
                name = "大学英语",
                teacher = "李老师",
                location = "B202",
                weekday = 2,
                periods = listOf(1, 2),
                weeks = listOf(1, 2, 3, 4),
                weekParity = WeekParity.ALL,
                note = "带教材"
            )
        )

        val exported = IcsScheduleCodec.export("测试课表", config, periods, courses, LocalDate.of(2026, 9, 7))
        val imported = IcsScheduleCodec.parse(exported.toByteArray(), defaultConfig()).getOrThrow()

        assertTrue(exported.contains("BEGIN:VCALENDAR"))
        assertEquals("大学英语", imported.courses.single().name)
        assertEquals("B202", imported.courses.single().location)
        assertEquals(listOf(1, 2, 3, 4), imported.courses.single().weeks)
        assertEquals(listOf(1, 2), imported.courses.single().periods)
        assertEquals(listOf("08:00", "08:55"), imported.periods.map { it.startTime })
        assertEquals(listOf("08:45", "09:40"), imported.periods.map { it.endTime })
        assertEquals(2, imported.config.morningPeriodCount)
        assertEquals(0, imported.config.noonPeriodCount)
    }

    @Test
    fun exportUsesCurrentSystemTimeZone() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))

            val exported = IcsScheduleCodec.export(
                calendarName = "系统时区",
                config = defaultConfig().copy(termStartDate = "2026-09-07"),
                periods = listOf(PeriodEntity(1, "08:00", "08:45")),
                courses = listOf(
                    CourseEntity(
                        name = "测试课程",
                        teacher = null,
                        location = null,
                        weekday = 1,
                        periods = listOf(1),
                        weeks = listOf(1),
                        weekParity = WeekParity.ALL,
                        note = null
                    )
                ),
                today = LocalDate.of(2026, 9, 7)
            )

            assertTrue(exported.contains("DTSTART;TZID=Europe/London:"))
            assertTrue(exported.contains("DTEND;TZID=Europe/London:"))
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun customTimeCalendarRoundTripKeepsCourseClockIndependentOfPeriodBells() {
        val config = defaultConfig().copy(totalWeeks = 2, termStartDate = "2026-09-07")
        val periods = listOf(
            PeriodEntity(1, "08:20", "09:00"),
            PeriodEntity(2, "09:15", "09:55"),
            PeriodEntity(3, "10:20", "11:00"),
            PeriodEntity(4, "11:15", "11:55")
        )
        val course = CourseEntity(
            id = 70,
            name = "数控机床加工技术与实践",
            teacher = null,
            location = "实训中心",
            weekday = 3,
            periods = listOf(3, 4),
            weeks = listOf(1, 2),
            weekParity = WeekParity.ALL,
            note = null,
            customStartTime = "10:10",
            customEndTime = "11:45",
            customPeriodTimes = "3,10:10-10:50;4,11:05-11:45"
        )

        val exported = IcsScheduleCodec.export("真实时间", config, periods, listOf(course), LocalDate.of(2026, 9, 7))
        val restored = IcsScheduleCodec.parse(exported.toByteArray(), defaultConfig()).getOrThrow().courses.single()

        assertEquals(listOf(3, 4), restored.periods)
        assertEquals(listOf(1, 2), restored.weeks)
        assertEquals("10:10", restored.customStartTime)
        assertEquals("11:45", restored.customEndTime)
        assertEquals(course.customPeriodTimes, restored.customPeriodTimes)
    }

    @Test
    fun exportRespectsHolidaySuspensionAndMakeupDayAndRoundTripsAdjustments() {
        val termStart = LocalDate.of(2026, 12, 21)
        val adjustments = listOf(
            com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment("2026-12-21", null, "停课"),
            com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment("2026-12-26", "2026-12-21", "补周一课"),
        )
        val config = defaultConfig().copy(
            totalWeeks = 2,
            termStartDate = termStart.toString(),
            autoCurrentWeek = true,
            scheduleAdjustmentsJson = com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments(adjustments),
        )
        val periods = listOf(PeriodEntity(1, "08:00", "08:45"))
        val course = CourseEntity(
            id = 5, name = "高等数学", teacher = null, location = "A101",
            weekday = 1, periods = listOf(1), weeks = listOf(1), weekParity = WeekParity.ALL, note = null,
        )

        val exported = IcsScheduleCodec.export("调休测试", config, periods, listOf(course), termStart)
        assertTrue("Suspended Monday 12-21 must not appear in VEVENTs", !exported.contains("20261221T080000"))
        assertTrue("Makeup Saturday 12-26 must appear in VEVENTs", exported.contains("20261226T080000"))

        val restored = IcsScheduleCodec.parse(exported.toByteArray(), defaultConfig()).getOrThrow()
        assertEquals(
            adjustments,
            com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(restored.config.scheduleAdjustmentsJson)
        )
    }

    @Test
    fun tzidAndUtcRepresentingSameInstantProduceIdenticalStartAndUnknownTzidWarns() {
        val shanghai = java.time.ZoneId.of("Asia/Shanghai")
        val tokyoIcs = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            DTSTART;TZID=Asia/Tokyo:20260907T090000
            DTEND;TZID=Asia/Tokyo:20260907T100000
            SUMMARY:跨时区课程
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().toByteArray()
        val utcIcs = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            DTSTART:20260907T000000Z
            DTEND:20260907T010000Z
            SUMMARY:跨时区课程
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().toByteArray()
        val unknownTzIcs = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            DTSTART;TZID=Mars/Olympus_Mons:20260907T090000
            DTEND;TZID=Mars/Olympus_Mons:20260907T100000
            SUMMARY:未知时区课
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().toByteArray()

        val fromTokyo = IcsScheduleCodec.parse(tokyoIcs, defaultConfig(), targetZone = shanghai).getOrThrow()
        val fromUtc = IcsScheduleCodec.parse(utcIcs, defaultConfig(), targetZone = shanghai).getOrThrow()
        assertEquals("08:00", fromTokyo.periods.single().startTime)
        assertEquals("09:00", fromTokyo.periods.single().endTime)
        assertEquals(fromUtc.periods.single().startTime, fromTokyo.periods.single().startTime)
        assertEquals(fromUtc.periods.single().endTime, fromTokyo.periods.single().endTime)

        val unknown = IcsScheduleCodec.parse(unknownTzIcs, defaultConfig(), targetZone = shanghai).getOrThrow()
        assertTrue(unknown.notices.any { "Mars/Olympus_Mons" in it })
    }

    @Test
    fun recurrenceExceedingSixtyWeeksFailsWithOverflowDateNoticeInsteadOfSilentTruncation() {
        val overWeekly = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            DTSTART:20260907T080000
            DTEND:20260907T084500
            RRULE:FREQ=WEEKLY;COUNT=61
            SUMMARY:超长循环课
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().toByteArray()
        val weeklyFailure = IcsScheduleCodec.parse(overWeekly, defaultConfig()).exceptionOrNull()
        assertTrue("Expected failure for COUNT=61, got $weeklyFailure", weeklyFailure != null)
        assertTrue(weeklyFailure!!.message.orEmpty().contains("超出课表周数范围"))

        val overDaily = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            DTSTART:20260907T080000
            DTEND:20260907T084500
            RRULE:FREQ=DAILY;BYDAY=MO;COUNT=61
            SUMMARY:超长按天课
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().toByteArray()
        val dailyFailure = IcsScheduleCodec.parse(overDaily, defaultConfig()).exceptionOrNull()
        assertTrue("Expected failure for >60w daily rule, got $dailyFailure", dailyFailure != null)
        assertTrue(dailyFailure!!.message.orEmpty().contains("超出课表周数范围"))
    }
}
