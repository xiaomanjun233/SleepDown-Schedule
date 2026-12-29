package com.xiaomanjun.sleepdownschedule.core.ui.interaction

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FloatSpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/** Editing permits a direct drag, but holding still should already pick up the card. */
internal suspend fun AwaitPointerEventScope.awaitLauncherPickup(down: PointerInputChange): PointerInputChange? {
    var finished = false
    val moved = withTimeoutOrNull(180L) {
        awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }.also { finished = true }
    }
    return if (finished) moved else currentEvent.changes.singleOrNull { it.id == down.id && it.pressed }
}

internal object LauncherDragMotion {
    const val WidgetScale = 1.05f
    val liftDistance = 8.dp
    val followLimit = 14.dp
    fun pickupScale(widthDp: Float) = 1f + (6f / widthDp.coerceAtLeast(1f)).coerceIn(WidgetScale - 1f, 0.085f)

    // Shorter response than the desktop shortcut menu: a move can start on touch slop.
    val pickup = spring<Float>(dampingRatio = 0.75f, stiffness = 440f, visibilityThreshold = 0.0005f)
    val clearBlur = spring<Float>(dampingRatio = 1f, stiffness = 109.66227f, visibilityThreshold = 1f / 256f)
    // ResizeFrame: bounce 0.2 / response 0.35, and a critically damped reverse at 0.45.
    val settle = spring<Float>(dampingRatio = 1f, stiffness = 194.95515f, visibilityThreshold = 0.002f)
    val reversePosition = spring<Float>(dampingRatio = 1f, stiffness = 194.95515f, visibilityThreshold = 0.25f)
    val position = spring<Float>(dampingRatio = 0.8f, stiffness = 322.2728f, visibilityThreshold = 0.25f)
    val snap = spring<Float>(dampingRatio = 0.8f, stiffness = 322.2728f, visibilityThreshold = 0.002f)
    private val blurPhase = tween<Float>(105, easing = CubicBezierEasing(0.33f, 0f, 0.67f, 1f))

    fun releaseVelocity(value: Float, pitch: Float) = value.coerceIn(-pitch * 6f, pitch * 6f)
    fun resizeThreshold(delta: Float, velocity: Float) =
        if (abs(velocity) > 1000f && velocity * delta > 0f) 0.33f else 0.5f

    fun axes(delta: Offset): Offset {
        // Ease the second axis into the diagonal sector. A hard switch at 22.5°
        // made the other edge jump by almost half a cell in a single event.
        fun axis(value: Float, other: Float): Float {
            val t = ((abs(value) / abs(other).coerceAtLeast(0.01f) - 0.41421356f) / 0.16f).coerceIn(0f, 1f)
            return value * t * t * (3f - 2f * t)
        }
        return Offset(axis(delta.x, delta.y), axis(delta.y, delta.x))
    }

    // ItemResizeFrame follows a valid finger at half speed. Blend in the other
    // half across the detent so crossing the grid boundary doesn't jump a cell.
    fun resizeTravel(distance: Float, pitch: Float): Float {
        if (pitch <= 0f) return 0f
        val t = (abs(distance) / pitch).coerceAtMost(1f)
        val u = ((t - 0.25f) * 2f).coerceIn(0f, 1f)
        val progress = (t + u * u * (3f - 2f * u)) * 0.5f
        return if (distance < 0f) -pitch * progress else pitch * progress
    }

    // The resize frame and the snapped content can have different dimensions under a finger.
    fun resizeBlur(dxPx: Float, dyPx: Float) = (maxOf(abs(dxPx), abs(dyPx)) / 40f).coerceAtMost(1f)

    fun pickupBlur(scale: Float, target: Float, widthPx: Float): Float =
        resizeBlur(minOf(abs(scale - 1f), abs(target - scale)) * widthPx, 0f)

    suspend fun blurOnDrop(blur: Animatable<Float, AnimationVector1D>) {
        blur.animateTo(0.32f, blurPhase)
        blur.animateTo(0f, blurPhase)
    }

