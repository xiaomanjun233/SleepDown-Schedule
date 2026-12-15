package com.xiaomanjun.sleepdownschedule.app.ui.home.course

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.core.os.trace
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.domain.schedule.adjustedTeachingWeekForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleAdjustmentForDate
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorFlightRegistry
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorOverlayRequest
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorSessions
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorSourceHandoff
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseShortcutController
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapController
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekCourseAddition
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope

/** One registry for card taps, returning forms and the overlap preview. */
internal class HomeCourseEditing(scope: CoroutineScope) {
    val registry = CourseEditorSessions()
    val flights = CourseEditorFlightRegistry()
    val overlap = ScheduleOverlapController(scope)
    val shortcuts = CourseShortcutController(scope)
    val addition = WeekCourseAddition()

    fun open(
        course: CourseEntity,
        targetWeek: Int?,
        sourceBounds: Rect?,
        homeMode: HomeMode,
        contextMessage: String? = null,
        sourceAdjustmentLabel: String? = null,
        sourceHandoff: CourseEditorSourceHandoff? = null,
        creating: Boolean = false
    ): Boolean {
        if (!flights.tapGate.allowed) return false
        if (registry.consumeActiveTap(course.id)) return false
        val session = registry.select(course.id, null) ?: return false
        if (session.request != null) return false
        val clickedSource = flights.consumeSource(sourceBounds)
        val sourceIsDayCard = clickedSource?.dayAppearance != null ||
            (clickedSource == null && homeMode != HomeMode.Week && sourceBounds != null)
        val sourceGrid = if (sourceIsDayCard) null else targetWeek?.let(flights::grid)
        flights.frozen = true
        val nextRequest = CourseEditorOverlayRequest(
            course = course,
            targetWeek = targetWeek,
            sourceBoundsInRoot = clickedSource?.bounds ?: sourceBounds,
            sourceClipBoundsInRoot = clickedSource?.visibleBounds,
            sourceDayAppearance = clickedSource?.dayAppearance,
            sourceWeekAppearance = clickedSource?.weekAppearance,
            sourceIsDayCard = sourceIsDayCard,
            copyDraft = null,
            sourceGrid = sourceGrid,
            contextMessage = contextMessage,
            sourceAdjustmentLabel = sourceAdjustmentLabel,
            sourceHandoff = sourceHandoff,
            creating = creating
        )
        session.retainedRequest = nextRequest
        // Real-time material and content own the flight; no asynchronous PixelCopy placeholder.
        trace("SleepDown Editor.open") { session.request = nextRequest }
        return true
    }

    fun openAdjusted(
        state: AppState,
        homeMode: HomeMode,
        courseId: Long,
        date: LocalDate,
        bounds: Rect?
    ): Boolean {
        val target = adjustedEditorTarget(state, courseId, date) ?: return false
        return open(
            target.course, target.week, bounds, homeMode,
            contextMessage = target.message, sourceAdjustmentLabel = target.label
        )
    }

    fun close() {
        val active = registry.active
        active.request = null
        if (active.motion.phase == CourseEditorOverlayPhase.Idle) active.retainedRequest = null
        overlap.closeEditor()
    }

    fun movingTap(position: Offset, week: Int, day: Boolean): Boolean {
        val original = registry.atOriginalAnchor(position)
        if (!flights.tapGate.allowed) return true
        if (original == null) return flights.openTargetAt(position, week, day)
        val id = (original.request ?: original.retainedRequest)?.course?.id
        if (id != null && registry.canSelect(id)) {
            if (original.request != null) original.request = null else registry.reopen(original)
        }
        return true
    }
}

internal data class AdjustedEditorTarget(
    val course: CourseEntity,
    val week: Int,
    val message: String?,
    val label: String?
)

/** Only an overlap entry has a known occurrence week to fall back to. */
internal fun adjustedEditorTarget(
    state: AppState,
    courseId: Long,
    date: LocalDate,
    occurrenceWeek: Int? = null
): AdjustedEditorTarget? {
    val original = state.courses.firstOrNull { it.id == courseId } ?: return null
    val adjustment = scheduleAdjustmentForDate(state.config, date)
    val originalDate = adjustment?.sourceDate?.let(LocalDate::parse) ?: date
    val originalWeek = adjustedTeachingWeekForDate(state.config, originalDate) ?: occurrenceWeek ?: return null
    val message = if (adjustment?.sourceDate != null) {
        "$date 补 $originalDate（第 $originalWeek 周）的课。这里编辑原课程，修改也会同步到对应补课安排。"
    } else if (adjustment != null) {
        "$date 已停课。这里编辑保留的原课程；当天是否上课由调休安排决定。"
    } else null
    return AdjustedEditorTarget(
        original, originalWeek, message, adjustment?.let { if (it.sourceDate == null) "停" else "补" }
    )
}
