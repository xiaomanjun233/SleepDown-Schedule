package com.xiaomanjun.sleepdownschedule.feature.home.week

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.awaitLauncherPickup
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseShortcutController
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseShortcutRequest

internal fun Modifier.weekCourseBodyGesture(
    enabled: Boolean,
    customTimeLocked: Boolean,
    courseId: Long,
    editWeek: Int,
    currentSpan: Int,
    haptic: HapticFeedback,
    shortcuts: CourseShortcutController?,
    weekEditMotionState: WeekEditOverlayController?,
    isEditMode: () -> Boolean,
    onBodyDraggingChanged: (Boolean) -> Unit,
    onClickBody: () -> Unit,
    onOpenShortcut: () -> CourseShortcutRequest?,
    onStartBodyDrag: (Offset, CourseShortcutRequest?) -> Boolean,
    onDragBody: (Offset) -> Unit,
    onFinishBodyDrag: (Velocity) -> Unit,
    onCancelBodyDrag: () -> Unit
): Modifier {
    if (!enabled) return this
    // Editing is read through updated state, never a pointerInput key: switching into edit
    // mode must not cancel the finger that is about to move the course.
    return pointerInput(customTimeLocked, courseId, editWeek, currentSpan) {
        awaitEachGesture {
            // Claim the card contact before the outer blank-area detector sees it. Pager
            // scrolling still observes this down and wins once it consumes movement/slop.
            val down = awaitFirstDown()
            down.consume()
            val direct = isEditMode() && !customTimeLocked
            val longPress = if (direct) awaitLauncherPickup(down)
                else awaitLongPressOrCancellation(down.id)
            if (longPress == null) {
                val up = currentEvent.changes.firstOrNull { it.id == down.id }
                if (up != null && up.changedToUpIgnoreConsumed() && !up.isConsumed) {
                    up.consume()
                    if (!isEditMode() || customTimeLocked) onClickBody()
                }
                return@awaitEachGesture
            }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val shortcutGesture = !isEditMode()
            var heldShortcut: CourseShortcutRequest? = null
            // A held card gets immediate feedback. Give a moving finger a short chance
            // to claim the gesture before allocating the menu window and home blur.
            var shortcutDeadline = if (shortcutGesture) SystemClock.uptimeMillis() + 80L else 0L
            val shortcutDrift = minOf(viewConfiguration.touchSlop, 1.5.dp.toPx())
            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(longPress.uptimeMillis, longPress.position)
            var accumulated = Offset.Zero
            var dragging = !shortcutGesture && !customTimeLocked &&
                onStartBodyDrag(if (direct) down.position else longPress.position, null)
            if (dragging && direct) onDragBody(longPress.position - down.position)
            var released = false
            try {
                while (true) {
                    val event = if (shortcutDeadline == 0L) {
                        awaitPointerEvent()
                    } else {
                        withTimeoutOrNull(shortcutDeadline - SystemClock.uptimeMillis()) { awaitPointerEvent() }
                    }
                    if (event == null) {
                        shortcutDeadline = 0L
                        heldShortcut = onOpenShortcut()
                        continue
                    }
                    val change = event.changes.firstOrNull { it.id == longPress.id } ?: break
                    if (event.changes.any { it.id != longPress.id && it.pressed } || change.isConsumed) break
                    if (!change.pressed) {
                        released = change.changedToUpIgnoreConsumed()
                        change.consume()
                        break
                    }
                    val delta = change.positionChange()
                    accumulated += delta
                    if (shortcutDeadline != 0L && accumulated.getDistance() > shortcutDrift) shortcutDeadline = 0L
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    change.consume()
                    if (!dragging && !customTimeLocked && accumulated.getDistance() > viewConfiguration.touchSlop) {
                        dragging = onStartBodyDrag(longPress.position, heldShortcut)
                        if (dragging) onDragBody(accumulated)
                    } else if (dragging) {
                        onDragBody(delta)
                    }
                }
            } finally {
                if (dragging) {
                    onBodyDraggingChanged(false)
                    if (weekEditMotionState?.rootOwnsMoveGesture == true) {
                        // The stable week root continues receiving this pointer after paging
                        // disposes the original card. It also owns release and cancellation.
                    } else if (released) {
                        onFinishBodyDrag(velocityTracker.calculateVelocity())
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    } else {
                        onCancelBodyDrag()
                    }
                } else if (shortcutGesture) {
                    if (released && heldShortcut == null) onOpenShortcut()
                    if (!released) heldShortcut?.let { shortcuts?.cancel(it) }
                }
            }
        }
    }
}

internal fun Modifier.weekCourseResizeHandleGesture(
    courseId: Long,
    editWeek: Int,
    currentSpan: Int,
    haptic: HapticFeedback,
    isHandleDragging: () -> Boolean,
    onHandleDraggingChanged: (Boolean) -> Unit,
    buildResizeRequest: () -> WeekEditOverlayRequest?,
    onStartOverlay: (WeekEditOverlayRequest) -> Unit,
    onDragOverlay: (Offset) -> Unit,
    onFinishResizeOverlay: (Velocity) -> Unit,
    onCancelOverlay: () -> Unit
): Modifier = pointerInput(courseId, editWeek, currentSpan) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        val first = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
        val request = buildResizeRequest() ?: return@awaitEachGesture
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        tracker.addPosition(first.uptimeMillis, first.position)
        onHandleDraggingChanged(true)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onStartOverlay(request)
        var completed = false
        try {
            onDragOverlay(Offset(0f, first.position.y - down.position.y))
            completed = drag(first.id) { change ->
                tracker.addPosition(change.uptimeMillis, change.position)
                onDragOverlay(Offset(0f, change.positionChange().y))
                change.consume()
            }
        } finally {
            if (isHandleDragging()) {
                if (completed) {
                    onFinishResizeOverlay(tracker.calculateVelocity())
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else onCancelOverlay()
                onHandleDraggingChanged(false)
            }
        }
    }
}
