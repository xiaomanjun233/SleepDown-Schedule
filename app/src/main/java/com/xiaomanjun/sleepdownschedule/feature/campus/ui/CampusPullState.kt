package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FloatSpringSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import com.xiaomanjun.sleepdownschedule.transition.legacy.SharedViewFallbackMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp

internal enum class CampusServiceId { Login, Exams, Grades, Update, Credits, Assistant }

internal enum class CampusControlPhase { Hidden, Pulling, Expanding, Expanded, Collapsing, Detail }

// PMX110 17.0.0.115, separate QS. OplusQSRootViewComponent maps raw Y to
// defaultSettingEngine / 300, which QSPanelExpandFraction then divides by that same engine.
internal object CampusControlMotion {
    const val BackgroundRestScale = 0.94f
    const val BlurFullRawFraction = 0.86f
    const val TravelPx = 300f
    const val FastVelocityPx = 1000f
    const val MinFlingDpPerSecond = 250f
    val BackgroundMaxBlurDp = CampusControlTokens.BlurRadiusDp

    fun responseToStiffness(seconds: Float): Float {
        val omega = 2.0 * PI / seconds
        return (omega * omega).toFloat()
    }

    fun rowChainOverDragOffsetPx(distance: Float, row: Int, height: Float): Float {
        if (distance <= 0f) return 0f
        val range = height.coerceAtLeast(1f) + 2000f * row
        val stretch = distance * (0.25f + row * 0.02f)
        return stretch / (1f + stretch / range) + (108.0 * (1.0 - exp(-distance / 120.0))).toFloat()
    }
}

// Keep one velocity per moving property. A pointer sample only changes the target, never
// cancels animation jobs or posts a chain of snapTo calls between two display frames.
private class PanelSpring(private val epsilon: Float = 0.00075f) {
    var value by mutableFloatStateOf(0f)
        private set
    private var velocity = 0f
    private var spec = FloatSpringSpec()

    fun reset(position: Float = 0f) {
        velocity = 0f
        value = position
    }

    fun advance(dt: Long, target: Float, response: Float, damping: Float = 1f): Boolean {
        if (value == target && velocity == 0f) return false
        val stiffness = CampusControlMotion.responseToStiffness(response)
        if (spec.stiffness != stiffness || spec.dampingRatio != damping) {
            spec = FloatSpringSpec(dampingRatio = damping, stiffness = stiffness)
        }
        val next = spec.getValueFromNanos(dt, value, target, velocity)
        velocity = spec.getVelocityFromNanos(dt, value, target, velocity)
        if (abs(next - target) <= epsilon && abs(velocity) <= epsilon * 62.5f) {
            reset(target)
            return false
        }
        value = next
        return true
    }
}

private class CampusRowMotion(val index: Int) {
    val alpha = PanelSpring()
    val scale = PanelSpring()
    val offset = PanelSpring()
    val rebound = PanelSpring(0.1f)
    private var delayNanos = 0L
    var reboundBase = 0f

    fun reveal(dt: Long, show: Boolean, changed: Boolean): Boolean {
        val header = index == 0
        val target = if (show) 1f else 0f
        if (changed) {
            delayNanos = if (show && alpha.value == 0f) (index - 1).coerceAtLeast(0) * 16_000_000L else 0L
        }
        delayNanos -= dt
        val alphaResponse = if (!show) 0.20f else if (header) 0.30f else 0.35f
        val fading = delayNanos > 0 || alpha.advance(dt, target, alphaResponse, if (header && !show) 0.85f else 1f)
        val response = if (header) 0.40f else 0.30f + 0.05f * index
        val scaling = scale.advance(dt, target, response, if (header) 0.85f else 0.75f)
        val moving = index > 1 && offset.advance(dt, target, response, 0.80f)
        return fading || scaling || moving
    }

    fun reset() {
        alpha.reset()
        scale.reset()
        offset.reset()
        rebound.reset()
        reboundBase = 0f
        delayNanos = 0L
    }
}

@Stable
internal class CampusPullState(private val scope: CoroutineScope) {
    var phase by mutableStateOf(CampusControlPhase.Hidden)
        private set
    val visible by derivedStateOf { phase != CampusControlPhase.Hidden }
    var armed = false
        private set

