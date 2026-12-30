package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CampusExamSyncTest {
    @Test
    fun mapsCampusExamToHomeScheduleWithItemTypeAndExternalKey() {
        val config = defaultConfig().copy(
            id = 3,
            totalWeeks = 20,
            termStartDate = "2026-03-02", // Monday, week 1
        )
        val periods = listOf(
            PeriodEntity(1, "08:00", "08:45", 3),
            PeriodEntity(2, "08:55", "09:40", 3),
            PeriodEntity(3, "10:00", "10:45", 3),
            PeriodEntity(4, "10:55", "11:40", 3),
        )
        val entries = listOf(
            CampusExamEntry(
                id = "ex_math",
                title = "高等数学",
                date = "2026-03-11", // Wednesday, week 2
                startTime = "09:00",
                endTime = "11:00",
                location = "32-201",
                seat = "15",
                note = "期末考试",
            ),
            CampusExamEntry(
                id = "ex_old",
                title = "过期考试",
                date = "2026-02-01", // before term start
                startTime = "09:00",
                endTime = "11:00",
                location = "10-101",
                seat = "",
                note = "",
            ),
        )

        val mapped = mapCampusExamsToCourses("demo_pack", "binding_a", entries, config, periods)
        assertEquals(1, mapped.size)
        val exam = mapped.single()
        assertEquals("高等数学", exam.name)
        assertEquals(CourseItemType.EXAM, exam.itemType)
        assertNull(exam.teacher)
        assertEquals("32-201 · 15座", exam.location)
        assertEquals(3, exam.weekday)
        assertEquals(listOf(2), exam.weeks)
        assertEquals(listOf(2, 3, 4), exam.periods)
        assertEquals("09:00", exam.customStartTime)
        assertEquals("11:00", exam.customEndTime)
        assertEquals("campus_exam:demo_pack:binding_a:ex_math@2026-03-11", exam.externalKey)
        assertEquals(3, exam.scheduleId)
    }

    @Test
    fun datedCampusExamMatchesExactCalendarDateEvenWhenTermStartDateChangesOrIsUnset() {
        val periods = listOf(PeriodEntity(1, "08:00", "08:45", 1), PeriodEntity(2, "08:55", "09:40", 1))
        val entries = listOf(
            CampusExamEntry(
                id = "ex_dated",
                title = "离散数学",
                date = "2026-03-11",
                startTime = "09:00",
                endTime = "11:00",
                location = "32-201",
                seat = "5",
                note = "",
            ),
        )
        val initialConfig = defaultConfig().copy(id = 1, totalWeeks = 20, termStartDate = "2026-03-02", autoCurrentWeek = true)
        val exam = mapCampusExamsToCourses("demo_pack", "binding_a", entries, initialConfig, periods).single()

        // Even after termStartDate is cleared or shifted by a week, the dated exam still matches ONLY 2026-03-11.
        for (cfg in listOf(
            initialConfig.copy(termStartDate = null),
            initialConfig.copy(termStartDate = "2026-02-23"),
            initialConfig.copy(autoCurrentWeek = false, currentWeek = 1),
        )) {
            val state = com.xiaomanjun.sleepdownschedule.model.AppState(
                courses = listOf(exam),
                config = cfg,
                periods = periods,
            )
            assertEquals(1, com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate(state, java.time.LocalDate.of(2026, 3, 11)).size)
            assertEquals(0, com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate(state, java.time.LocalDate.of(2026, 3, 4)).size)
            assertEquals(0, com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate(state, java.time.LocalDate.of(2026, 3, 18)).size)
        }
    }

    @Test
    fun weightedGpaAndAverageScoreComputeProperly() {
        val records = listOf(
            CampusRecord("数据结构", fields = mapOf("score" to "94", "gpa" to "4.0", "credits" to "4")),
            CampusRecord("线性代数", fields = mapOf("score" to "86", "gpa" to "3.6", "credits" to "2")),
        )
        val gpa = CampusCreditsCalculator.weightedGpa(records)!!
        val avg = CampusCreditsCalculator.averageScore(records)!!
        assertEquals((4.0 * 4 + 3.6 * 2) / 6.0, gpa, 1e-6)
        assertEquals((94.0 * 4 + 86.0 * 2) / 6.0, avg, 1e-6)
    }

    @Test
    fun unscheduledCampusExamsAreSkippedFromScheduleMappingWithoutBlockingScheduledOnes() {
        val config = defaultConfig().copy(id = 2, totalWeeks = 20, termStartDate = "2026-03-02")
        val periods = listOf(PeriodEntity(1, "08:00", "08:45", 2), PeriodEntity(2, "08:55", "09:40", 2))
        val entries = listOf(
            CampusExamEntry("ex_ok", "系统解剖学", "2026-03-11", "08:00", "09:40", "A101", "12", ""),
            CampusExamEntry("ex_date_only", "组织学", "2026-03-12", "", "", "", "", "2026-03-12 时间未安排"),
            CampusExamEntry("ex_tba", "局部解剖学", "", "", "", "", "", "时间未安排"),
        )
        val mapped = mapCampusExamsToCourses("ahmu", "binding_1", entries, config, periods)
        assertEquals(listOf("系统解剖学"), mapped.map { it.name })
    }
}