    suspend fun land(
        scale: Animatable<Float, AnimationVector1D>,
        large: Boolean,
        onContact: () -> Unit = {},
    ) {
        // A small contact pulse on the held tile. Keep the larger ripple on neighbours.
        scale.animateTo(if (large) 0.992f else 0.982f, tween(128, easing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)))
        onContact()
        scale.animateTo(1f, snap)
    }
}

/** One writer per frame. Input only changes the target, never the rendered pose. */
internal class LauncherDragInertia {
    private var target = Offset.Zero
    private var velocity = Offset.Zero
    private var job: Job? = null
    var position by mutableStateOf(Offset.Zero)
        private set

    fun move(scope: CoroutineScope, destination: Offset, limit: Float) {
        if (limit > 0f) follow(scope, destination, limit)
    }

    fun resize(scope: CoroutineScope, destination: Offset) = follow(scope, destination, null)

    private fun follow(scope: CoroutineScope, destination: Offset, moveLimit: Float?) {
        if (target == destination) return
        target = destination
        if (job?.isActive == true) return
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var previous = 0L
            do {
                val now = withFrameNanos { it }
                val dt = if (previous == 0L) 1f / 120f else ((now - previous) / 1e9f).coerceIn(0f, 0.05f)
                previous = now
                if (moveLimit == null) {
                    // Independent X/Y finger springs. Do not apply the drag shadow's
                    // distance cap, which bypasses resistance on a fast stroke.
                    val nanos = (dt * 1e9f).toLong()
                    val start = position
                    position = Offset(
                        resizeSpring.getValueFromNanos(nanos, start.x, target.x, velocity.x),
                        resizeSpring.getValueFromNanos(nanos, start.y, target.y, velocity.y),
                    )
                    velocity = Offset(
                        resizeSpring.getVelocityFromNanos(nanos, start.x, target.x, velocity.x),
                        resizeSpring.getVelocityFromNanos(nanos, start.y, target.y, velocity.y),
                    )
                    continue
                }
                val limit = moveLimit
                val error = position - target
                // Critical spring with a soft fine-motion range and a faster catch-up
                // range. Bound the trailing distance even after a delayed frame.
                val t = ((error.getDistance() / limit - 0.18f) / 0.82f).coerceIn(0f, 1f)
                val omega = 42f + 46f * t * t * (3f - 2f * t)
                val decay = exp(-omega * dt)
                val c = velocity + error * omega
                val residual = (error + c * dt) * decay
                val bound = limit / residual.getDistance().coerceAtLeast(limit)
                position = target + residual * bound
                velocity = (velocity - c * (omega * dt)) * (decay * bound)
            } while ((target - position).getDistanceSquared() > 0.01f || velocity.getDistanceSquared() > 4f)
            position = target
            velocity = Offset.Zero
        }
    }

    fun freeze(): Offset {
        job?.cancel()
        velocity = Offset.Zero
        return position
    }

    fun reset() {
        freeze()
        target = Offset.Zero
        position = Offset.Zero
    }

    private companion object {
        // Launcher finger bounce 0.2, response 0.1 s. The release uses the slower 0.35 s spring.
        val resizeSpring = FloatSpringSpec(dampingRatio = 0.8f, stiffness = 3947.8418f)
    }
}

/** The radius is specified in physical pixels. Only an active foreground layer gets an effect. */
@Composable
internal fun rememberLauncherDragBlur(active: Boolean): ((Float) -> RenderEffect?)? {
    if (!active || android.os.Build.VERSION.SDK_INT < 31 || AppMaterialPreferences.effectiveSuperPerformance) return null
    return remember {
        val effects = arrayOfNulls<RenderEffect>(21)
        val select: (Float) -> RenderEffect? = { amount ->
            val px = (amount * 20f).roundToInt().coerceIn(0, 20)
            if (px == 0) null else effects[px] ?: BlurEffect(px.toFloat(), px.toFloat(), TileMode.Decal)
                .also { effects[px] = it }
        }
        select
    }
}
