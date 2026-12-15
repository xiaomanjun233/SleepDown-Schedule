package com.xiaomanjun.sleepdownschedule.app.ui.home.course

import com.xiaomanjun.sleepdownschedule.app.ui.home.page.HomeDialogState
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleAdjustment
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class HomeCourseEditingTest {
    private val course = CourseEntity(
        id = 1, name = "课程", teacher = null, location = null, weekday = 1,
        periods = listOf(1), weeks = listOf(1, 2), weekParity = WeekParity.ALL,
        note = null, scheduleId = 1
    )
    private val start = LocalDate.of(2026, 9, 7)
    private val state = AppState(
        courses = listOf(course),
        config = defaultConfig().copy(
            termStartDate = start.toString(), autoCurrentWeek = true,
            scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(
                ScheduleAdjustment(start.plusWeeks(1).toString(), start.toString()),
                ScheduleAdjustment(start.plusDays(1).toString())
            ))
        )
    )

    @Test
    fun makeupTargetsOriginalWeekAndSuspensionKeepsItsOwnDate() {
        val target = requireNotNull(adjustedEditorTarget(state, course.id, start.plusWeeks(1), 2))
        assertSame(course, target.course)
        assertEquals(1, target.week)
        assertEquals("补", target.label)
        assertEquals("停", adjustedEditorTarget(state, course.id, start.plusDays(1))?.label)
    }

    @Test
    fun onlyKnownOverlapCanSupplyAnUnresolvedWeek() {
        val outside = start.plusYears(1)
        assertNull(adjustedEditorTarget(state, course.id, outside))
        assertEquals(4, adjustedEditorTarget(state, course.id, outside, 4)?.week)
        assertNull(adjustedEditorTarget(state, 999, outside, 4))
    }

    @Test
    fun eachDeleteConfirmationOwnsItsSelectionEvenIfTheSourceListChanges() {
        val dialogs = HomeDialogState()
        val group = mutableListOf(course, course.copy(id = 2))
        dialogs.delete(group, 1)
        val first = dialogs.request as HomeDialog.ApplyCourseDelete
        group.clear()
        dialogs.dismiss()
        dialogs.delete(listOf(course), 2)
        val second = dialogs.request as HomeDialog.ApplyCourseDelete
        assertEquals(listOf(1L, 2L), first.allOccurrences.map { it.id })
        assertEquals(listOf(course), second.allOccurrences)
        assertEquals(2, second.targetWeek)
    }
}
