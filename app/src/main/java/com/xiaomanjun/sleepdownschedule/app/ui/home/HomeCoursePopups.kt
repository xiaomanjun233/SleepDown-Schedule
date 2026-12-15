package com.xiaomanjun.sleepdownschedule.app.ui.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.domain.schedule.adjustedTeachingWeekForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleAdjustmentForDate
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorSourceHandoff
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseCopyController
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseCopyOverlay
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseOverlapOverlay
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseShortcutController
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseShortcutOverlay
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseShortcutRequest
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.OverlapEditorTarget
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapController
import com.xiaomanjun.sleepdownschedule.model.AppState
import java.time.LocalDate

/** Keep the shortcut above the copy layer, with the overlap preview drawn last. */
@Composable
internal fun HomeCoursePopups(
    currentSchedule: State<AppState>,
    visualState: AppState,
    scene: HomeSceneSources,
    overlays: HomeOverlayBackdrops,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    homeSidebarState: HomeSidebarState,
    courseCopy: CourseCopyController,
    courseShortcuts: CourseShortcutController,
    courseOverlapPreview: ScheduleOverlapController,
    onEdit: (CourseShortcutRequest, CourseEditorSourceHandoff?) -> Boolean,
    onSave: (List<CourseEntity>, List<CourseEntity>, Int?) -> Unit,
    onDelete: (List<CourseEntity>, Int?) -> Unit
) {
    val state by currentSchedule
    CourseCopyOverlay(courseCopy, visualState.config, scene.centeredDialog, scene.background)
    CourseShortcutOverlay(
        controller = courseShortcuts,
        config = visualState.config,
        backdrop = scene.centeredDialog,
        cardBackdrop = scene.background,
        onEdit = onEdit,
        onCopy = { source, draft -> courseCopy.begin(source, draft) },
        onRemove = { course, week -> onDelete(listOf(course), week) }
    )
    CourseOverlapOverlay(
        controller = courseOverlapPreview,
        state = state,
        periods = visualState.periods,
        config = visualState.config,
        adaptiveMetrics = homeAdaptiveMetrics,
        contentInsets = PaddingValues(
            start = homeSidebarState.targetContentInset,
            top = homeSidebarState.targetContentTopInset,
            end = homeSidebarState.endInset
        ),
        backdrop = overlays.overlap,
        cardBackdrop = overlays.overlapCard,
        resolveEditorTarget = { entry ->
            if (entry.editingAllowed) {
                OverlapEditorTarget(
                    course = entry.course,
                    targetWeek = entry.week,
                    contextMessage = null
                )
            } else {
                val date = entry.adjustedOccurrenceDate
                val original = state.courses.firstOrNull { it.id == entry.course.id }
                if (date != null && original != null) {
                    val adjustment = scheduleAdjustmentForDate(state.config, date)
                    val originalDate = adjustment?.sourceDate?.let(LocalDate::parse) ?: date
                    val originalWeek = adjustedTeachingWeekForDate(state.config, originalDate)
                    val message = if (adjustment?.sourceDate != null) {
                        "$date 补 $originalDate（第 ${originalWeek ?: entry.week} 周）的课。这里编辑原课程，修改也会同步到对应补课安排。"
                    } else if (adjustment != null) {
                        "$date 已停课。这里编辑保留的原课程；当天是否上课由调休安排决定。"
                    } else null
                    OverlapEditorTarget(
                        course = original,
                        targetWeek = originalWeek ?: entry.week,
                        contextMessage = message
                    )
                } else null
            }
        },
        onSaveCourse = onSave,
        onDeleteCourse = onDelete
    )
}
