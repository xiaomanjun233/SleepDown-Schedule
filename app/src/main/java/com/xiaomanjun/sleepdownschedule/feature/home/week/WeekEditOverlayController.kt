package com.xiaomanjun.sleepdownschedule.feature.home.week

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Velocity
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.WeekParity
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LauncherDragInertia
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LauncherDragMotion
import com.xiaomanjun.sleepdownschedule.domain.schedule.coursesVisibleInWeek
import com.xiaomanjun.sleepdownschedule.domain.schedule.occurrenceOverrideKey
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

enum class WeekEditOverlayMode {
    Move,
    Resize
}

data class WeekEditOverlayRequest(
    val mode: WeekEditOverlayMode,
    val course: CourseEntity,
    val sourceBounds: Rect,
    val dayIndex: Int,
    val periodIndex: Int,
    val currentSpan: Int,
    val maxSpan: Int,
    val gridColumnWidthPx: Float,
    val periodRowHeightPx: Float,
    val periodIndexes: List<Int>,
    val weekCourses: List<CourseEntity>,
    val editWeek: Int,
    val weekdayCount: Int,
    val initialPointerPosition: Offset,
    val destinationWeek: Int = editWeek,
    val rowTopsPx: List<Float> = emptyList(),
    val weekdays: List<Int> = emptyList(),
    val pickupScale: Float = LauncherDragMotion.WidgetScale,
    val largeScreen: Boolean = false,
    val followLimitPx: Float = 14f,
)

internal data class WeekEditNeighborRippleTransform(
    val translationFactor: Float,
    val scale: Float,
    val rotationFactor: Float
)

internal data class WeekEditLandingRipple(val centerInScrollContent: Offset, val radiusPx: Float, val week: Int)

internal data class WeekEditLandingImpactTransform(
    val translationFactor: Float,
    val scaleX: Float,
    val scaleY: Float
)

internal fun weekEditLandingImpactTransform(progress: Float): WeekEditLandingImpactTransform {
    val safeProgress = progress.coerceIn(0f, 1f)
    fun smooth(value: Float): Float {
        val clamped = value.coerceIn(0f, 1f)
        return clamped * clamped * (3f - 2f * clamped)
    }
    val zScale = when {
        safeProgress <= 0.18f -> 1f - 0.095f * smooth(safeProgress / 0.18f)
        safeProgress <= 0.46f -> 0.905f + 0.155f * smooth((safeProgress - 0.18f) / 0.28f)
        safeProgress <= 0.72f -> 1.060f - 0.080f * smooth((safeProgress - 0.46f) / 0.26f)
        else -> 0.980f + 0.020f * smooth((safeProgress - 0.72f) / 0.28f)
    }
    return WeekEditLandingImpactTransform(
        translationFactor = 0f,
        scaleX = zScale,
        scaleY = zScale
    )
}

internal fun weekEditNeighborRippleTransform(
    distancePx: Float,
    radiusPx: Float,
    progress: Float,
    horizontalDirection: Float = 0f
): WeekEditNeighborRippleTransform {
    val safeRadius = radiusPx.coerceAtLeast(1f)
    val distanceRatio = (distancePx / safeRadius).coerceIn(0f, 1f)
    // Adjacent cards respond at contact; only the outer rings wait for wave propagation.
    val delayedStart = ((distanceRatio - 0.30f) / 0.70f).coerceAtLeast(0f) * 0.28f
    val arrival = (progress.coerceIn(0f, 1f) - delayedStart) / (1f - delayedStart)
    if (distanceRatio >= 1f || arrival <= 0f || arrival >= 1f) {
        return WeekEditNeighborRippleTransform(0f, 1f, 0f)
    }
    val safeArrival = arrival.coerceIn(0f, 1f)
    // Both the envelope and wave start/end at zero, so their product settles smoothly without
    // the squared envelope's long, almost invisible onset after the card has already landed.
    val smoothEnvelope = sin(Math.PI.toFloat() * safeArrival)
    val distanceAttenuation = (1f - distanceRatio).pow(0.72f)
    val damping = exp(-1.15f * safeArrival)
    val attenuation = distanceAttenuation * smoothEnvelope * damping
    // Two and a half deliberately slow Z cycles. The final half-cycle and zero-slope envelope
    // converge on the resting scale without a velocity discontinuity.
    val zWave = -sin(safeArrival * Math.PI.toFloat() * 5f) * attenuation
    return WeekEditNeighborRippleTransform(
        translationFactor = 0f,
        scale = 1f + zWave * 0.105f,
        rotationFactor = horizontalDirection.coerceIn(-1f, 1f) * zWave * 0f
    )
}

