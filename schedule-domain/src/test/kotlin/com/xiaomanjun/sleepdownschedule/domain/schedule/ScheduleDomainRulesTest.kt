package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.CoursePeriodTime
import com.xiaomanjun.sleepdownschedule.model.ScheduleTermState
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleDomainRulesTest {

    @Test
    fun compactLabelsPreserveGapsAndFormatRanges() {
        assertEquals("未选择", compactWeeksLabel(emptyList()))
        assertEquals("第1–4、6、8–10周", compactWeeksLabel(listOf(10, 1, 2, 3, 4, 6, 8, 9, 2)))
        assertEquals("第1–2、5节", compactPeriodsLabel(listOf(5, 2, 1)))
        assertEquals("日", scheduleWeekdayLabel(7))
    }

    @Test
    fun sundayAndMondayWeekStartComputeConsistentTermBoundsAndWeeks() {
        val termStart = "2026-03-02" // Monday
        assertEquals(
            ScheduleTermState.UPCOMING,
            computeScheduleTermState(
                autoCurrentWeek = true,
                termStartDate = termStart,
                totalWeeks = 16,
                weekStartsOnSunday = false,
                today = LocalDate.of(2026, 3, 1),
            ),
        )
        assertEquals(
            ScheduleTermState.ACTIVE,
            computeScheduleTermState(
                autoCurrentWeek = true,
                termStartDate = termStart,
                totalWeeks = 16,
                weekStartsOnSunday = false,
                today = LocalDate.of(2026, 3, 9),
            ),
        )
        assertEquals(
            2,
            computeScheduleWeekForDateOrNull(
                autoCurrentWeek = true,
                termStartDate = termStart,
                currentWeek = 1,
                totalWeeks = 16,
                weekStartsOnSunday = false,
                date = LocalDate.of(2026, 3, 9),
            ),
        )
        // Sunday-start rolls Sunday March 8 into Week 2 when week 1 starts Sunday March 1.
        assertEquals(
            2,
            computeScheduleWeekForDateOrNull(
                autoCurrentWeek = true,
                termStartDate = termStart,
                currentWeek = 1,
                totalWeeks = 16,
                weekStartsOnSunday = true,
                date = LocalDate.of(2026, 3, 8),
            ),
        )
        assertNull(
            computeScheduleWeekForDateOrNull(
                autoCurrentWeek = true,
                termStartDate = termStart,
                currentWeek = 1,
                totalWeeks = 16,
                weekStartsOnSunday = false,
                date = LocalDate.of(2026, 2, 28),
            ),
        )
        assertEquals(1, DayOfWeek.MONDAY.toChineseWeekday())
        assertEquals(7, DayOfWeek.SUNDAY.toChineseWeekday())
        assertTrue(parityMatches(WeekParity.ODD, 3))
        assertFalse(parityMatches(WeekParity.EVEN, 3))
    }

    @Test
    fun courseClockNormalizationAndLessonPlanValidationEnforceOrdering() {
        val built = buildCourseLessonTimes(
            start = parseScheduleTime("08:00"),
            periodIndices = listOf(1, 2),
            lessons = listOf(
                CourseLessonDuration(classMinutes = 45, breakMinutes = 10),
                CourseLessonDuration(classMinutes = 45, breakMinutes = 0),
            ),
        )
        assertEquals(
            listOf(
                CoursePeriodTime(1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
                CoursePeriodTime(2, LocalTime.of(8, 55), LocalTime.of(9, 40)),
            ),
            built,
        )

        val normalized = normalizeCourseClock(
            start = null,
            end = null,
            periodTimes = "1,08:00-08:45;2,08:55-09:40",
            periods = listOf(1, 2),
        )
        assertEquals("08:00", normalized.start)
        assertEquals("09:40", normalized.end)
        assertEquals("1,08:00-08:45;2,08:55-09:40", normalized.periodTimes)
    }

    @Test
    fun timelineAnchorAndExactPlacementHandleBreaksCleanly() {
        val periods = listOf(
            CoursePeriodTime(1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
            CoursePeriodTime(2, LocalTime.of(8, 55), LocalTime.of(9, 40)),
        )
        assertEquals(1, computeCurrentTimelinePeriodIndex(periods, LocalTime.of(8, 50)))
        assertNull(computeCurrentTimelinePeriodIndex(periods, LocalTime.of(9, 45)))
        assertEquals(
            listOf(1, 2),
            computeAnchorPeriodsForTimeRange(LocalTime.of(8, 30), LocalTime.of(9, 10), periods),
        )
        val placement = requireNotNull(
            computeExactTimeWeekPlacement(LocalTime.of(8, 0), LocalTime.of(9, 40), periods)
        )
        assertEquals(0f, placement.topRows, 0.0001f)
        assertEquals(2f, placement.heightRows, 0.0001f)
    }
}