    private val panel = PanelSpring()
    private val blur = PanelSpring()
    private val lift = PanelSpring()
    private val stretch = PanelSpring(0.1f)
    private val rows = Array(6, ::CampusRowMotion)
    private var frameJob: Job? = null
    private var distance = 0f
    private var initialDistance = 0f
    private var fromOpen = false
    private var thresholdHapticFired = false
    private var fast = false
    private var showingHeader = false
    private var showingCards = false
    private var target = 0f
    private var overTarget = 0f
    private var rootHeight = 1f
    private var headerHeight by mutableFloatStateOf(102f)

    val clampedExpand get() = panel.value.coerceIn(0f, 1f)
    val useLightStatusIcons by derivedStateOf { clampedExpand >= 0.5f }
    val blurFraction get() = (blur.value / CampusControlMotion.BlurFullRawFraction).coerceIn(0f, 1f)

    private val morphAnim = Animatable(0f)
    val morphFraction get() = morphAnim.value.coerceIn(0f, 1f)
    val sourceHidden by derivedStateOf { morphFraction > 0.001f }
    val gridVisible by derivedStateOf { morphFraction * 1.45f < 1f }
    val detailSettled by derivedStateOf { morphFraction >= 1f && !morphClosing }
    var morphClosing by mutableStateOf(false)
        private set
    var selectedService by mutableStateOf<CampusServiceId?>(null)
        private set
    var activeMorphSourceBounds by mutableStateOf<Rect?>(null)
        private set
    private var morphJob: Job? = null

    fun updateViewportHeight(heightPx: Float) { rootHeight = heightPx.coerceAtLeast(1f) }
    fun updateHeaderHeight(heightPx: Float) { headerHeight = heightPx }

    fun rowRevealProgress(index: Int) = rows[index].alpha.value.coerceIn(0f, 1f)
    fun rowScale(index: Int): Float {
        val start = if (index == 0) 0.72f else (0.80f - (index - 1) * 0.05f).coerceAtLeast(0.65f)
        return start + (1f - start) * rows[index].scale.value
    }

    fun rowOffsetPx(index: Int): Float {
        val row = rows[index]
        val stagger = -60f * (index - 1).coerceAtLeast(0) * (1f - row.offset.value)
        return -headerHeight * (1f - lift.value) + stagger + row.rebound.value
    }

    fun beginDrag() {
        if (phase == CampusControlPhase.Detail || phase == CampusControlPhase.Pulling) return
        fromOpen = phase == CampusControlPhase.Expanded || phase == CampusControlPhase.Expanding
        initialDistance = clampedExpand * CampusControlMotion.TravelPx
        distance = initialDistance
        // Preserve in-flight rebound displacement (QsElementsChain.lastTranslationYArray) so re-grabbing never snaps.
        rows.forEach { it.reboundBase = it.rebound.value }
        stretch.reset()
        thresholdHapticFired = fromOpen || clampedExpand >= 0.5f
        armed = thresholdHapticFired
        fast = false
        phase = CampusControlPhase.Pulling
    }

    fun dragBy(deltaY: Float, velocityY: Float = 0f): Boolean {
        if (phase != CampusControlPhase.Pulling) return false
        distance = (distance + deltaY).coerceAtLeast(0f)
        target = (distance / CampusControlMotion.TravelPx).coerceIn(0f, 1f)
        val limit = CampusControlMotion.TravelPx * CampusControlMotion.BlurFullRawFraction
        overTarget = (distance - maxOf(initialDistance, limit)).coerceAtLeast(0f)
        if (!fromOpen && velocityY > CampusControlMotion.FastVelocityPx) fast = true
        armed = target > 0.5f
        val crossed = armed && !thresholdHapticFired
        if (crossed) thresholdHapticFired = true
        animatePanel()
        return crossed
    }

    fun finishDrag(released: Boolean, velocityY: Float = 0f, minFlingPx: Float = Float.MAX_VALUE) {
        if (phase != CampusControlPhase.Pulling) return
        val open = when {
            !released -> fromOpen
            abs(velocityY) >= minFlingPx -> velocityY > 0f
            else -> clampedExpand > 0.5f
        }
        if (open) expand(!fromOpen && velocityY > CampusControlMotion.FastVelocityPx) else collapse()
    }