internal fun weekEditCommitTargetPresent(
    courses: List<CourseEntity>,
    targetKey: String?,
    targetWeek: Int
): Boolean {
    if (targetKey == null || targetWeek <= 0) return false
    return coursesVisibleInWeek(courses, targetWeek).any {
        it.occurrenceOverrideKey() == targetKey
    }
}

internal val LocalWeekEditMotionState = compositionLocalOf<WeekEditOverlayController?> { null }

@Composable
internal fun rememberWeekEditOverlayController(
    scrollState: ScrollState,
    scheduleId: Int
): WeekEditOverlayController {
    val scope = rememberCoroutineScope()
    return remember(scope, scrollState, scheduleId) {
        WeekEditOverlayController(scope, scrollState)
    }
}

@androidx.compose.runtime.Stable
internal class WeekEditOverlayController(
    private val scope: CoroutineScope,
    private val scrollState: ScrollState
) {
    var request by mutableStateOf<WeekEditOverlayRequest?>(null)
        private set
    var rootOwnsMoveGesture by mutableStateOf(false)

    fun moveToWeek(week: Int, courses: List<CourseEntity>) {
        val current = request ?: return
        if (gestureActive && current.mode == WeekEditOverlayMode.Move) {
            request = current.copy(destinationWeek = week, weekCourses = courses)
        }
    }
    var handoff by mutableStateOf<WeekEditHandoff?>(null)
        private set
    val committedTargetKey get() = handoff?.key
    val committedTargetWeek get() = handoff?.week ?: 0
    private var liftAnimation: Job? = null
    private var flightJob: Job? = null
    private var transferJob: Job? = null

    private val overlayX = Animatable(0f)
    private val overlayY = Animatable(0f)
    private val overlayHeight = Animatable(0f)
    private val overlayScale = Animatable(1f)
    private val overlayAlpha = Animatable(1f)
    private val overlayLift = Animatable(0f)
    private val dropBlur = Animatable(0f)
    private val inertia = LauncherDragInertia()
    val renderedOffset: Offset get() =
        if (directManipulation && request?.mode == WeekEditOverlayMode.Move) inertia.position
        else Offset(offsetX, offsetY)
    private var resizeDisplacement = 0f
    var resizeGap by mutableFloatStateOf(0f)
        private set
    private var resizeBlur by mutableFloatStateOf(0f)
    val blurAmount: Float get() {
        val current = request ?: return 0f
        return when {
            !gestureActive -> dropBlur.value
            current.mode == WeekEditOverlayMode.Resize -> resizeBlur
            else -> LauncherDragMotion.pickupBlur(scale, current.pickupScale, current.sourceBounds.width)
        }
    }
    private var scrollCompensationY by mutableFloatStateOf(0f)
    private var autoScrollDirection = 0
    private var autoScrollJob: Job? = null
    private var dragPointerX by mutableFloatStateOf(0f)
    private var dragPointerY by mutableFloatStateOf(0f)
    private var gestureTargetX by mutableFloatStateOf(0f)
    private var gestureTargetY by mutableFloatStateOf(0f)
    private var gestureTargetHeight by mutableFloatStateOf(0f)
    private var releaseFrameX by mutableFloatStateOf(0f)
    private var releaseFrameY by mutableFloatStateOf(0f)
    private var releaseFrameHeight by mutableFloatStateOf(0f)
    private var releaseFrameActive by mutableStateOf(false)
    private var directManipulation by mutableStateOf(false)
    private var realCardCenterInScrollContent = Offset.Zero
    private val landingRippleAnimation = Animatable(1f)
    private var landingRippleJob: Job? = null
    var landingRipple by mutableStateOf<WeekEditLandingRipple?>(null)
        private set
    val landingRippleProgress: Float get() = landingRippleAnimation.value
    var gestureActive by mutableStateOf(false)
        private set
    var realCardVisible by mutableStateOf(false)
        private set

    private val tuckUnderProgressAnim = Animatable(0f)
    var tuckUnderHostCourse by mutableStateOf<CourseEntity?>(null)
        private set
    var tuckUnderHostBounds by mutableStateOf<Rect?>(null)
        private set
    var tuckUnderHostWeek by mutableIntStateOf(0)
        private set
    var tuckUnderOverlapCount by mutableIntStateOf(0)
        private set
    private val visibleCourseBounds = mutableMapOf<Pair<Int, Long>, Rect>()

    val tuckUnderActive: Boolean
        get() = tuckUnderHostCourse != null && tuckUnderHostBounds != null
    val tuckUnderProgress: Float
        get() = tuckUnderProgressAnim.value

    fun liveTuckUnderHostBounds(): Rect? =
        tuckUnderHostBounds?.translate(0f, -scrollState.value.toFloat())

    fun reportCourseBounds(week: Int, courseId: Long, bounds: Rect?) {
        if (bounds == null || bounds.isEmpty) return
        visibleCourseBounds[week to courseId] = bounds.translate(0f, scrollState.value.toFloat())
    }

    fun hidesTuckedHost(courseId: Long, week: Int): Boolean =
        request != null &&
            !realCardVisible &&
            tuckUnderActive &&
            tuckUnderHostWeek == week &&
            tuckUnderHostCourse?.id == courseId

    val offsetX: Float get() =
        when {
            releaseFrameActive -> releaseFrameX
            directManipulation && request?.mode == WeekEditOverlayMode.Move -> gestureTargetX
            else -> overlayX.value
        }
    val offsetY: Float get() =
        when {
            releaseFrameActive -> releaseFrameY
            directManipulation && request?.mode == WeekEditOverlayMode.Move -> gestureTargetY
            else -> overlayY.value
        }
    val height: Float get() =
        when {
            releaseFrameActive -> releaseFrameHeight
            directManipulation -> gestureTargetHeight
            else -> overlayHeight.value
        }
    // Only the lifted card trails the finger. Preview and save share the same
    // logical height even when a release arrives before the next display frame.
    val renderedHeight: Float get() {
        val active = request
        if (!directManipulation || active?.mode != WeekEditOverlayMode.Resize) return height
        val dy = inertia.position.y
        return if (dy == 0f) active.sourceBounds.height
        else active.resizedHeight(active.sourceBounds.height, dy, resizeGap)
    }
    val scale: Float get() = overlayScale.value
    val alpha: Float get() = overlayAlpha.value
    val liftProgress: Float get() = overlayLift.value
    val pointerPosition: Offset get() = Offset(dragPointerX, dragPointerY)
    val gridOffsetY: Float get() = offsetY + scrollCompensationY
    val gridScrollCompensationY: Float get() = scrollCompensationY

    private fun resetGesture(next: WeekEditOverlayRequest?) {
        autoScrollJob?.cancel()
        liftAnimation?.cancel()
        flightJob?.cancel()
        transferJob?.cancel()
        stopLandingRipple()
        inertia.reset()
        resizeDisplacement = 0f
        resizeGap = 0f
        handoff = null
        request = next
        gestureActive = next != null
        directManipulation = next != null
        realCardVisible = false
        scrollCompensationY = 0f
        autoScrollDirection = 0
        gestureTargetX = 0f
        gestureTargetY = 0f
        gestureTargetHeight = next?.sourceBounds?.height ?: 0f
        releaseFrameX = 0f
        releaseFrameY = 0f
        releaseFrameHeight = gestureTargetHeight
        releaseFrameActive = false
        dragPointerX = next?.initialPointerPosition?.x ?: 0f
        dragPointerY = next?.initialPointerPosition?.y ?: 0f
        tuckUnderHostCourse = null
        tuckUnderHostBounds = null
        tuckUnderHostWeek = 0
        tuckUnderOverlapCount = 0
    }

    fun clear() {
        resetGesture(null)
        visibleCourseBounds.clear()
        scope.launch { if (request == null) tuckUnderProgressAnim.snapTo(0f) }
    }

    fun start(nextRequest: WeekEditOverlayRequest) {
        resetGesture(nextRequest)
        rootOwnsMoveGesture = false
        liftAnimation = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            tuckUnderProgressAnim.snapTo(0f)
            overlayX.snapTo(0f)
            overlayY.snapTo(0f)
            overlayHeight.snapTo(nextRequest.sourceBounds.height)
            overlayScale.snapTo(1f)
            resizeBlur = 0f
            dropBlur.snapTo(0f)
            overlayAlpha.snapTo(1f)
            overlayLift.snapTo(0f)
            if (nextRequest.mode == WeekEditOverlayMode.Move) {
                launch { overlayScale.animateTo(nextRequest.pickupScale, LauncherDragMotion.pickup) }
            }
            launch { overlayLift.animateTo(1f, LauncherDragMotion.pickup) }
        }
    }

    fun drag(
        delta: Offset,
        screenHeightPx: Float,
        edgePx: Float,
        resizePaddingPx: Float
    ) {
        val activeRequest = request ?: return
        when (activeRequest.mode) {
            WeekEditOverlayMode.Move -> {
                // Keep the logical target on the pointer event itself. Queuing these additions in
                // animation coroutines made fast drags accumulate a visible one-to-two-frame lag.
                gestureTargetX += delta.x
                gestureTargetY += delta.y
                inertia.move(scope, Offset(gestureTargetX, gestureTargetY), activeRequest.followLimitPx)
                dragPointerX += delta.x
                dragPointerY += delta.y
                updateEdgeScroll(activeRequest, screenHeightPx, edgePx)
            }
            WeekEditOverlayMode.Resize -> {
                val previousHeight = gestureTargetHeight
                resizeDisplacement += delta.y
                resizeGap = resizePaddingPx
                val raw = activeRequest.resizedHeight(activeRequest.sourceBounds.height, resizeDisplacement, resizeGap)
                gestureTargetHeight = activeRequest.resizeFrameHeight(raw, resizeGap)
                inertia.resize(scope, Offset(0f, gestureTargetHeight - activeRequest.sourceBounds.height))
                dragPointerX += delta.x
                dragPointerY += gestureTargetHeight - previousHeight
                val snapped = activeRequest.heightForSpan(activeRequest.spanForHeight(gestureTargetHeight, resizeGap), gap = resizePaddingPx)
                resizeBlur = LauncherDragMotion.resizeBlur(0f, gestureTargetHeight - snapped)
            }
        }
    }

    // Keep the logical target for committing the span. Land from the last frame
    // actually shown, and never transfer a height delta into the card's position.
    private fun freezeGesture(): Offset {
        val offset = inertia.freeze()
        if (request?.mode != WeekEditOverlayMode.Resize) return offset
        gestureTargetHeight = renderedHeight
        return Offset.Zero
    }

    fun cancelGesture() {
        val activeRequest = request ?: return
        autoScrollJob?.cancel()
        val blur = blurAmount
        gestureActive = false
        liftAnimation?.cancel()
        val pose = freezeGesture()
        flightJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            overlayX.snapTo(pose.x)
            overlayY.snapTo(pose.y)
            overlayHeight.snapTo(gestureTargetHeight)
            directManipulation = false
            coroutineScope {
                if (blur > 0f) launch {
                    dropBlur.snapTo(blur)
                    dropBlur.animateTo(0f, LauncherDragMotion.settle)
                }
                launch { overlayX.animateTo(0f, LauncherDragMotion.reversePosition) }
                launch { overlayY.animateTo(-scrollCompensationY, LauncherDragMotion.reversePosition) }
                launch { overlayHeight.animateTo(activeRequest.sourceBounds.height, LauncherDragMotion.reversePosition) }
                launch { overlayScale.animateTo(1f, LauncherDragMotion.settle) }
                launch { overlayLift.animateTo(0f, LauncherDragMotion.settle) }
            }
            if (request === activeRequest) clear()
        }
    }

    fun finishMove(
        velocity: Velocity,
        canMoveToWeekday: (Int) -> Boolean = { true },
        onUpdateCourseSingleWeek: (CourseEntity, CourseEntity, Int) -> Unit
    ): Boolean {
        val activeRequest = request ?: return false
        if (!gestureActive || activeRequest.mode != WeekEditOverlayMode.Move) return false
        autoScrollJob?.cancel()
        gestureActive = false
        val target = activeRequest.moveTarget(gestureTargetX, gestureTargetY + scrollCompensationY)
        val edited = activeRequest.course.copy(weekday = target.weekday, periods = target.periods,
            weeks = listOf(activeRequest.destinationWeek), weekParity = WeekParity.ALL)
        val crossingWeek = activeRequest.destinationWeek != activeRequest.editWeek
        val canSave = canCommitWeekCourseEditMove(
            target = target,
            canMoveToWeekday = canMoveToWeekday(target.weekday),
            crossingWeek = crossingWeek,
            original = activeRequest.course,
            edited = edited
        )
        val targetX = if (canSave) activeRequest.columnDeltaTo(target.weekday) * activeRequest.gridColumnWidthPx else 0f
        val targetY = if (canSave) {
            activeRequest.rowTopFor(target.periods.firstOrNull() ?: activeRequest.periodIndex) -
                activeRequest.rowTopFor(activeRequest.periodIndex) - scrollCompensationY
        } else {
            -scrollCompensationY
        }
        if (canSave) {
            val overlapOutcome = predictWeekEditOverlapOutcome(
                original = activeRequest.course,
                edited = edited,
                weekCourses = activeRequest.weekCourses,
                periodIndexes = activeRequest.periodIndexes,
                week = activeRequest.destinationWeek
            )
            handoff = WeekEditHandoff(edited.occurrenceOverrideKey(), activeRequest.destinationWeek, alreadySaved = false)
            beginLandingFlight(
                targetX = targetX,
                targetY = targetY,
                targetHeight = activeRequest.heightForSpan(activeRequest.currentSpan, target.periods.first(), activeRequest.heightForSpan(activeRequest.currentSpan) - activeRequest.sourceBounds.height).coerceAtLeast(1f),
                releaseVelocity = velocity,
                overlappedHost = if (overlapOutcome.movedCardEndsBehindFront) overlapOutcome.frontHostCourse else null,
                hostWeek = activeRequest.destinationWeek,
                overlapCount = overlapOutcome.overlapCount
            )
            onUpdateCourseSingleWeek(activeRequest.course, edited, activeRequest.editWeek)
        } else {
            // The original occurrence is already a real card, so it can take over immediately.
            handoff = WeekEditHandoff(activeRequest.course.occurrenceOverrideKey(), activeRequest.editWeek, alreadySaved = true)
            beginLandingFlight(
                targetX = targetX,
                targetY = targetY,
                targetHeight = activeRequest.sourceBounds.height,
                releaseVelocity = velocity
            )
        }
        return canSave
    }

    fun finishResize(
        velocity: Velocity,
        resizePaddingPx: Float,
        onUpdateCourseSingleWeek: (CourseEntity, CourseEntity, Int) -> Unit
    ) {
        val activeRequest = request ?: return
        if (!gestureActive || activeRequest.mode != WeekEditOverlayMode.Resize) return
        gestureActive = false
        val target = activeRequest.resizeTarget(gestureTargetHeight, resizePaddingPx)
        val edited = activeRequest.course.copy(periods = target.periods)
        val canSave = canCommitWeekCourseEditResize(
            target = target,
            original = activeRequest.course,
            edited = edited
        )
        val targetHeight = if (canSave) {
            activeRequest.heightForSpan(target.periods.size, gap = resizePaddingPx)
        } else {
            activeRequest.sourceBounds.height
        }
        if (canSave) {
            val overlapOutcome = predictWeekEditOverlapOutcome(
                original = activeRequest.course,
                edited = edited,
                weekCourses = activeRequest.weekCourses,
                periodIndexes = activeRequest.periodIndexes,
                week = activeRequest.editWeek
            )
            handoff = WeekEditHandoff(edited.copy(weeks = listOf(activeRequest.editWeek)).occurrenceOverrideKey(), activeRequest.editWeek, alreadySaved = false)
            beginLandingFlight(
                targetX = 0f,
                targetY = 0f,
                targetHeight = targetHeight,
                releaseVelocity = Velocity(0f, velocity.y),
                overlappedHost = if (overlapOutcome.movedCardEndsBehindFront) overlapOutcome.frontHostCourse else null,
                hostWeek = activeRequest.editWeek,
                overlapCount = overlapOutcome.overlapCount
            )
            onUpdateCourseSingleWeek(activeRequest.course, edited, activeRequest.editWeek)
        } else {
            handoff = WeekEditHandoff(activeRequest.course.occurrenceOverrideKey(), activeRequest.editWeek, alreadySaved = true)
            beginLandingFlight(
                targetX = 0f,
                targetY = 0f,
                targetHeight = targetHeight,
                releaseVelocity = Velocity(0f, velocity.y)
            )
        }
    }

    fun completeCommitHandoff(target: WeekEditHandoff) {
        if (target !== handoff) return
        target.saved()
        maybeHandoffOverlayToRealCard(target)
    }

    fun onRealCardPositioned(target: WeekEditHandoff, centerInRoot: Offset) {
        if (target !== handoff || realCardVisible) return
        realCardCenterInScrollContent = centerInRoot + Offset(0f, scrollState.value.toFloat())
        if (target.measured) return
        target.markMeasured()
        maybeHandoffOverlayToRealCard(target)
    }

    private fun beginLandingFlight(
        targetX: Float,
        targetY: Float,
        targetHeight: Float,
        releaseVelocity: Velocity,
        overlappedHost: CourseEntity? = null,
        hostWeek: Int = 0,
        overlapCount: Int = 0
    ) {
        val target = handoff ?: return
        val landedRequest = request ?: return
        liftAnimation?.cancel()
        val projectedCenter = Offset(
            landedRequest.sourceBounds.center.x + targetX,
            landedRequest.sourceBounds.top + targetY + targetHeight / 2f + scrollState.value
        )
        val landingWeek = committedTargetWeek
        val resolvedHostBounds = overlappedHost?.let { visibleCourseBounds[hostWeek to it.id] }
        if (overlappedHost != null && resolvedHostBounds != null) {
            tuckUnderHostCourse = overlappedHost
            tuckUnderHostBounds = resolvedHostBounds
            tuckUnderHostWeek = hostWeek
            tuckUnderOverlapCount = overlapCount.coerceAtLeast(2)
        } else {
            tuckUnderHostCourse = null
            tuckUnderHostBounds = null
            tuckUnderHostWeek = 0
            tuckUnderOverlapCount = 0
        }
        val tuckMode = tuckUnderHostCourse != null && tuckUnderHostBounds != null
        // Publish the exact release pose synchronously. Animatable.snapTo is suspendable, so
        // waiting to leave direct-manipulation mode inside the coroutine could leave one rendered
        // frame parked at its previous value before the landing spring became observable.
        val pose = freezeGesture()
        releaseFrameX = pose.x
        releaseFrameY = pose.y
        releaseFrameHeight = gestureTargetHeight
        releaseFrameActive = true
        directManipulation = false
        flightJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            overlayX.snapTo(pose.x)
            overlayY.snapTo(pose.y)
            overlayHeight.snapTo(gestureTargetHeight)
            if (tuckMode) tuckUnderProgressAnim.snapTo(0f)
            releaseFrameActive = false
            var rippleStarted = false
            fun playContactRipple() {
                if (rippleStarted || request !== landedRequest) return
                rippleStarted = true
                startLandingRipple(WeekEditLandingRipple(
                    centerInScrollContent = if (target.measured) realCardCenterInScrollContent else projectedCenter,
                    radiusPx = maxOf(landedRequest.gridColumnWidthPx * 3.8f, landedRequest.periodRowHeightPx * 3f),
                    week = landingWeek
                ))
            }
            if (tuckMode) {
                // Phase 1: Dropped card lands squarely ON TOP of the front card first (zIndex = 3f).
                val alignSpec = tween<Float>(durationMillis = 130, easing = CubicBezierEasing(0.20f, 0.80f, 0.24f, 1.0f))
                coroutineScope {
                    launch { overlayX.animateTo(targetX, alignSpec) }
                    launch { overlayY.animateTo(targetY, alignSpec) }
                    launch { overlayHeight.animateTo(targetHeight, alignSpec) }
                    launch { overlayScale.animateTo(1f, alignSpec) }
                    launch { overlayLift.animateTo(0f, alignSpec) }
                }
                // Phase 2: Move noticeably downward while shrinking and fading to the bottom limit, then
                // fly back behind the front card into its underneath slot, followed by an elastic rebound on the top card.
                tuckUnderProgressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 600, easing = LinearEasing)
                ) {
                    if (!rippleStarted && value >= 0.74f) playContactRipple()
                }
                playContactRipple()
            } else {
                // Position follows the same landing clock as the moving card. Keep the
                // resize handle on its own axis and retain its velocity on release.
                val moving = landedRequest.mode == WeekEditOverlayMode.Move
                coroutineScope {
                    if (moving) {
                        launch {
                            overlayX.animateTo(targetX, LauncherDragMotion.position,
                                initialVelocity = LauncherDragMotion.releaseVelocity(releaseVelocity.x, landedRequest.gridColumnWidthPx))
                        }
                        launch {
                            overlayY.animateTo(targetY, LauncherDragMotion.position,
                                initialVelocity = LauncherDragMotion.releaseVelocity(releaseVelocity.y, landedRequest.periodRowHeightPx))
                        }
                    }
                    launch {
                        // A blocked shrink stays at the minimum, including the release frame.
                        val speed = if (moving || (targetHeight - gestureTargetHeight) * releaseVelocity.y <= 0f) 0f
                            else LauncherDragMotion.releaseVelocity(releaseVelocity.y, landedRequest.periodRowHeightPx)
                        overlayHeight.animateTo(targetHeight, LauncherDragMotion.position, initialVelocity = speed)
                    }
                    launch { overlayLift.animateTo(0f, LauncherDragMotion.settle) }
                    if (moving) {
                        launch { LauncherDragMotion.blurOnDrop(dropBlur) }
                        LauncherDragMotion.land(overlayScale, landedRequest.largeScreen, ::playContactRipple)
                    } else {
                        if (resizeBlur > 0f) launch {
                            dropBlur.snapTo(resizeBlur)
                            dropBlur.animateTo(0f, LauncherDragMotion.clearBlur)
                        }
                        playContactRipple()
                    }
                }
            }
            target.landed()
            maybeHandoffOverlayToRealCard(target)
        }
    }

    private fun maybeHandoffOverlayToRealCard(target: WeekEditHandoff) {
        val landedRequest = request ?: return
        if (target !== handoff || !target.claim()) return
        if (tuckUnderActive) {
            // Atomic synchronous handoff when tucking behind a host card prevents any frame gap
            // on the front host card or duplicate overlap badge flicker.
            realCardVisible = true
            request = null
            tuckUnderHostCourse = null
            tuckUnderHostBounds = null
            tuckUnderHostWeek = 0
            tuckUnderOverlapCount = 0
            gestureActive = false
            directManipulation = false
            releaseFrameActive = false
            scrollCompensationY = 0f
            autoScrollDirection = 0
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                overlayAlpha.snapTo(1f)
                tuckUnderProgressAnim.snapTo(0f)
            }
            return
        }
        transferJob = scope.launch {
            // The overlay has already completed the full visible flight and rebound. Room only
            // transfers ownership in place and must never gate or restart the landing motion.
            realCardVisible = true
            overlayAlpha.animateTo(
                0f,
                tween(
                    durationMillis = 135,
                    easing = CubicBezierEasing(0.20f, 0.72f, 0.22f, 1f)
                )
            )
            if (request !== landedRequest) return@launch
            request = null
            gestureActive = false
            directManipulation = false
            releaseFrameActive = false
            scrollCompensationY = 0f
            autoScrollDirection = 0
            overlayAlpha.snapTo(1f)
        }
    }

    fun landingRippleDistance(centerInRoot: Offset): Float {
        val ripple = landingRipple ?: return Float.POSITIVE_INFINITY
        return (centerInRoot + Offset(0f, scrollState.value.toFloat()) - ripple.centerInScrollContent).getDistance()
    }

    private fun startLandingRipple(ripple: WeekEditLandingRipple) {
        landingRippleJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            landingRippleAnimation.snapTo(0f)
            landingRipple = ripple
            landingRippleAnimation.animateTo(1f, tween(900, easing = LinearEasing))
            landingRipple = null
        }
    }

    private fun stopLandingRipple() {
        landingRippleJob?.cancel()
        landingRippleJob = null
        landingRipple = null
    }

    private fun updateEdgeScroll(
        activeRequest: WeekEditOverlayRequest,
        screenHeightPx: Float,
        edgePx: Float
    ) {
        if (edgePx <= 0f || activeRequest.sourceBounds.height >= screenHeightPx - edgePx * 1.25f) return
        val deadZone = edgePx * 0.22f
        val bottomLimit = screenHeightPx - edgePx
        val topLimit = edgePx
        val wantedDirection = when {
            dragPointerY > bottomLimit + deadZone -> 1
            dragPointerY < topLimit - deadZone -> -1
            dragPointerY < bottomLimit - deadZone && dragPointerY > topLimit + deadZone -> 0
            else -> autoScrollDirection
        }
        if (wantedDirection == autoScrollDirection && (wantedDirection == 0 || autoScrollJob?.isActive == true)) return
        autoScrollDirection = wantedDirection
        autoScrollJob?.cancel()
        if (wantedDirection == 0) return
        // Touch samples can arrive in bursts or stop altogether during an edge hold.
        // Keep a single scroll mutation and advance the grid once per display frame.
        autoScrollJob = scope.launch {
            scrollState.scroll {
                var previous = withFrameNanos { it }
                while (gestureActive) {
                    val now = withFrameNanos { it }
                    val dt = ((now - previous) / 1e9f).coerceIn(0f, 0.04f)
                    previous = now
                    val depth = if (wantedDirection > 0) dragPointerY - bottomLimit else topLimit - dragPointerY
                    val pressure = (depth / edgePx).coerceIn(0f, 1f)
                    val before = scrollState.value
                    val moved = scrollBy(wantedDirection * pressure * edgePx * 6f * dt)
                    scrollCompensationY += (scrollState.value - before).toFloat()
                    if (moved == 0f) break
                }
            }
        }
    }
}

