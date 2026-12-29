package com.xiaomanjun.sleepdownschedule.feature.home.week

import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalPointerSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.layout.WeekCourseAdditionCorner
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

    LaunchedEffect(originKey, target.endPeriod, target.bounds.height, dragging) {
        if (!dragging) {
            activeEndPeriod = target.endPeriod
            if (abs(heightPx.value - target.bounds.height) > 0.5f) {
                heightPx.animateTo(target.bounds.height, spring(dampingRatio = 0.78f, stiffness = 560f))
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
    val canResize = enabled && target.periodSlots.size > 1
    val resizeModifier = if (!canResize) Modifier else Modifier.pointerInput(originKey, target.periodSlots) {
        val slots = target.periodSlots
        val minH = slots.first().second.height
        val maxH = slots.last().second.height
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var currentH = heightPx.value
            val drag = awaitVerticalPointerSlopOrCancellation(down.id, down.type) { change, overSlop ->
                change.consume()
                dragging = true
                currentH = (currentH + overSlop).coerceIn(minH, maxH)
                scope.launch { heightPx.snapTo(currentH) }
            } ?: return@awaitEachGesture
            try {
                val released = verticalDrag(drag.id) { change ->
                    change.consume()
                    currentH = (currentH + change.positionChange().y).coerceIn(minH, maxH)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { heightPx.snapTo(currentH) }
                    val nearest = slots.minByOrNull { abs(it.second.height - currentH) } ?: slots.first()
                    if (nearest.first != activeEndPeriod) {
                        activeEndPeriod = nearest.first
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
                if (released) {
                    val snapped = slots.minByOrNull { abs(it.second.height - currentH) } ?: slots.first()
                    val updated = currentTarget.copy(endPeriod = snapped.first, bounds = snapped.second)
                    activeEndPeriod = snapped.first
                    selection.update(updated)
                    scope.launch {
                        heightPx.animateTo(snapped.second.height, spring(dampingRatio = 0.78f, stiffness = 560f))
                    }
                } else {
                    activeEndPeriod = currentTarget.endPeriod
                    scope.launch {
                        heightPx.animateTo(currentTarget.bounds.height, spring(dampingRatio = 0.78f, stiffness = 560f))
                    }
                }
            } finally {
                dragging = false
            }
        }
    }
    val foreground = glassForegroundColor(config)
    val spanCount = target.periodSlots.count { it.first in target.period..activeEndPeriod }.coerceAtLeast(1)
    Box(Modifier.fillMaxSize().onGloballyPositioned { hostBounds = it.boundsInRoot() }) {
        if (!hostBounds.isEmpty) {
            val description = strings.getString(R.string.home_add, strings.weekdayName(target.weekday), target.period)
            CourseCreationGlass(
                backdrop = backdrop,
                config = config,
                shape = RoundedRectangle(WeekCourseAdditionCorner),
                modifier = Modifier.absoluteOffset {
                    IntOffset(
                        (target.bounds.left - hostBounds.left).roundToInt(),
                        (target.bounds.top - hostBounds.top).roundToInt()
                    )
                }
                    .size(with(density) { target.bounds.width.toDp() }, with(density) { heightPx.value.toDp() })
                    .graphicsLayer {
                        val scale = 0.80f + 0.20f * progress.value
                        scaleX = scale
                        scaleY = scale
                        alpha = progress.value.coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .then(resizeModifier)
                    .then(if (enabled) Modifier.clickable(role = Role.Button) { currentOnConfirm(currentTarget) }
                        else Modifier.clearAndSetSemantics {})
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
                if (target.periodSlots.size > 1) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp)
                            .size(width = (with(density) { target.bounds.width.toDp() } * 0.34f).coerceIn(14.dp, 26.dp), height = 3.dp)
                            .background(foreground.copy(alpha = if (dragging) 0.72f else 0.36f), CircleShape)
                    )
                }
            }
        }
    }
}
