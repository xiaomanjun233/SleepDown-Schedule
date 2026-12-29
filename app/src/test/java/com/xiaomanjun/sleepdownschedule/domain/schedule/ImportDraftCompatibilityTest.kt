package com.xiaomanjun.sleepdownschedule.domain.schedule
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig

import org.junit.Assert.*
import org.junit.Test

class ImportDraftCompatibilityTest {
    private fun course(period: Int) = CourseEntity(name = "课程", teacher = null, location = null,
        weekday = 1, periods = listOf(period), weeks = listOf(1, 2), weekParity = WeekParity.ALL, note = null)

    @Test fun sparsePeriodsAreSortedWithoutRenumberingOrFreezingClocks() {
        val source = listOf(PeriodEntity(5, "09:40", "10:00"), PeriodEntity(2, "08:00", "09:30"))
        val draft = ImportDraft(defaultConfig(), source, listOf(course(2), course(5)))
        val result = draft.withCompatiblePeriodGrid()
        assertEquals(source.reversed(), result.periods)
        assertEquals(draft.courses, result.courses)
        assertEquals(result, result.withCompatiblePeriodGrid())
    }

    @Test fun unresolvedOverlapCannotBeUsedAsTheDisplayGrid() {
        val source = listOf(PeriodEntity(2, "08:00", "09:30"), PeriodEntity(5, "08:30", "10:00"))
        val draft = ImportDraft(defaultConfig(), source, listOf(course(2), course(5)))
        assertThrows(IllegalArgumentException::class.java) { draft.withCompatiblePeriodGrid() }
    }

    @Test fun validSleepDownArrangementRemainsUnchanged() {
        val draft = ImportDraft(defaultConfig(), listOf(PeriodEntity(1, "08:00", "08:45")), listOf(course(1)))
        assertEquals(draft, draft.withCompatiblePeriodGrid())
    }
}
