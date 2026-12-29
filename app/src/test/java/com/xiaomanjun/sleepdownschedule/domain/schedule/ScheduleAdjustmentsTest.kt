package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.*
import com.xiaomanjun.sleepdownschedule.feature.agent.AgentToolCall
import com.xiaomanjun.sleepdownschedule.feature.agent.AgentToolName
import com.xiaomanjun.sleepdownschedule.feature.agent.buildDayAgentFacts
import com.xiaomanjun.sleepdownschedule.feature.agent.executeAgentReadTools
import com.xiaomanjun.sleepdownschedule.feature.home.week.resolveLiveOverlapEntriesForDay
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ScheduleAdjustmentsTest {
    @Test fun sharedModelRetainsThePublishedSerializationNameAndJson() {
        assertEquals("com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment",
            com.xiaomanjun.sleepdownschedule.model.ScheduleAdjustment.serializer().descriptor.serialName)
        val oldJson = """[{"date":"2026-10-20","sourceDate":"2026-10-19","label":"补课","allDayPlaceholder":true}]"""
        val decoded = decodeScheduleAdjustments(oldJson)
        assertEquals(oldJson, encodeScheduleAdjustments(decoded))
        assertEquals(com.xiaomanjun.sleepdownschedule.model.ScheduleAdjustment(
            "2026-10-20", "2026-10-19", "补课", true), decoded.single())
    }

    @Test fun changingAndRestoringAnAdjustmentRefreshesDateLookups() {
        val date = LocalDate.of(2026, 10, 8)
        val stopped = defaultConfig().copy(scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(ScheduleAdjustment(date.toString()))))
        val makeup = stopped.copy(scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(ScheduleAdjustment(date.toString(), "2026-10-09"))))
        assertNull(scheduleAdjustmentForDate(stopped, date)!!.sourceDate)
        assertEquals("2026-10-09", scheduleAdjustmentForDate(makeup, date)!!.sourceDate)
        assertNull(scheduleAdjustmentForDate(stopped, date)!!.sourceDate)
        assertNull(scheduleAdjustmentForDate(stopped.copy(scheduleAdjustmentsJson = ""), date))
    }

    @Test fun makeupFromOneSourceWeekKeepsOtherWeekParityOut() {
        val source = LocalDate.of(2026, 9, 7)
        val target = source.plusWeeks(1)
        val config = defaultConfig().copy(autoCurrentWeek = true, termStartDate = "2026-09-07",
            scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(
                ScheduleAdjustment(target.toString(), source.toString()),
                ScheduleAdjustment(target.plusDays(1).toString(), source.toString())
            )))
        val odd = regular.copy(id = 1, name = "单周课", weekday = 1, periods = listOf(1), weeks = listOf(1, 2), weekParity = WeekParity.ODD)
        val even = odd.copy(id = 2, name = "双周课", weekParity = WeekParity.EVEN)
        val buckets = weekCourseBuckets(listOf(odd, even), 2, config, target)
        assertEquals(listOf(1L, 1L), buckets.visibleCourses.map { it.id })
        assertEquals(listOf(1, 2), buckets.visibleCourses.map { it.weekday })
    }
    @Test fun pickerDisplayDateNormalizesBeforeHolidayPreviewAndPersistence() {
        val entry = scheduleAdjustmentFromInput("2026.10.10", "2026.10.08", "手动校正")
        assertEquals("2026-10-08", entry.sourceDate)
        assertEquals(LocalDate.of(2026, 10, 8), LocalDate.parse(entry.sourceDate))
        assertEquals(listOf(entry), decodeScheduleAdjustments(encodeScheduleAdjustments(listOf(entry))))
    }

    @Test fun changingTargetDateMovesExistingArrangementAndPreservesLabel() {
        val old = ScheduleAdjustment("2026-10-10", "2026-10-08", "国庆")
        val moved = old.copy(date = "2026-10-11")
        assertEquals(listOf(moved), replaceScheduleAdjustment(listOf(old), old.date, moved))
    }

    @Test(expected = IllegalArgumentException::class)
    fun movingToOccupiedDateDoesNotOverwriteAnotherArrangement() {
        val old = ScheduleAdjustment("2026-10-10")
        val occupied = ScheduleAdjustment("2026-10-11")
        replaceScheduleAdjustment(listOf(old, occupied), old.date, old.copy(date = occupied.date))
    }
    private val source = LocalDate.parse("2026-09-07") // week 2, Monday
    private val target = LocalDate.parse("2026-09-19") // week 3, Saturday
    private val regular = CourseEntity(42, "高数", null, "A101", 1, listOf(1), listOf(2), WeekParity.EVEN, null)
    private val config = defaultConfig().copy(autoCurrentWeek = true, termStartDate = "2026-08-31", totalWeeks = 20,
        scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(
            ScheduleAdjustment(source.toString()), ScheduleAdjustment(target.toString(), source.toString())
        )))
    private val state = AppState(courses = listOf(regular), config = config)

    @Test fun dayCardsUseTheSameSourceAsTheGridWithoutChangingRealAttendance() {
        val rest = scheduleDisplayDay(state, source)
        val makeup = scheduleDisplayDay(state, target)
        assertTrue(rest.readOnly && rest.cancelled)
        assertTrue(makeup.readOnly && !makeup.cancelled)
        assertEquals(2, makeup.week)
        assertEquals(6, makeup.courses.single().weekday)
        assertEquals(regular.id, rest.courses.single().id)
        assertTrue(coursesForDate(state, source).isEmpty())
        for (day in listOf(rest, makeup)) {
            val week = requireNotNull(scheduleWeekForDateOrNull(config, day.date))
            val grid = weekCourseBuckets(state.courses, week, config, day.date, state.timetableCatalog, day.periods)
            assertEquals(grid.byWeekday.getValue(day.date.dayOfWeek.value), day.courses)
        }
    }

    @Test fun holidaysAndMakeupsMoveOnlyLessonsAcrossWeeks() {
        val exam = regular.copy(id = 44, itemType = CourseItemType.EXAM)
        val otherExam = exam.copy(id = 45, weekday = 6, weeks = listOf(3), weekParity = WeekParity.ALL)
        val todo = otherExam.copy(id = 46, itemType = CourseItemType.TODO)
        val sample = state.copy(courses = listOf(regular, exam, otherExam, todo))
        val rest = scheduleDisplayDay(sample, source)
        assertTrue(rest.muted(regular))
        assertFalse(rest.muted(exam))
        assertFalse(rest.readOnly(exam))
        assertEquals(listOf(44L), coursesForDate(sample, source).map { it.id })
        val makeup = scheduleDisplayDay(sample, target)
        assertEquals(setOf(42L, 45L, 46L), makeup.courses.map { it.id }.toSet())
        assertEquals(2, makeup.weekFor(regular))
        assertEquals(3, makeup.weekFor(otherExam))
        assertFalse(makeup.readOnly(otherExam))
        assertEquals(setOf(42L, 45L, 46L), coursesForDate(sample, target).map { it.id }.toSet())
        val grid = scheduleDisplayWeek(sample, 3, target).buckets
        assertEquals(setOf(42L, 45L, 46L), grid.byWeekday.getValue(6).map { it.id }.toSet())
        val overlap = resolveLiveOverlapEntriesForDay(sample, 3, 6, setOf(42L, 45L))
        assertEquals(setOf(42L, 45L, 46L), overlap.map { it.course.id }.toSet())
        assertTrue(overlap.single { it.course.id == 45L }.editingAllowed)
        assertFalse(overlap.single { it.course.id == 42L }.editingAllowed)
        val facts = buildDayAgentFacts(sample.courses, sample.periods, config, target, null)
        assertEquals(source, facts.today.single { it.course.id == 42L }.originalDate)
        assertNull(facts.today.single { it.course.id == 45L }.originalDate)
        assertEquals(3, facts.today.single { it.course.id == 45L }.teachingWeek)
        val edits = com.xiaomanjun.sleepdownschedule.feature.agent.parseAgentActions("""
            <agent_actions>[
              {"type":"UPDATE_COURSE","courseId":42,"course":{"name":"补课调整"}},
              {"type":"UPDATE_COURSE","courseId":45,"course":{"name":"考试调整"}}
            ]</agent_actions>
        """.trimIndent(), facts).actions
        assertEquals(listOf(2, 3), edits.map { it.targetWeek })
    }

    @Test fun sameNameSingleWeekEventsCannotShadowARecurringLesson() {
        val lesson = regular.copy(weekParity = WeekParity.ALL, weeks = listOf(1, 2, 3))
        val exam = lesson.copy(id = 43, itemType = CourseItemType.EXAM, weeks = listOf(2))
        val sample = state.copy(config = config.copy(scheduleAdjustmentsJson = ""), courses = listOf(lesson, exam))
        val expected = setOf(42L, 43L)
        assertEquals(expected, scheduleDisplayDay(sample, source).courses.map { it.id }.toSet())
        assertEquals(expected, scheduleDisplayWeek(sample, 2, source).buckets.visibleCourses.map { it.id }.toSet())
        assertEquals(expected, coursesForDate(sample, source).map { it.id }.toSet())
    }

    @Test fun postTermEventsAreBrowsableAndVisibleWithoutExtendingTheTeachingTerm() {
        val date = target.plusWeeks(1)
        val cfg = config.copy(totalWeeks = 3, scheduleAdjustmentsJson = encodeScheduleAdjustments(
            listOf(ScheduleAdjustment(date.toString(), allDayPlaceholder = true))))
        val lesson = regular.copy(weekday = 6, weeks = listOf(4))
        val exam = lesson.copy(id = 43, itemType = CourseItemType.EXAM)
        val sample = state.copy(config = cfg, courses = listOf(lesson, exam))
        val day = scheduleDisplayDay(sample, date)
        assertEquals(43L, day.courses.single().id)
        assertEquals(4, day.weekFor(exam))
        assertFalse(day.muted(exam))
        assertNull(scheduleWeekForDateOrNull(cfg, date))
        assertEquals(date, scheduleDayNavigationRange(cfg, source, sample.courses)?.endInclusive)
        assertEquals(43L, coursesForDate(sample, date).single().id)
        val bucket = scheduleDisplayWeek(sample, 4, date).buckets
        assertTrue(bucket.weekendHasCourse)
        assertEquals(43L, bucket.visibleCourses.single().id)
        val facts = buildDayAgentFacts(sample.courses, sample.periods, cfg, date, null)
        assertEquals(43L, facts.today.single().course.id)
        val week = executeAgentReadTools(listOf(AgentToolCall("week", AgentToolName.GET_WEEK_SCHEDULE)), facts)
        assertTrue(week.single().content.contains(exam.name))
    }

    @Test fun manualWeekUsesTheBrowsedDateAsTheMakeupAnchorEvenWithSundayStart() {
        val manual = config.copy(autoCurrentWeek = false, weekStartsOnSunday = true, currentWeek = 3)
        val day = scheduleDisplayDay(state.copy(config = manual), target)
        assertEquals(2, day.week)
        assertEquals(regular.id, day.courses.single().id)
        assertEquals(regular.weekday, state.courses.single().weekday)
    }

    @Test fun dayProjectionHonorsOverridesSortsByClockAndDoesNotClampToTermEdges() {
        val monday = LocalDate.parse("2026-08-31")
        val repeated = regular.copy(weeks = listOf(1, 2), weekParity = WeekParity.ALL)
        val replacement = repeated.copy(id = 43, location = "B202", weeks = listOf(1))
        val later = repeated.copy(id = 44, name = "A", periods = listOf(2))
        val earlier = repeated.copy(id = 45, name = "B")
        val other = replacement.copy(id = 46, weekday = 2)
        val sample = state.copy(courses = listOf(later, repeated, replacement, earlier, other))
        val day = scheduleDisplayDay(sample, monday)
        assertTrue(!day.readOnly && !day.cancelled)
        assertEquals(listOf(45L, 43L, 44L), day.courses.map { it.id })
        assertTrue(scheduleDisplayDay(sample, monday.minusWeeks(1)).courses.isEmpty())
        assertTrue(scheduleDisplayDay(sample, monday.plusWeeks(20)).courses.isEmpty())
    }

    @Test fun restDayIsEmptyAndMakeupUsesOriginalWeekAndParity() {
        assertTrue(coursesForDate(state, source).isEmpty())
        assertEquals(listOf(regular), coursesForDate(state, target).map { it.arrangementForWrite() })
        assertTrue(coursesForDate(state, target.minusDays(1)).isEmpty())
    }

    @Test fun weekGridMapsOnlyOccurrenceAndKeepsOriginalCourseUntouched() {
        val bucket = weekCourseBuckets(state.courses, 3, config, target)
        assertEquals(listOf(42L), bucket.byWeekday[6]?.map { it.id })
        assertEquals(1, regular.weekday)
        assertEquals(listOf(2), regular.weeks)
        assertTrue(bucket.weekendHasCourse)
        assertEquals(setOf(6), bucket.makeupWeekdays)
        // The rest day keeps its own cards so the timetable can grey them out in place.
        val restWeek = weekCourseBuckets(state.courses, 2, config, target)
        assertEquals(listOf(42L), restWeek.byWeekday[1]?.map { it.id })
        assertEquals(setOf(1), restWeek.cancelledWeekdays)
    }

    @Test fun cancelledRestDayNeverForcesAnEmptyWeekendIntoView() {
        val restConfig = config.copy(scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(ScheduleAdjustment(target.toString()))))
        val buckets = weekCourseBuckets(state.courses, 3, restConfig, target)
        assertTrue(buckets.visibleCourses.isEmpty())
        assertEquals(setOf(6), buckets.cancelledWeekdays)
        assertEquals((1..5).toList(), visibleWeekdaysForBuckets(buckets, hideEmptyWeekends = true))
    }

    @Test fun agentUsesSameMakeupCourseOnActualDate() {
        val facts = buildDayAgentFacts(state.courses, state.periods, config, target, null)
        assertEquals(coursesForDate(state, target), facts.today.map { it.course })
        assertEquals(regular, facts.today.single().course.arrangementForWrite())
        assertEquals(target, facts.today.single().date)
        assertEquals(3, facts.currentWeek)
        assertEquals(2, facts.currentTeachingWeek)
        assertEquals(source, facts.currentTeachingDate)
        assertEquals(source, facts.today.single().originalDate)
    }

    @Test fun editingTodayMakeupTargetsOriginalWeekWithoutChangingOtherCourseWeek() {
        val other = regular.copy(id = 43, weekday = 3, weeks = listOf(3), weekParity = WeekParity.ALL)
        val facts = buildDayAgentFacts(listOf(regular, other), state.periods, config, target, null)
        val actions = com.xiaomanjun.sleepdownschedule.feature.agent.parseAgentActions("""
            <agent_actions>[
              {"type":"UPDATE_COURSE","courseId":42,"course":{"name":"修改补课"}},
              {"type":"UPDATE_COURSE","courseId":43,"course":{"name":"修改本周"}}
            ]</agent_actions>
        """.trimIndent(), facts).actions
        assertEquals(listOf(2, 3), actions.map { it.targetWeek })
    }

    @Test fun addingCourseToMakeupSourceUsesSourceWeek() {
        val facts = buildDayAgentFacts(state.courses, state.periods, config, target, null)
        val actions = com.xiaomanjun.sleepdownschedule.feature.agent.parseAgentActions("""
            <agent_actions>[{"type":"ADD_COURSE","course":{"name":"补课新增","weekday":1,"periods":[1]}}]</agent_actions>
        """.trimIndent(), facts).actions
        assertEquals(2, actions.single().targetWeek)
        assertEquals(listOf(2), actions.single().edited?.weeks)
    }

    @Test fun manualWeekSourcesResolveAcrossWeekBoundary() {
        val manual = config.copy(autoCurrentWeek = false, currentWeek = 3)
        assertEquals(2, adjustedTeachingWeekForDate(manual, source, target))
        assertNull(adjustedTeachingWeekForDate(manual, source.minusWeeks(3), target))
    }

    @Test fun sourceAdjustmentNeverChainsIntoAnotherReplacement() {
        val chained = config.copy(scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(
            ScheduleAdjustment(source.toString(), "2026-09-08"), ScheduleAdjustment(target.toString(), source.toString())
        )))
        assertEquals(source, teachingDateForSchedule(chained, target))
        assertEquals(listOf(regular), coursesForDate(state.copy(config = chained), target).map { it.arrangementForWrite() })
    }

    @Test fun explicitMakeupOutsideTermResolvesValidSourceAndExtendsNavigationRange() {
        val beforeTerm = LocalDate.parse("2026-08-30")
        val afterTerm = LocalDate.parse("2027-02-01")
        val invalidSource = LocalDate.parse("2026-08-29")
        val cfg = config.copy(
            totalWeeks = 16,
            scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(
                ScheduleAdjustment(afterTerm.toString(), source.toString(), "期末补课"),
                ScheduleAdjustment(beforeTerm.toString(), invalidSource.toString(), "无效来源"),
            ))
        )
        assertEquals(listOf(regular), coursesForDate(state.copy(config = cfg), afterTerm).map { it.arrangementForWrite() })
        assertTrue(coursesForDate(state.copy(config = cfg), afterTerm.plusDays(1)).isEmpty())
        assertTrue(coursesForDate(state.copy(config = cfg), beforeTerm).isEmpty())
        val range = requireNotNull(scheduleDayNavigationRange(cfg, today = source))
        assertTrue(afterTerm in range)
        assertFalse(beforeTerm in range)
    }

    @Test fun olderConfigAndEmptyBackupValueKeepRegularSchedule() {
        assertTrue(decodeScheduleAdjustments("").isEmpty())
        assertEquals(listOf(regular), coursesForDate(state.copy(config = config.copy(scheduleAdjustmentsJson = "")), source).map { it.arrangementForWrite() })
    }

    @Test fun adjustmentRoundTripPreservesDatesAndLabels() {
        val original = listOf(ScheduleAdjustment(target.toString(), source.toString(), "国庆补课"), ScheduleAdjustment(source.toString()))
        assertEquals(original.sortedBy { it.date }, decodeScheduleAdjustments(encodeScheduleAdjustments(original)))
    }

    @Test(expected = IllegalArgumentException::class) fun duplicateTargetIsRejected() {
        encodeScheduleAdjustments(listOf(ScheduleAdjustment(source.toString()), ScheduleAdjustment(source.toString(), target.toString())))
    }

    @Test(expected = IllegalArgumentException::class) fun sameDateMappingIsRejected() {
        encodeScheduleAdjustments(listOf(ScheduleAdjustment(source.toString(), source.toString())))
    }
}