internal data class WeekEditTuckTransform(
    val dipOffsetY: Float,
    val scale: Float,
    val alpha: Float,
    val behindFront: Boolean,
    val shadowFraction: Float
)

internal data class WeekEditFrontAbsorbTransform(
    val scale: Float,
    val liftOffsetY: Float
)

internal fun weekEditTuckUnderTransform(progress: Float, dipMaxPx: Float): WeekEditTuckTransform {
    val p = progress.coerceIn(0f, 1f)
    val dipOffsetY: Float
    val scale: Float
    val alpha: Float
    if (p <= 0.45f) {
        val t = (p / 0.45f).coerceIn(0f, 1f)
        val dipEase = CubicBezierEasing(0.18f, 0.0f, 0.22f, 1.0f).transform(t)
        dipOffsetY = dipMaxPx * dipEase
        scale = 1.0f + (0.78f - 1.0f) * dipEase
        alpha = 1.0f + (0.30f - 1.0f) * dipEase
    } else if (p <= 0.78f) {
        val t = ((p - 0.45f) / 0.33f).coerceIn(0f, 1f)
        val returnEase = CubicBezierEasing(0.18f, 0.86f, 0.24f, 1.0f).transform(t)
        dipOffsetY = dipMaxPx * (1f - returnEase)
        scale = 0.78f + (1.0f - 0.78f) * returnEase
        alpha = 0.30f + (1.0f - 0.30f) * returnEase
    } else {
        dipOffsetY = 0f
        scale = 1f
        alpha = 1f
    }
    return WeekEditTuckTransform(
        dipOffsetY = dipOffsetY,
        scale = scale,
        alpha = alpha,
        behindFront = p > 0.45f,
        shadowFraction = (1f - (p / 0.45f)).coerceIn(0f, 1f)
    )
}

