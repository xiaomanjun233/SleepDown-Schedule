package com.xiaomanjun.sleepdownschedule.feature.home.week

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kyant.shapes.RoundedRectangle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LauncherDragInertia
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LauncherDragMotion
import com.xiaomanjun.sleepdownschedule.core.ui.layout.WeekCourseAdditionCorner
import com.xiaomanjun.sleepdownschedule.glass.ui.CardResizeCornerHandle
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseCreationGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class WeekCourseAddTarget(
    val scheduleId: Int,
    val week: Int,
    val weekday: Int,
    val period: Int,
    val bounds: Rect,
    val endPeriod: Int = period,
    val periodSlots: List<Pair<Int, Rect>> = listOf(period to bounds),
) {
    val selectedPeriods: List<Int>
        get() = periodSlots.map { it.first }.filter { it in period..endPeriod }.ifEmpty { listOf(period) }

    fun sameOrigin(other: WeekCourseAddTarget): Boolean =
        scheduleId == other.scheduleId && week == other.week &&
            weekday == other.weekday && period == other.period
}

private data class WeekCourseAddOriginKey(val scheduleId: Int, val week: Int, val weekday: Int, val period: Int)

@Stable
internal class WeekCourseAddition {
    var target by mutableStateOf<WeekCourseAddTarget?>(null, referentialEqualityPolicy())
        private set
    var preview by mutableStateOf<WeekCourseAddTarget?>(null, referentialEqualityPolicy())
        private set
    var editorOwnsPreview by mutableStateOf(false)
        private set

    fun select(value: WeekCourseAddTarget?) {
        if (value == null) clear() else {
            preview = value
            target = value
        }
    }

    fun update(value: WeekCourseAddTarget) {
        if (target?.sameOrigin(value) == true) {
            preview = value
            target = value
        }
    }

    fun clear() {
        target = null
        if (editorOwnsPreview) preview = null
        editorOwnsPreview = false
    }

    fun dismiss(value: WeekCourseAddTarget) {
        if (target === value) clear()
    }

    fun finishDismissal(value: WeekCourseAddTarget) {
        if (target == null && preview === value) preview = null
    }

    fun handOffToEditor(value: WeekCourseAddTarget) {
        if (target === value) editorOwnsPreview = true
    }

    fun returnFromEditor() { editorOwnsPreview = false }
}

internal val LocalWeekCourseAddition = compositionLocalOf<WeekCourseAddition?> { null }

private fun resizeAddFrameHeight(rawHeight: Float, slots: List<Pair<Int, Rect>>): Float {
    var lower = slots.first().second.height
    if (rawHeight <= lower) return lower
    for (i in 1 until slots.size) {
        val upper = slots[i].second.height
        if (rawHeight <= upper) {
            return lower + LauncherDragMotion.resizeTravel(rawHeight - lower, upper - lower)
        }
        lower = upper
    }
    return lower
}

private fun nearestAddSlot(
    slots: List<Pair<Int, Rect>>,
    rawHeight: Float,
    startHeight: Float,
    velocityY: Float,
): Pair<Int, Rect> {
    val minH = slots.first().second.height
    val clamped = rawHeight.coerceIn(minH, slots.last().second.height)
    val delta = clamped - startHeight
    if (abs(velocityY) > 1000f && velocityY * delta > 0f && slots.size > 1) {
        val step = slots.indexOfFirst { it.second.height >= clamped }.coerceAtLeast(1)
        val lower = slots[step - 1]
        val upper = slots[step]
        val pitch = (upper.second.height - lower.second.height).coerceAtLeast(1f)
        val progress = (clamped - lower.second.height) / pitch
        val threshold = LauncherDragMotion.resizeThreshold(delta, velocityY)
        return if (delta > 0f && progress >= threshold) upper
        else if (delta < 0f && (1f - progress) >= threshold) lower
        else if (progress >= 0.5f) upper else lower
    }
    return slots.minByOrNull { abs(it.second.height - clamped) } ?: slots.first()
}