    fun expand(fast: Boolean = false) {
        this.fast = fast
        settle(true)
    }

    fun collapse() {
        if (!visible || phase == CampusControlPhase.Collapsing) return
        if (phase == CampusControlPhase.Detail) clearService()
        fast = false
        settle(false)
    }

    private fun settle(open: Boolean) {
        armed = false
        target = if (open) 1f else 0f
        overTarget = 0f
        stretch.reset()
        rows.forEach { it.reboundBase = 0f }
        phase = if (open) CampusControlPhase.Expanding else CampusControlPhase.Collapsing
        animatePanel()
    }

    private fun animatePanel() {
        if (frameJob?.isActive == true) return
        frameJob = scope.launch {
            var last = 0L
            do {
                val now = withFrameNanos { it }
                val speed = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
                val elapsed = if (last == 0L) 0L else now - last
                last = now
                val dt = if (speed > 0f) (elapsed / speed).toLong() else 5_000_000_000L
                val moving = advance(dt)
            } while (moving)
        }
    }

    private fun advance(dt: Long): Boolean {
        val dragging = phase == CampusControlPhase.Pulling
        val closing = phase == CampusControlPhase.Collapsing
        // Match QSPanelExpandFraction & QSPanelTranslationY update listeners:
        // keep a steady tracking response during active drag so stiffness never kicks mid-finger,
        // and apply the fast ramp on release settle.
        val fastRamp = (clampedExpand / 0.2f).coerceIn(0f, 1f)
        val response = when {
            closing -> 0.30f
            fast && !dragging -> 0.45f - 0.25f * fastRamp
            else -> 0.20f
        }
        val blurFastRamp = (blur.value / 0.2f).coerceIn(0f, 1f)
        val blurResponse = when {
            closing && clampedExpand < 0.015f -> 0.15f
            closing -> 0.45f
            fast -> 0.45f - 0.10f * blurFastRamp
            dragging && target == 0f && clampedExpand < 0.015f -> 0.10f
            else -> 0.35f
        }
        val panelMoving = panel.advance(dt, target, response)
        val blurMoving = blur.advance(dt, target, blurResponse)
        val liftTarget = if (dragging && !fromOpen) (target / CampusControlMotion.BlurFullRawFraction).coerceAtMost(1f)
            else if (dragging) (1f - (1f - target) / CampusControlMotion.BlurFullRawFraction).coerceAtLeast(0f)
            else target
        val liftResponse = if (fast) 0.45f - 0.10f * (lift.value / 0.1f).coerceIn(0f, 1f) else 0.35f
        val liftMoving = lift.advance(dt, liftTarget, liftResponse, 0.85f)
        // QSPanelExpandFraction.onFractionChanged: first element (header) at 0.5f, second elements (cards) at 0.86f.
        val fastReveal = fast && target >= CampusControlMotion.BlurFullRawFraction
        val showHeader = clampedExpand >= if (fastReveal) 0.2f else 0.5f
        val showCards = clampedExpand >= if (fastReveal) 0.2f else CampusControlMotion.BlurFullRawFraction
        var moving = panelMoving || blurMoving || liftMoving
        if (dragging) {
            val overResponse = if (fast) 0.35f - 0.05f * (stretch.value / (rootHeight * 0.2f)).coerceIn(0f, 1f) else 0.30f
            if (stretch.advance(dt, overTarget, overResponse, 0.86f)) moving = true
        }
        for (row in rows) {
            val showRow = if (row.index == 0) showHeader else showCards
            val wasShowing = if (row.index == 0) showingHeader else showingCards
            if (row.reveal(dt, showRow, showRow != wasShowing)) moving = true
            if (dragging && (overTarget > 0f || stretch.value > 0f)) {
                row.rebound.reset(
                    CampusControlMotion.rowChainOverDragOffsetPx(stretch.value, row.index, rootHeight) + row.reboundBase
                )
            } else {
                // QsElementsChain: control node (150,30), each follower (450,20), Origami units.
                val lead = row.index == 0
                val goal = if (lead) 0f else rows[row.index - 1].rebound.value
                if (row.rebound.advance(dt, goal, if (lead) 0.25065f else 0.15175f,
                        if (lead) 1.8151f else 0.7366f)) moving = true
                if (dragging) row.reboundBase = row.rebound.value
            }
        }
        showingHeader = showHeader
        showingCards = showCards
        if (phase == CampusControlPhase.Expanding && !panelMoving) phase = CampusControlPhase.Expanded
        if (closing && !panelMoving && !blurMoving) {
            resetPanel()
            return false
        }
        return moving
    }