internal fun weekEditFrontAbsorbTransform(progress: Float): WeekEditFrontAbsorbTransform {
    val p = progress.coerceIn(0f, 1f)
    fun smoothStep(a: Float, b: Float): Float {
        val u = ((p - a) / (b - a)).coerceIn(0f, 1f)
        return u * u * (3f - 2f * u)
    }
    return when {
        p < 0.58f -> WeekEditFrontAbsorbTransform(scale = 1f, liftOffsetY = 0f)
        p < 0.74f -> {
            val s = smoothStep(0.58f, 0.74f)
            WeekEditFrontAbsorbTransform(
                scale = 1.0f + (0.95f - 1.0f) * s,
                liftOffsetY = 0.5f * s
            )
        }
        p < 0.86f -> {
            val s = smoothStep(0.74f, 0.86f)
            WeekEditFrontAbsorbTransform(
                scale = 0.95f + (1.06f - 0.95f) * s,
                liftOffsetY = 0.5f + (-0.75f - 0.5f) * s
            )
        }
        p < 0.94f -> {
            val s = smoothStep(0.86f, 0.94f)
            WeekEditFrontAbsorbTransform(
                scale = 1.06f + (0.992f - 1.06f) * s,
                liftOffsetY = -0.75f * (1f - s)
            )
        }
        else -> {
            val s = smoothStep(0.94f, 1.0f)
            WeekEditFrontAbsorbTransform(
                scale = 0.992f + (1.0f - 0.992f) * s,
                liftOffsetY = 0f
            )
        }
    }
}
