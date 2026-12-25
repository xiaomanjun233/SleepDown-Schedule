package com.xiaomanjun.sleepdownschedule.feature.home.week

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.CardForeground
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.feature.course.card.CourseAdjustmentBadge
import com.xiaomanjun.sleepdownschedule.feature.course.card.WeekCourseCardTextContent
import com.xiaomanjun.sleepdownschedule.feature.course.card.courseAdjustmentBadgeHeight
import com.xiaomanjun.sleepdownschedule.feature.course.card.courseBadgeContentInset
import com.xiaomanjun.sleepdownschedule.feature.course.card.courseBadgeCornerAnchor
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseCopyController
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseOverlapBadge
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseGlassCard
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

internal fun Modifier.weekCourseTailTransform(
    active: Boolean,
    course: CourseEntity,
    geometry: WeekCourseCardGeometry,
    motion: WeekLayerMotion,
    editWeek: Int,
    activeOverlayCourseId: Long?,
    isOverlayTarget: Boolean,
    ownBoundsRef: Array<Rect?>,
    density: Density,
    screenWidthPx: Float,
    screenHeightPx: Float,
    weekEditMotionState: WeekEditOverlayController?,
    copyMotion: CourseCopyController?
): Modifier {
    if (!active) return this
    val tailDirection = if (motion.outgoing) -motion.direction else motion.direction
    val landingRipple = weekEditMotionState?.landingRipple?.takeIf { it.week == editWeek }
    return graphicsLayer {
        val tailX = motion.layerOffset?.let { offset ->
            val progress = (abs(offset.value) / motion.layerTravel.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val cardFraction = geometry.cardOrderFraction
                ?: ((geometry.periodIndex - 1).coerceIn(0, 9) / 9f)
            val screenFraction = ownBoundsRef[0]?.center?.y
                ?.div(screenHeightPx.coerceAtLeast(1f))
                ?.coerceIn(0f, 1f) ?: cardFraction
            val tailGroup = ((cardFraction * 0.55f + screenFraction * 0.45f) * 5f)
                .roundToInt().coerceIn(0, 5)
            val columnFraction = geometry.columnOrderFraction
                ?: ((geometry.dayIndex - 1).coerceIn(0, 6) / 6f)
            val screenColumnFraction = ownBoundsRef[0]?.center?.x
                ?.div(screenWidthPx.coerceAtLeast(1f))
                ?.coerceIn(0f, 1f) ?: columnFraction
            val columnGroup = ((columnFraction * 0.6f + screenColumnFraction * 0.4f) * 5f)
                .roundToInt().coerceIn(0, 5)
            val phaseDelay = tailGroup * 0.014f + columnGroup * 0.028f
            val delayedProgress = ((progress - phaseDelay) / (1f - phaseDelay)).coerceIn(0f, 1f)
            val tailBase = with(density) {
                (30.dp + (tailGroup * 15f).dp + (columnGroup * 8f).dp + (geometry.stackIndex * 6f).dp).toPx()
            }
            tailBase * delayedProgress * tailDirection
        } ?: 0f
        val copyRippleCenter = copyMotion?.rippleCenter?.takeIf { copyMotion.target?.week == editWeek }
        val rippleRadius = if (copyRippleCenter != null) copyMotion.rippleRadius else landingRipple?.radiusPx ?: 0f
        val bounds = ownBoundsRef[0]
        val rippleScale = if (
            rippleRadius > 0f && bounds != null && !bounds.isEmpty &&
            copyMotion?.isTarget(course, editWeek) != true &&
            !isOverlayTarget &&
            activeOverlayCourseId != course.id
        ) {
            val distance = if (copyRippleCenter != null) (bounds.center - copyRippleCenter).getDistance()
            else weekEditMotionState?.landingRippleDistance(bounds.center) ?: Float.POSITIVE_INFINITY
            if (distance < rippleRadius) {
                weekEditNeighborRippleTransform(
                    distancePx = distance,
                    radiusPx = rippleRadius,
                    progress = if (copyRippleCenter != null) copyMotion.ripple.value
                    else weekEditMotionState?.landingRippleProgress ?: 1f
                ).scale
            } else 1f
        } else 1f
        val landingImpact = if (copyMotion?.isTarget(course, editWeek) == true && copyMotion.landed) {
            weekEditLandingImpactTransform(copyMotion.impact.value)
        } else {
            WeekEditLandingImpactTransform(translationFactor = 0f, scaleX = 1f, scaleY = 1f)
        }
        translationX = tailX
        scaleX = rippleScale * landingImpact.scaleX
        scaleY = rippleScale * landingImpact.scaleY
    }
}

internal fun Modifier.weekCourseCardTransform(
    active: Boolean,
    courseId: Long,
    editingAllowed: Boolean,
    bodyDragging: Boolean,
    handleDragging: Boolean,
    pressScale: Float,
    editActivation: State<Float>,
    hiddenByTuckHost: Boolean,
    isOverlayTarget: Boolean,
    activeOverlayCourseId: Long?,
    weekEditMotionState: WeekEditOverlayController?
): Modifier {
    if (!active) return this
    return graphicsLayer {
        val activation = if (editingAllowed) editActivation.value.coerceIn(0f, 1f) else 0f
        val activeScale = if (bodyDragging) {
            WeekEditLiftedScale
        } else {
            pressScale * (1f + activation * 0.006f)
        }
        transformOrigin = if (handleDragging) {
            TransformOrigin(0.5f, 0f)
        } else {
            TransformOrigin.Center
        }
        if (!bodyDragging && !handleDragging && activation > 0f && activation < 1f) {
            // Let the edit cue settle before the stationary grid is sampled during drag.
            val envelope = 4f * activation * (1f - activation)
            rotationZ = 0.35f * envelope * sin(4.0 * Math.PI * activation).toFloat()
        }
        scaleX = activeScale
        scaleY = activeScale
        alpha = when {
            hiddenByTuckHost -> 0f
            isOverlayTarget -> if (weekEditMotionState?.realCardVisible == true) 1f else 0f
            // The overlay starts at the source bounds and owns the entire lift.
            // Switching owners once also keeps the sampled grid stable under it.
            activeOverlayCourseId == courseId -> 0f
            else -> 1f
        }
    }
}

@Composable
internal fun BoxScope.WeekCourseCardSurface(
    foreground: CardForeground,
    course: CourseEntity,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    geometry: WeekCourseCardGeometry,
    cardCorner: Dp,
    cardShape: RoundedRectangle,
    overlap: WeekCourseOverlapInfo,
    viewportMaterialVisible: Boolean,
    editingAllowed: Boolean,
    muted: Boolean,
    editMode: Boolean,
    copyActive: Boolean
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(geometry.height)
    ) {
        CourseGlassCard(
            backdrop = backdrop,
            config = config,
            course = course,
            modifier = Modifier
                .fillMaxWidth()
                .height(geometry.height),
            shape = cardShape,
            // Pager owns lifetime; scrolling never toggles a card's material nodes.
            viewportMaterialVisible = viewportMaterialVisible,
            muted = muted,
            followTouch = !editMode,
            onClick = null
        ) {
            // The day column already knows the measured width. Subcomposing every card again
            // made a single prefetched page spend 17–24ms in measureAndLayout on the 120Hz phone.
            val badgeInset = when {
                !editingAllowed -> courseBadgeContentInset(with(density) { courseAdjustmentBadgeHeight() }, cardCorner)
                else -> 0.dp
            }
            Box(
                foreground.record(Modifier.fillMaxWidth().height(geometry.height))
                    .clip(cardShape)
                    .padding(bottom = badgeInset)
            ) {
                WeekCourseCardTextContent(
                    course,
                    config,
                    geometry.cardLayoutWidth,
                    (geometry.height - badgeInset).coerceAtLeast(0.dp),
                    geometry.gridColumnWidth,
                    muted
                )
            }
        }
    }
    if (overlap.showBadge && overlap.entries.size > 1 && !copyActive) {
        CourseOverlapBadge(
            count = overlap.entries.size,
            cardCorner = cardCorner,
            config = config,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .zIndex(7f)
        )
    }
    if (!editingAllowed) {
        CourseAdjustmentBadge(
            if (muted) "停" else "补",
            config,
            Modifier.align(Alignment.BottomEnd).courseBadgeCornerAnchor(cardCorner).zIndex(7f)
        )
    }
}

