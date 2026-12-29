package com.xiaomanjun.sleepdownschedule.feature.course.editor

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.ui.layout.contentRectPx

/**
 * Shared target bounds for floating course editors across both the morphing editor host
 * and the overlap preview center-dialog editor host.
 */
internal fun courseEditorDialogRect(
    rootSize: IntSize,
    density: Density,
    adaptiveMetrics: HomeAdaptiveMetrics,
    contentInsets: PaddingValues,
    layoutDirection: LayoutDirection,
    hasDeleteAction: Boolean = true,
): Rect = with(density) {
    // A new or copied course omits the bottom action and its section gap. Choose the
    // target before the morph starts, so typing or wrapping text never moves the shell.
    val heightLimit = when {
        !hasDeleteAction -> 540.dp
        adaptiveMetrics.isLargeScreen -> 640.dp
        else -> 600.dp
    }
    if (rootSize.width <= 0 || rootSize.height <= 0) {
        Rect.Zero
    } else if (adaptiveMetrics.isLargeScreen) {
        val window = adaptiveMetrics.contentRectPx(rootSize, density.density)
        val leftEdge = window.left + contentInsets.calculateLeftPadding(layoutDirection).toPx()
        val rightEdge = (window.right - contentInsets.calculateRightPadding(layoutDirection).toPx())
            .coerceAtLeast(leftEdge + 1f)
        val topEdge = maxOf(window.top, (adaptiveMetrics.safeTop + contentInsets.calculateTopPadding()).toPx())
        val content = Rect(leftEdge, topEdge, rightEdge, window.bottom.coerceAtLeast(topEdge + 1f))
        val minWidth = minOf(600.dp.toPx(), content.width)
        val maxWidth = minOf(680.dp.toPx(), content.width).coerceAtLeast(minWidth)
        val maxHeight = minOf(content.height * 0.82f, heightLimit.toPx()).coerceAtLeast(
            minOf(content.height, 420.dp.toPx())
        )
        val left = content.left + (content.width - maxWidth) / 2f
        val top = content.top + (content.height - maxHeight) / 2f
        Rect(left, top, left + maxWidth, top + maxHeight)
    } else {
        val maxWidth = minOf(rootSize.width * 0.92f, 600.dp.toPx())
        val maxHeight = minOf(rootSize.height * 0.82f, heightLimit.toPx())
        val left = (rootSize.width - maxWidth) / 2f
        val top = (rootSize.height - maxHeight) / 2f
        Rect(left, top, left + maxWidth, top + maxHeight)
    }
}

@Composable
internal fun rememberCourseEditorFormData(state: AppState): CourseEditorFormData =
    remember(state.config, state.periods, state.courses, state.timetableCatalog) {
        CourseEditorFormData(
            config = state.config,
            periods = state.periods,
            courses = state.courses,
            timetableCatalog = state.timetableCatalog
        )
    }

/**
 * Owns host-level editing session state for a single mounted course editor target:
 * - Draft & unsaved-exit confirmation belong to [NormalizedCourseEditorScreen].
 * - Retained exit content & transition motion belong to each entry overlay host.
 * - This session bridges dismissal confirmation, guards in-flight create/copy submissions,
 *   and keeps save/delete routing identical across standard and overlap-hosted editors.
 */
@Stable
internal class CourseEditorHostSession {
    var saving by mutableStateOf(false)
        private set

    var dismissHandler by mutableStateOf<(() -> Unit)?>(null)
        private set

    fun updateDismissHandler(handler: (() -> Unit)?) {
        dismissHandler = handler
    }

    fun requestDismiss(
        onBeforeDismiss: () -> Unit = {},
        onCloseDirectly: () -> Unit,
    ) {
        if (saving) return
        onBeforeDismiss()
        dismissHandler?.invoke() ?: onCloseDirectly()
    }

    fun dismissDirectly(onCloseDirectly: () -> Unit) {
        if (!saving) onCloseDirectly()
    }

    fun submitSave(
        originals: List<CourseEntity>,
        edited: List<CourseEntity>,
        creating: Boolean,
        copyDraft: CourseEntity?,
        sourceScheduleId: Int,
        targetWeek: Int?,
        onSave: (originals: List<CourseEntity>, edited: List<CourseEntity>, targetWeek: Int?) -> Unit,
        onCreate: ((List<CourseEntity>, (Boolean) -> Unit) -> Unit)? = null,
        onCopy: ((List<CourseEntity>, (Boolean) -> Unit) -> Unit)? = null,
    ) {
        when {
            creating && onCreate != null -> {
                if (saving) return
                saving = true
                onCreate(edited.map { it.copy(id = 0, scheduleId = sourceScheduleId) }) { success ->
                    if (!success) saving = false
                }
            }
            copyDraft != null && onCopy != null -> {
                if (saving) return
                saving = true
                onCopy(edited.map { it.copy(id = 0, scheduleId = copyDraft.scheduleId) }) { success ->
                    if (!success) saving = false
                }
            }
            else -> onSave(originals, edited, targetWeek)
        }
    }

    fun submitDelete(
        courses: List<CourseEntity>,
        targetWeek: Int?,
        onDelete: (courses: List<CourseEntity>, targetWeek: Int?) -> Unit,
    ) {
        onDelete(courses, targetWeek)
    }
}

@Composable
internal fun rememberCourseEditorHostSession(vararg keys: Any?): CourseEditorHostSession =
    remember(*keys) { CourseEditorHostSession() }
