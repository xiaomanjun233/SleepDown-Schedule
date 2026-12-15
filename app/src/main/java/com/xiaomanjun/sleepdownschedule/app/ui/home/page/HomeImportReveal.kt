package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuState
import com.xiaomanjun.sleepdownschedule.feature.home.HomeImportHandoffState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import com.xiaomanjun.sleepdownschedule.model.AppState
import kotlinx.coroutines.flow.first

/** Keep the old timetable until the last preview frame, then reveal only the live target. */
@Composable
internal fun rememberImportHomeReveal(
    scheduleId: Int?,
    handoff: HomeImportHandoffState,
    dialogs: HomeDialogState,
    menu: HomeMenuState,
    schedules: State<AppState>,
    rendered: State<AppState>,
    returnToWeek: () -> Unit,
    onRevealed: (Int) -> Unit
): State<Float> {
    val reveal = remember { Animatable(1f) }
    val currentReturn by rememberUpdatedState(returnToWeek)
    val currentOnRevealed by rememberUpdatedState(onRevealed)
    LaunchedEffect(scheduleId) {
        if (scheduleId == null) return@LaunchedEffect
        dialogs.dismiss()
        menu.request = null
        snapshotFlow {
            !handoff.previewMounted && dialogs.rendered == null &&
                menu.motion.phase == HomeAnchoredOverlayPhase.Idle
        }.first { it }

        currentReturn()
        reveal.snapTo(0f)
        handoff.releaseSource()
        snapshotFlow {
            dialogs.rendered == null && handoff.isTargetReady(scheduleId, schedules.value, rendered.value)
        }.first { it }
        withFrameNanos { }
        reveal.animateTo(1f, tween(300, easing = CubicBezierEasing(0.22f, 0.72f, 0.20f, 1f)))
        handoff.complete()
        currentOnRevealed(scheduleId)
    }
    return reveal.asState()
}
