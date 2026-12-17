package com.xiaomanjun.sleepdownschedule.feature.home.week

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapEntry

@Stable
data class WeekLayerMotion(
    val direction: Int = 0,
    val outgoing: Boolean = false,
    val layerOffset: Animatable<Float, AnimationVector1D>? = null,
    val layerTravel: Float = 1f,
    val gestureOffset: () -> Float = { 0f }
)

@Immutable
internal data class WeekRailClockSpec(
    val day: Int? = null,
    val periods: List<PeriodEntity> = emptyList(),
    val courseId: Long? = null
)

@Immutable
data class WeekGridEditState(
    val editMode: Boolean = false,
    val editWeek: Int = 1,
    val allWeekCourses: List<CourseEntity> = emptyList(),
    val conflictFocusCourseId: Long? = null,
    val conflictFocusCourseKey: String? = null,
    val activeOverlayCourseId: Long? = null,
    val activeOverlayTargetKey: String? = null,
    val activeOverlayTargetWeek: Int = 0,
    val canSelectAddSlot: Boolean = false
)

@Immutable
data class WeekGridEditActions(
    val onEnterEditMode: () -> Unit = {},
    val onUpdateSingleWeekCourse: (CourseEntity, CourseEntity) -> Unit = { _, _ -> },
    val onResolveCourseConflict: (CourseEntity, CourseEntity) -> Unit = { _, _ -> },
    val onDeleteSingleWeekCourse: (CourseEntity) -> Unit = {},
    val onStartWeekEditOverlay: (WeekEditOverlayRequest) -> Unit = {},
    val onDragWeekEditOverlay: (Offset) -> Unit = {},
    val onFinishMoveOverlay: (Velocity) -> Unit = {},
    val onFinishResizeOverlay: (Velocity) -> Unit = {},
    val onCancelWeekEditOverlay: () -> Unit = {},
    val onBlankLongPress: () -> Unit = {},
    val onCourseClick: (CourseEntity, Rect?) -> Unit = { _, _ -> }
)

@Immutable
internal data class WeekGridMetrics(
    val periods: List<PeriodEntity>,
    val cardHeight: Dp,
    val cardColor: ComposeColor,
    val emptyBackground: ComposeColor = ComposeColor.Transparent,
    val timeGrid: WeekTimeSlotGrid,
    val timeLabelHeight: Float,
    val gridColumnWidth: Dp = 0.dp,
    val periodRowHeight: Dp = cardHeight,
    val weekdayCount: Int = 7
)

@Immutable
internal data class WeekDayColumnData(
    val dayIndex: Int,
    val renderedSegments: List<WeekRenderedSegment>,
    val visibleCardBounds: List<Pair<Float, Float>>,
    val referenceCards: List<NonCurrentWeekCard> = emptyList(),
    val holidayLabel: String? = null,
    val tailCardOrder: Map<String, Float>,
    val tailColumnFraction: Float?,
    val shortcutPivotX: Float,
    val editingAllowed: Boolean = true,
    val muted: Boolean = false
)

@Immutable
data class WeekCourseCardGeometry(
    val height: Dp,
    val topInGrid: Dp,
    val dayIndex: Int = 1,
    val periodIndex: Int = 1,
    val gridColumnWidth: Dp = 0.dp,
    val cardLayoutWidth: Dp = (gridColumnWidth - 4.dp).coerceAtLeast(1.dp),
    val periodRowHeight: Dp = height,
    val weekdayCount: Int = 7,
    val shortcutPivotX: Float = 0.5f,
    val stackIndex: Int = 0,
    val cardOrderFraction: Float? = null,
    val columnOrderFraction: Float? = null
)

@Immutable
data class WeekCourseOverlapInfo(
    val entries: List<ScheduleOverlapEntry> = emptyList(),
    val entryKey: String = "",
    val showBadge: Boolean = false
)

@Stable
internal data class WeekScheduleBackdrops(
    val backdrop: Backdrop?,
    val floatingCourseBackdrop: Backdrop? = backdrop,
    val headerBackdrop: Backdrop? = backdrop
)

@Immutable
internal data class WeekScheduleHostCallbacks(
    val onSwipeWeek: (Int) -> Unit,
    val onContentUnderTopBarChange: (Boolean) -> Unit,
    val onWeekHeaderPreview: (Int?) -> Unit = {},
    val onWeekJumpSettled: (Int) -> Unit = {},
    val onRenderedCardCountChanged: (Int) -> Unit = {},
    val onBlankLongPress: () -> Unit = {},
    val onCourseClick: (CourseEntity, Int, Rect?) -> Unit
)

@Immutable
internal data class WeekScheduleEditCallbacks(
    val weekEditMode: Boolean = false,
    val conflictFocusCourseId: Long? = null,
    val conflictFocusCourseKey: String? = null,
    val onEnterWeekEditMode: () -> Unit = {},
    val onUpdateCourseSingleWeek: (CourseEntity, CourseEntity, Int) -> Unit = { _, _, _ -> },
    val onResolveCourseConflict: (CourseEntity, CourseEntity, Int) -> Unit = { _, _, _ -> },
    val onDeleteCourseSingleWeek: (CourseEntity, Int) -> Unit = { _, _ -> }
)