private fun Modifier.weekCourseAddResizeGesture(
    originKey: WeekCourseAddOriginKey,
    slots: List<Pair<Int, Rect>>,
    allowTap: Boolean,
    haptic: HapticFeedback,
    readCurrentHeight: () -> Float,
    onTap: () -> Unit,
    onStartResize: () -> Unit,
    onResizeHeight: (rawHeight: Float, frameHeight: Float, endPeriod: Int) -> Unit,
    onFinishResize: (rawHeight: Float, startHeight: Float, velocityY: Float) -> Unit,
    onCancelResize: () -> Unit,
): Modifier = pointerInput(originKey, slots, allowTap) {
    val minH = slots.first().second.height
    val maxH = slots.last().second.height
    val canResize = slots.size > 1
    awaitEachGesture {
        // Mirror weekCourseResizeHandleGesture: claim the contact on down so sibling
        // tap/scroll handlers cannot cancel or fight the resize stroke.
        val down = awaitFirstDown()
        down.consume()
        val first = awaitTouchSlopOrCancellation(down.id) { change, _ ->
            if (canResize) change.consume()
        }
        if (first == null) {
            val up = currentEvent.changes.firstOrNull { it.id == down.id }
            if (allowTap && up != null && up.changedToUpIgnoreConsumed()) {
                up.consume()
                onTap()
            }
            return@awaitEachGesture
        }
        if (!canResize) return@awaitEachGesture
        val startHeight = readCurrentHeight().coerceIn(minH, maxH)
        var rawHeight = (startHeight + (first.position.y - down.position.y)).coerceIn(minH, maxH)
        val tracker = VelocityTracker().apply {
            addPosition(down.uptimeMillis, down.position)
            addPosition(first.uptimeMillis, first.position)
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onStartResize()
        val initialNearest = nearestAddSlot(slots, rawHeight, startHeight, 0f)
        onResizeHeight(rawHeight, resizeAddFrameHeight(rawHeight, slots), initialNearest.first)
        var lastEnd = initialNearest.first
        var completed = false
        try {
            completed = drag(first.id) { change ->
                tracker.addPosition(change.uptimeMillis, change.position)
                rawHeight = (rawHeight + change.positionChange().y).coerceIn(minH, maxH)
                change.consume()
                val frameHeight = resizeAddFrameHeight(rawHeight, slots)
                val nearest = slots.minByOrNull { abs(it.second.height - rawHeight) } ?: slots.first()
                if (nearest.first != lastEnd) {
                    lastEnd = nearest.first
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onResizeHeight(rawHeight, frameHeight, nearest.first)
            }
        } finally {
            if (completed) {
                onFinishResize(rawHeight, startHeight, tracker.calculateVelocity().y)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } else {
                onCancelResize()
            }
        }
    }
}

@Composable
internal fun WeekCourseAddPreview(
    selection: WeekCourseAddition,
    interactive: Boolean,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    onConfirm: (WeekCourseAddTarget) -> Unit
) {
    val strings = LocalContext.current.resources
    val target = selection.preview ?: return
    val originKey = WeekCourseAddOriginKey(target.scheduleId, target.week, target.weekday, target.period)
    val editorOwnsPreview = selection.editorOwnsPreview
    val visible = selection.target === target && !editorOwnsPreview
    val enabled = interactive && visible
    val currentTarget by rememberUpdatedState(target)
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var dragging by remember(originKey) { mutableStateOf(false) }
    var activeEndPeriod by remember(originKey) { mutableIntStateOf(target.endPeriod) }
    val heightPx = remember(originKey) { Animatable(target.bounds.height) }
    val dragInertia = remember(originKey) { LauncherDragInertia() }
    var dragBaseHeight by remember(originKey) { mutableStateOf(target.bounds.height) }

    LaunchedEffect(originKey, target.endPeriod, target.bounds.height, dragging) {
        if (!dragging) {
            activeEndPeriod = target.endPeriod
            if (abs(heightPx.targetValue - target.bounds.height) > 0.5f) {
                heightPx.animateTo(target.bounds.height, LauncherDragMotion.settle)
            }
        }
    }

    BackHandler(enabled = enabled) { selection.dismiss(target) }
    LaunchedEffect(selection, target, enabled, dragging) {
        if (!enabled || dragging) return@LaunchedEffect
        delay(3_000)
        selection.dismiss(target)
    }
    val density = LocalDensity.current
    var hostBounds by remember { mutableStateOf(Rect.Zero) }
    val progress = remember(originKey) { Animatable(0f) }
    LaunchedEffect(progress, visible, editorOwnsPreview) {
        when {
            editorOwnsPreview -> progress.snapTo(1f)
            visible -> progress.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 560f))
            else -> {
                progress.animateTo(0f, tween(160, easing = FastOutSlowInEasing))
                selection.finishDismissal(target)
            }
        }
    }
    if (editorOwnsPreview) return
    val slots = target.periodSlots
    val canResize = enabled && slots.size > 1
    val renderedHeightPx = if (dragging) {
        (dragBaseHeight + dragInertia.position.y).coerceIn(
            slots.first().second.height,
            slots.last().second.height,
        )
    } else {
        heightPx.value
    }
    val widthDp = with(density) { target.bounds.width.toDp() }
    val heightDp = with(density) { renderedHeightPx.toDp() }
    val shape = remember { RoundedRectangle(WeekCourseAdditionCorner) }

    val startResize = {
        dragBaseHeight = heightPx.value
        dragInertia.reset()
        dragging = true
    }
    val onResizeHeight: (Float, Float, Int) -> Unit = { _, frameHeight, endPeriod ->
        activeEndPeriod = endPeriod
        dragInertia.resize(scope, Offset(0f, frameHeight - dragBaseHeight))
    }
    val finishResize: (Float, Float, Float) -> Unit = { rawHeight, startHeight, velocityY ->
        val displayed = (dragBaseHeight + dragInertia.freeze().y).coerceIn(
            slots.first().second.height,
            slots.last().second.height,
        )
        val snapped = nearestAddSlot(slots, rawHeight, startHeight, velocityY)
        val updated = currentTarget.copy(endPeriod = snapped.first, bounds = snapped.second)
        activeEndPeriod = snapped.first
        dragging = false
        selection.update(updated)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            heightPx.snapTo(displayed)
            heightPx.animateTo(snapped.second.height, LauncherDragMotion.settle)
        }
    }
    val cancelResize: () -> Unit = {
        val displayed = (dragBaseHeight + dragInertia.freeze().y).coerceIn(
            slots.first().second.height,
            slots.last().second.height,
        )
        val targetH = currentTarget.bounds.height
        activeEndPeriod = currentTarget.endPeriod
        dragging = false
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            heightPx.snapTo(displayed)
            heightPx.animateTo(targetH, LauncherDragMotion.reversePosition)
        }
    }

    val foreground = glassForegroundColor(config)
    val spanCount = slots.count { it.first in target.period..activeEndPeriod }.coerceAtLeast(1)
    Box(Modifier.fillMaxSize().onGloballyPositioned { hostBounds = it.boundsInRoot() }) {
        if (!hostBounds.isEmpty) {
            val description = strings.getString(R.string.home_add, strings.weekdayName(target.weekday), target.period)
            Box(
                modifier = Modifier
                    .absoluteOffset {
                        IntOffset(
                            (target.bounds.left - hostBounds.left).roundToInt(),
                            (target.bounds.top - hostBounds.top).roundToInt()
                        )
                    }
                    .size(widthDp, heightDp)
                    .graphicsLayer {
                        val scale = 0.80f + 0.20f * progress.value
                        scaleX = scale
                        scaleY = scale
                        alpha = progress.value.coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
            ) {
                CourseCreationGlass(
                    backdrop = backdrop,
                    config = config,
                    shape = shape,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (enabled) {
                                Modifier
                                    .weekCourseAddResizeGesture(
                                        originKey = originKey,
                                        slots = slots,
                                        allowTap = true,
                                        haptic = haptic,
                                        readCurrentHeight = { heightPx.value },
                                        onTap = { currentOnConfirm(currentTarget) },
                                        onStartResize = startResize,
                                        onResizeHeight = onResizeHeight,
                                        onFinishResize = finishResize,
                                        onCancelResize = cancelResize,
                                    )
                                    .semantics {
                                        role = Role.Button
                                        onClick(label = description) {
                                            currentOnConfirm(currentTarget)
                                            true
                                        }
                                    }
                            } else Modifier.clearAndSetSemantics {}
                        )
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_add_course), contentDescription = description,
                            tint = foreground, modifier = Modifier.size(23.dp)
                        )
                        if (spanCount > 1) {
                            Text(
                                text = "${target.period}–$activeEndPeriod",
                                color = foreground.copy(alpha = 0.86f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (canResize) {
                    val resizeHandleBounds = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 4.dp)
                        .size(44.dp)
                        .zIndex(2f)
                    CardResizeCornerHandle(
                        config = config,
                        backdrop = backdrop,
                        cardSize = DpSize(widthDp, heightDp),
                        cardCorner = WeekCourseAdditionCorner,
                        selected = dragging,
                        cardOutline = shape,
                        modifier = resizeHandleBounds,
                    )
                    // Dedicated handle hit-target sibling, matching WeekCourseEditOverlays.
                    Box(
                        resizeHandleBounds.weekCourseAddResizeGesture(
                            originKey = originKey,
                            slots = slots,
                            allowTap = false,
                            haptic = haptic,
                            readCurrentHeight = { heightPx.value },
                            onTap = {},
                            onStartResize = startResize,
                            onResizeHeight = onResizeHeight,
                            onFinishResize = finishResize,
                            onCancelResize = cancelResize,
                        )
                    )
                }
            }
        }
    }
}
