package com.xiaomanjun.sleepdownschedule.feature.course.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.CardForeground
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.MorphCurveContinuity
import com.xiaomanjun.sleepdownschedule.glass.LiquidMorphController
import com.xiaomanjun.sleepdownschedule.glass.LiquidMorphControllerBridge
import com.xiaomanjun.sleepdownschedule.glass.LiquidMorphPhase

enum class CourseEditorOverlayPhase {
    Idle,
    Preparing,
    Opening,
    Open,
    Closing,
    Disposing
}

@Stable
class CourseEditorMotionState internal constructor() {
    val progress = Animatable(0f)
    internal val curveContinuity = MorphCurveContinuity()
    var hasInterrupted by mutableStateOf(false)
        private set
    internal val retarget = com.xiaomanjun.sleepdownschedule.core.ui.interaction.MorphRetargetState()
    val backgroundZoom = Animatable(1f)
    internal val backgroundRetarget = com.xiaomanjun.sleepdownschedule.core.ui.interaction.MorphRetargetState(
        1f..CourseEditorMotion.BackgroundZoomOpenScale)
    private val controllerBridge = LiquidMorphControllerBridge { "course-editor" }
    val liquidMorphController: LiquidMorphController get() = controllerBridge.controller
    private var currentPhase by mutableStateOf(CourseEditorOverlayPhase.Idle)
    var phase: CourseEditorOverlayPhase
        get() = currentPhase
        internal set(value) {
            if (currentPhase == value) return
            if ((currentPhase == CourseEditorOverlayPhase.Opening && value == CourseEditorOverlayPhase.Closing ||
                    currentPhase == CourseEditorOverlayPhase.Closing && value == CourseEditorOverlayPhase.Opening) &&
                progress.value > 0.00001f && progress.value < 0.99999f) hasInterrupted = true
            when (value) {
                CourseEditorOverlayPhase.Preparing, CourseEditorOverlayPhase.Idle -> {
                    curveContinuity.reset()
                    hasInterrupted = false
                }
                CourseEditorOverlayPhase.Opening, CourseEditorOverlayPhase.Closing ->
                    curveContinuity.redirect(progress.value, value == CourseEditorOverlayPhase.Closing,
                        if (value == CourseEditorOverlayPhase.Closing) CourseEditorMotion.CloseDurationMillis else CourseEditorMotion.OpenDurationMillis)
                else -> Unit
            }
            currentPhase = value
            controllerBridge.synchronize(
                when (value) {
                    CourseEditorOverlayPhase.Idle -> LiquidMorphPhase.Idle
                    CourseEditorOverlayPhase.Preparing -> LiquidMorphPhase.Preparing
                    CourseEditorOverlayPhase.Opening -> LiquidMorphPhase.Opening
                    CourseEditorOverlayPhase.Open -> LiquidMorphPhase.Open
                    CourseEditorOverlayPhase.Closing -> LiquidMorphPhase.Closing
                    CourseEditorOverlayPhase.Disposing -> LiquidMorphPhase.Released
                }
            )
        }
    var closingSourceBoundsOverride by mutableStateOf<Rect?>(null)
        internal set
    var closingCourseOverride by mutableStateOf<CourseEntity?>(null)
        internal set

    fun retractTo(boundsInRoot: Rect?, course: CourseEntity? = null) {
        closingSourceBoundsOverride = boundsInRoot
        closingCourseOverride = course
    }
}

@Composable
fun rememberCourseEditorMotionState(): CourseEditorMotionState = remember { CourseEditorMotionState() }

class CourseEditorSourceHandoff(
    val backgroundDepth: Float,
    internal val awaitReady: suspend () -> Unit,
    internal val release: () -> Unit,
    internal val bindProgress: (((() -> Float)?) -> Unit)? = null,
    internal val shouldPreserveBackgroundOnClose: (() -> Boolean)? = null,
    internal val onCloseFinished: (() -> Unit)? = null
)

internal data class CourseEditorOverlayRequest(
    val course: CourseEntity,
    val targetWeek: Int?,
    val sourceBoundsInRoot: Rect?,
    val sourceIsDayCard: Boolean = false,
    val copyDraft: CourseEntity? = null,
    internal val sourceGrid: CourseEditorWeekGrid? = null,
    val contextMessage: String? = null,
    val sourceAdjustmentLabel: String? = null,
    val sourceClipBoundsInRoot: Rect? = null,
    val sourceDayAppearance: CourseEditorDayAppearance? = null,
    val sourceHandoff: CourseEditorSourceHandoff? = null,
    val creating: Boolean = false,
    val sourceWeekAppearance: CourseEditorWeekAppearance? = null,
    val sourceForeground: CardForeground? = null,
)
