package com.xiaomanjun.sleepdownschedule.feature.home.week

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Velocity
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import kotlinx.coroutines.*

class WeekDragPagingTest {
    private val course = CourseEntity(id = 1, name = "数学", teacher = null, location = null,
        weekday = 1, periods = listOf(1), weeks = listOf(3, 4, 5), weekParity = WeekParity.ALL, note = null)
    private fun request(mode: WeekEditOverlayMode = WeekEditOverlayMode.Move) = WeekEditOverlayRequest(
        mode, course, Rect(100f, 0f, 200f, 100f), 1, 1, 1, 3, 100f, 100f,
        listOf(1, 2, 3), listOf(course), 3, 7, Offset(150f, 50f))

    @Test fun dropAfterPagingKeepsSourceWeekAndCommitsDestinationWeek() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + BroadcastFrameClock())
        try {
            val controller = WeekEditOverlayController(scope, ScrollState(0))
            controller.start(request())
            controller.drag(Offset(100f, 0f), 1000f, 40f, 4f)
            controller.moveToWeek(4, listOf(course))
            var edited: CourseEntity? = null
            var sourceWeek = 0
            assertTrue(controller.finishMove(Velocity.Zero, onUpdateCourseSingleWeek = { _, next, source ->
                edited = next; sourceWeek = source
            }))
            assertEquals(3, sourceWeek)
            assertEquals(listOf(4), edited!!.weeks)
            assertEquals(2, edited!!.weekday)
            assertEquals(4, controller.committedTargetWeek)
        } finally { scope.cancel() }
    }

    @Test fun anotherOccurrenceAtDestinationPreventsSilentOverwriteAndResizeNeverPages() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + BroadcastFrameClock())
        try {
            val controller = WeekEditOverlayController(scope, ScrollState(0))
            controller.start(request())
            controller.moveToWeek(4, listOf(course))
            assertFalse(controller.finishMove(Velocity.Zero, onUpdateCourseSingleWeek = { _, _, _ -> error("conflict") }))
            controller.start(request(WeekEditOverlayMode.Resize))
            controller.moveToWeek(4, listOf(course))
            assertEquals(3, controller.request!!.destinationWeek)
        } finally { scope.cancel() }
    }
    @Test fun movingIntoAnEvenWeekCanKeepTheSameSlotAndOverlapAnotherCourse() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + BroadcastFrameClock())
        try {
            val controller = WeekEditOverlayController(scope, ScrollState(0))
            val odd = course.copy(weekParity = WeekParity.ODD)
            controller.start(request().copy(course = odd, weekCourses = listOf(odd)))
            controller.moveToWeek(4, listOf(course.copy(id = 2, name = "英语")))
            assertTrue(controller.finishMove(Velocity.Zero, onUpdateCourseSingleWeek = { original, edited, source ->
                assertEquals(odd, original)
                assertEquals(3, source)
                assertEquals(listOf(4), edited.weeks)
                assertEquals(WeekParity.ALL, edited.weekParity)
            }))
        } finally { scope.cancel() }
    }

    @Test fun releaseVelocityCannotShiftThePreviewIntoAnotherCell() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + BroadcastFrameClock())
        try {
            val controller = WeekEditOverlayController(scope, ScrollState(0))
            val grid = request().copy(rowTopsPx = listOf(0f, 140f, 280f))
            controller.start(grid)
            controller.drag(Offset(149f, 209f), 1000f, 40f, 4f)
            val preview = grid.moveTarget(controller.offsetX, controller.gridOffsetY)
            assertEquals(2, preview.weekday)
            assertEquals(listOf(2), preview.periods)
            var saved: CourseEntity? = null
            assertTrue(controller.finishMove(Velocity(2000f, 2000f), onUpdateCourseSingleWeek = { _, next, _ ->
                saved = next
            }))
            assertEquals(preview.weekday, saved?.weekday)
            assertEquals(preview.periods, saved?.periods)
        } finally { scope.cancel() }
    }

    @Test fun resizeFollowsContinuousPixelsAndClampsToActualRowTops() {
        val grid = request(WeekEditOverlayMode.Resize).copy(
            periodRowHeightPx = 50f, rowTopsPx = listOf(0f, 50f, 130f)
        )
        val first = grid.resizedHeight(96f, 10f, 4f)
        assertEquals(106f, first, 0.001f)
        assertEquals(102f, grid.resizedHeight(first, -4f, 4f), 0.001f)
        assertEquals(46f, grid.resizedHeight(first, -500f, 4f), 0.001f)
        assertEquals(176f, grid.resizedHeight(first, 500f, 4f), 0.001f)
        assertEquals(listOf(1, 2), grid.resizeTarget(139.9f).periods)
        assertEquals(listOf(1, 2, 3), grid.resizeTarget(140.1f).periods)
    }

    @Test fun releaseUsesTheDisplayedPoseWhileTheRawPointerStillDecidesTheDestination() {
        val clock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + clock)
        try {
            val controller = WeekEditOverlayController(scope, ScrollState(0))
            controller.start(request())
            controller.drag(Offset(20f, 0f), 1000f, 40f, 4f)
            controller.drag(Offset(38f, 0f), 1000f, 40f, 4f)
            clock.sendFrame(16_000_000L)
            val pose = controller.renderedOffset
            assertTrue(pose.x in 43.99f..49f)
            assertEquals(58f, controller.offsetX, 0.01f)
            controller.finishMove(Velocity.Zero) { _, changed, _ -> assertEquals(2, changed.weekday) }
            assertEquals(pose, controller.renderedOffset)
        } finally { scope.cancel() }
    }

    @Test fun resistanceHasStableDetentsAndPreservesTheMidpointAcrossBreaks() {
        val grid = request(WeekEditOverlayMode.Resize).copy(rowTopsPx = listOf(0f, 100f, 260f))
        assertEquals(96f, grid.resizeFrameHeight(96f, 4f), 0.001f)
        assertTrue(grid.resizeFrameHeight(106f, 4f) < 106f)
        assertEquals(146f, grid.resizeFrameHeight(146f, 4f), 0.001f)
        assertEquals(196f, grid.resizeFrameHeight(196f, 4f), 0.001f)
        assertEquals(276f, grid.resizeFrameHeight(276f, 4f), 0.001f)
        assertEquals(356f, grid.resizeFrameHeight(356f, 4f), 0.001f)
    }

    @Test fun resizeCommitsThePreviewEvenWithAGapBeforeTheLastRow() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + BroadcastFrameClock())
        try {
            val controller = WeekEditOverlayController(scope, ScrollState(0))
            val grid = request(WeekEditOverlayMode.Resize).copy(rowTopsPx = listOf(0f, 130f, 300f))
            controller.start(grid)
            controller.drag(Offset(0f, 166f), 1000f, 40f, 4f)
            val preview = grid.resizeTarget(controller.height)
            assertEquals(listOf(1, 2), preview.periods)
            var saved: CourseEntity? = null
            controller.finishResize(Velocity(0f, 2000f), 4f) { _, next, _ -> saved = next }
            assertEquals(preview.periods, saved?.periods)
        } finally { scope.cancel() }
    }

    @Test fun pushingPastMinimumThenEasingBackDoesNotAddAPeriod() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + BroadcastFrameClock())
        try {
            val controller = WeekEditOverlayController(scope, ScrollState(0))
            controller.start(request(WeekEditOverlayMode.Resize).copy(sourceBounds = Rect(0f, 0f, 100f, 96f)))
            controller.drag(Offset(0f, -120f), 1000f, 40f, 4f)
            controller.drag(Offset(0f, 80f), 1000f, 40f, 4f)
            assertEquals(96f, controller.height, 0.01f)
            controller.finishResize(Velocity(0f, 1400f), 4f) { _, _, _ -> error("minimum expanded") }
        } finally { scope.cancel() }
    }

    @Test fun onlyEdgesPageAndSemesterBoundariesStopPaging() {
        assertEquals(-1, weekDragEdgeDirection(85f, 80f, 780f, 28f, 3, 20))
        assertEquals(1, weekDragEdgeDirection(775f, 80f, 780f, 28f, 3, 20))
        assertEquals(0, weekDragEdgeDirection(450f, 80f, 780f, 28f, 3, 20))
        assertEquals(0, weekDragEdgeDirection(85f, 80f, 780f, 28f, 1, 20))
        assertEquals(0, weekDragEdgeDirection(775f, 80f, 780f, 28f, 20, 20))
    }
}