    fun openService(service: CampusServiceId, sourceBounds: Rect?) {
        if (phase != CampusControlPhase.Expanded && phase != CampusControlPhase.Detail) return
        morphJob?.cancel()
        morphClosing = false
        selectedService = service
        activeMorphSourceBounds = sourceBounds
        phase = CampusControlPhase.Detail
        morphJob = scope.launch {
            morphAnim.animateTo(1f, SharedViewFallbackMotion.open)
        }
    }

    fun closeService() {
        if (phase != CampusControlPhase.Detail || morphClosing) return
        morphJob?.cancel()
        morphClosing = true
        morphJob = scope.launch {
            morphAnim.animateTo(0f, SharedViewFallbackMotion.close)
            if (phase == CampusControlPhase.Detail) {
                morphClosing = false
                selectedService = null
                activeMorphSourceBounds = null
                phase = CampusControlPhase.Expanded
            }
        }
    }

    private fun clearService() {
        morphJob?.cancel()
        morphClosing = false
        selectedService = null
        activeMorphSourceBounds = null
        morphJob = scope.launch { morphAnim.snapTo(0f) }
    }

    private fun resetPanel() {
        panel.reset()
        blur.reset()
        lift.reset()
        stretch.reset()
        rows.forEach { it.reset() }
        showingHeader = false
        showingCards = false
        armed = false
        phase = CampusControlPhase.Hidden
    }

    fun resetImmediate() {
        frameJob?.cancel()
        clearService()
        resetPanel()
    }
}

/** The home and overlay are siblings. Own the drag on the surface that received the down,
 * including the full card grid, and leave taps, horizontal motion and details to their children. */
@Composable
internal fun Modifier.campusControlCenterPull(
    state: CampusPullState,
    enabled: Boolean,
    onPanel: Boolean = false,
    canDrag: (Float) -> Boolean = { true },
    canStart: (Offset) -> Boolean = { true },
): Modifier {
    val latestCanStart by rememberUpdatedState(canStart)
    val latestCanDrag by rememberUpdatedState(canDrag)
    val haptic = LocalHapticFeedback.current
    val minFling = CampusControlMotion.MinFlingDpPerSecond * LocalDensity.current.density
    return pointerInput(state, enabled, onPanel, minFling) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (state.visible != onPanel || state.phase == CampusControlPhase.Detail ||
                state.phase == CampusControlPhase.Pulling || !latestCanStart(down.position)
            ) return@awaitEachGesture
            val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
            var owned = false
            var released = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull()?.takeIf { it.id == down.id } ?: break
                    tracker.addPosition(change.uptimeMillis, change.position)
                    if (!change.pressed) {
                        released = change.changedToUp()
                        if (owned) change.consume()
                        break
                    }
                    val deltaY = if (!owned) {
                        if (change.isConsumed) break
                        val total = change.position - down.position
                        if (maxOf(abs(total.x), abs(total.y)) <= viewConfiguration.touchSlop) continue
                        if (abs(total.y) <= abs(total.x) || (!onPanel && total.y <= 0f) || !latestCanDrag(total.y)) break
                        if (state.phase == CampusControlPhase.Detail || (!onPanel && state.visible)) break
                        state.beginDrag()
                        owned = true
                        total.y
                    } else change.positionChange().y
                    if (state.dragBy(deltaY, tracker.calculateVelocity().y)) {
                        haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    }
                    change.consume()
                }
            } finally {
                if (owned) state.finishDrag(released, if (released) tracker.calculateVelocity().y else 0f, minFling)
            }
        }
    }
}