@Composable
internal fun BoxScope.WeekCourseEditOverlays(
    showEditControls: Boolean,
    customTimeLocked: Boolean,
    resizeHandleInputEnabled: Boolean,
    editControlOrder: Int,
    geometry: WeekCourseCardGeometry,
    cardCorner: Dp,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    haptic: HapticFeedback,
    onDeleteCourse: () -> Unit,
    resizeHitModifier: Modifier
) {
    AnimatedVisibility(
        visible = showEditControls,
        modifier = Modifier
            .align(Alignment.TopStart)
            // The first ordinary course may begin right at the header when there is
            // no special slot before it. Keep the badge and its entrance inside the grid.
            .offset(x = (-5).dp, y = maxOf((-5).dp, 2.dp - geometry.topInGrid))
            .size(22.dp)
            .zIndex(7f),
        enter = fadeIn(tween(125, delayMillis = (editControlOrder % 7) * 9)) +
            scaleIn(
                animationSpec = spring(dampingRatio = 0.54f, stiffness = 520f),
                initialScale = 0.28f,
                transformOrigin = TransformOrigin(1f, 1f)
            ),
        exit = fadeOut(tween(90)) +
            scaleOut(tween(120), targetScale = 0.55f, transformOrigin = TransformOrigin(1f, 1f))
    ) {
        GlassSurface(
            nativeMaterial = true,
            backdrop = backdrop,
            config = config,
            modifier = Modifier.fillMaxSize(),
            shape = Capsule(),
            tokens = GlassTokens.pill(intensity = 0.82f).copy(
                surfaceAlpha = 0.36f,
                shadowAlpha = 0.18f,
                innerShadowAlpha = 0.14f
            ),
            selected = true,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onDeleteCourse()
            }
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(Capsule())
                    .background(ComposeColor(0xFFFF1F2D).copy(alpha = 0.48f))
            )
            Box(
                Modifier
                    .align(Alignment.Center)
                    .width(10.dp)
                    .height(2.dp)
                    .clip(Capsule())
                    .background(ComposeColor.White)
            )
        }
    }
    val resizeHandleBounds = Modifier
        .align(Alignment.BottomEnd)
        .offset(x = 4.dp, y = 4.dp)
        .size(44.dp)
        .zIndex(6f)
    // Keep every resize control in the week grid's own layer. The edit-mode gutter above
    // already provides the four drawing pixels used by this handle; promoting only the
    // final-row handle to a window Popup made it render above the app's bottom dock.
    AnimatedVisibility(
        visible = showEditControls && !customTimeLocked,
        modifier = resizeHandleBounds,
        enter = fadeIn(tween(135, delayMillis = 45 + (editControlOrder % 7) * 8)) +
            scaleIn(
                animationSpec = spring(dampingRatio = 0.52f, stiffness = 470f),
                initialScale = 0.32f,
                transformOrigin = TransformOrigin(0f, 0f)
            ),
        exit = fadeOut(tween(90)) +
            scaleOut(tween(125), targetScale = 0.55f, transformOrigin = TransformOrigin(0f, 0f))
    ) {
        WeekResizeCornerHandle(
            config = config,
            backdrop = backdrop,
            cardSize = DpSize(geometry.cardLayoutWidth, geometry.height),
            cardCorner = cardCorner,
            selected = false,
            modifier = Modifier.fillMaxSize()
        )
    }
    // The floating card takes over drawing the handle. Keep the hit target in the grid
    // until the same finger releases, even after the original handle has faded out.
    if (resizeHandleInputEnabled) {
        Box(resizeHandleBounds.then(resizeHitModifier))
    }
}
