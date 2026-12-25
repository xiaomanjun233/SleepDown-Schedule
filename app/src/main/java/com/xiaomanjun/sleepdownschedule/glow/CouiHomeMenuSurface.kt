package com.xiaomanjun.sleepdownschedule.glow

import android.view.MotionEvent
import android.view.VelocityTracker
import androidx.compose.foundation.layout.Box
import com.itos.coui.menu.CouiMenuSurface
import com.itos.coui.effect.CouiSpotlightTouch
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.itos.coui.motion.rememberCouiTouchMotion
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMenuSurfaceRequest
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeSurfaceTouch

/** The anchored menu host still owns hit testing, slide selection and the opening/return morph. */
@Composable
internal fun CouiHomeMenuSurface(request: NativeMenuSurfaceRequest, content: @Composable () -> Unit): Boolean {
    val surface = request.surface
    if (!surface.renderSurface) {
        Box(surface.modifier) { content() }
        return true
    }
    val backdrop = surface.backdrop ?: return false
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var touch by remember { mutableStateOf(NativeSurfaceTouch(Offset.Unspecified, false)) }
    val source = request.touchSource
    val sink = request.motion
    if (source != null) DisposableEffect(source) {
        source.onTouch = { event ->
            val local = coordinates?.takeIf { it.isAttached }?.screenToLocal(Offset(event.rawX, event.rawY))
            if (local != null && local.x.isFinite() && local.y.isFinite()) {
                touch = NativeSurfaceTouch(local,
                    event.actionMasked != MotionEvent.ACTION_UP && event.actionMasked != MotionEvent.ACTION_CANCEL)
            } else if (touch.pressed) {
                touch = touch.copy(pressed = false)
            }
        }
        onDispose { source.onTouch = null }
    }
    if (sink != null) {
        val motion = rememberCouiTouchMotion(expanded = true)
        LaunchedEffect(sink, motion) {
            snapshotFlow { listOf(motion.translationX.value, motion.translationY.value, motion.scaleX.value, motion.scaleY.value) }
                .collect { (x, y, sx, sy) -> sink.update(x, y, sx, sy) }
        }
        DisposableEffect(sink, motion) {
            val tracker = VelocityTracker.obtain()
            sink.onTouch = { event ->
                val point = Offset(event.rawX, event.rawY)
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        tracker.clear()
                        tracker.addMovement(event)
                        coordinates?.takeIf { it.isAttached }?.let { motion.begin(point, it.size) }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        tracker.addMovement(event)
                        motion.move(point)
                    }
                    MotionEvent.ACTION_UP -> {
                        tracker.addMovement(event)
                        tracker.computeCurrentVelocity(1)
                        motion.release(Offset(tracker.xVelocity, tracker.yVelocity))
                    }
                    MotionEvent.ACTION_CANCEL -> motion.release(Offset.Zero)
                }
            }
            onDispose {
                sink.onTouch = null
                sink.update(0f, 0f, 1f, 1f)
                tracker.recycle()
            }
        }
    }
    val performance = AppMaterialPreferences.effectiveSuperPerformance
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials
    val blurEnabled = !performance && (!usesGlow || GlowMaterialPreferences.visualBlurEnabled)
    CouiMenuSurface(
        backdrop = if (performance) null else rememberCouiGlassBackdrop(backdrop),
        dark = surface.dark,
        interactive = surface.followTouch && !performance,
        externalTouch = if (source != null) ({ CouiSpotlightTouch(touch.position, touch.pressed) }) else null,
        blurOverride = blurEnabled,
        modifier = surface.modifier.onGloballyPositioned { coordinates = it },
        content = content,
    )
    return true
}
