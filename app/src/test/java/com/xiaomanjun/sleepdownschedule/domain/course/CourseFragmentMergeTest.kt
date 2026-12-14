package com.xiaomanjun.sleepdownschedule.domain.course

import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseFragmentMergeTest {
    private val first = CourseEntity(
        id = 1L, name = "数学", teacher = null, location = null, weekday = 2,
        periods = listOf(1, 2), weeks = listOf(2), weekParity = WeekParity.ALL, note = null
    )

    @Test
    fun keepOldestIdentityAndMergeOnlyCompatibleWeeks() {
        val later = first.copy(id = 2L, name = " 数学 ", periods = listOf(2, 1), weeks = listOf(3, 1, 3))
        val plan = planCourseFragmentMerges(listOf(later, first)).single()
        assertEquals(first.copy(weeks = listOf(1, 2, 3)), plan.replacement)
        assertEquals(listOf(2L), plan.redundantIds)
    }

    @Test
    fun sameSlotDoesNotAllowDroppingReviewOrSourceMetadata() {
        val variants = listOf(
            first.copy(id = 2, timingReviewReason = "待核对"),
            first.copy(id = 3, sourcePaletteIndex = 0),
            first.copy(id = 4, legacyTimingSourceJson = "{}")
        )
        assertTrue(variants.all { it.hasSameOccurrenceSlot(first) })
        assertTrue(planCourseFragmentMerges(variants + first).isEmpty())
    }
}
