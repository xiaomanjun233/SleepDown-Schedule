// Based on Kyant0/AndroidLiquidGlass catalog components, Apache-2.0.
// Modified for SleepDown-Schedule.
package com.xiaomanjun.sleepdownschedule.glass.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Tracks Kyant press/drag elastic motion for liquid glass controls.
 * Pointer-following light rendering is owned uniformly by COUI [com.itos.coui.effect.rememberCouiSpotlight].
 */
class InteractiveHighlight(
    val animationScope: CoroutineScope,
    val acceptsGesture: (size: Size, offset: Offset) -> Boolean = { _, _ -> true },
    private val pressProgressAnimationSpec: FiniteAnimationSpec<Float> = spring(0.5f, 300f, 0.001f),
    private val positionAnimationSpec: FiniteAnimationSpec<Offset> = spring(0.5f, 300f, Offset.VisibilityThreshold)
) {

    private val pressProgressAnimation =
        Animatable(0f, 0.001f)
    private val positionAnimation =
        Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)

    private var startPosition = Offset.Zero
    private var inputGeneration = 0L
    private var draggedBeyondSlop = false

    val pressProgress: Float get() = pressProgressAnimation.value
    val offset: Offset get() = positionAnimation.value - startPosition
    val wasDraggedBeyondSlop: Boolean get() = draggedBeyondSlop

    private fun settle(generation: Long = inputGeneration) {
        animationScope.launch {
            if (com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance) {
                pressProgressAnimation.snapTo(0f)
                positionAnimation.snapTo(startPosition)
                return@launch
            }
            // Release work is intentionally asynchronous so the spring can finish after UP. A
            // newer DOWN must invalidate this queued release before it can cancel the new press.
            if (generation != inputGeneration) return@launch
            launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
            launch { positionAnimation.animateTo(startPosition, positionAnimationSpec) }
        }
    }

    val gestureModifier: Modifier get() = if (com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance) Modifier else highlightGestureModifier
    private val highlightGestureModifier: Modifier =
        Modifier.pointerInput(animationScope) {
            var gestureAccepted = false
            var gestureGeneration = inputGeneration
            val touchSlopSq = viewConfiguration.touchSlop * viewConfiguration.touchSlop
            try {
                inspectDragGestures(
                    onDragStart = { down ->
                        draggedBeyondSlop = false
                        gestureGeneration = ++inputGeneration
                        gestureAccepted = acceptsGesture(
                            Size(size.width.toFloat(), size.height.toFloat()),
                            down.position
                        )
                        if (!gestureAccepted) {
                            settle(gestureGeneration)
                            return@inspectDragGestures
                        }
                        startPosition = down.position
                        animationScope.launch {
                            if (gestureGeneration != inputGeneration) return@launch
                            launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
                            launch { positionAnimation.snapTo(startPosition) }
                        }
                    },
                    onDragEnd = {
                        if (gestureAccepted) settle(gestureGeneration)
                        gestureAccepted = false
                    },
                    onDragCancel = {
                        if (gestureAccepted) settle(gestureGeneration)
                        gestureAccepted = false
                    }
                ) { change, _ ->
                    if (gestureAccepted) {
                        val delta = change.position - startPosition
                        if (delta.x * delta.x + delta.y * delta.y > touchSlopSq) {
                            draggedBeyondSlop = true
                        }
                        val updateGeneration = gestureGeneration
                        animationScope.launch {
                            if (updateGeneration == inputGeneration) {
                                positionAnimation.snapTo(change.position)
                            }
                        }
                    }
                }
            } finally {
                // Window focus changes can cancel pointer input without delivering an up/cancel.
                // Always settle so a resumed LiquidButton cannot keep a stale translation/scale.
                val cancellationGeneration = ++inputGeneration
                settle(cancellationGeneration)
            }
        }
}
