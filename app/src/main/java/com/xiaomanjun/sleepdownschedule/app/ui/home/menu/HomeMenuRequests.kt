package com.xiaomanjun.sleepdownschedule.app.ui.home.menu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase

/** Each destination waits for the menu to retract. A closing week dialog still blocks page input. */
internal class HomeMenuRequests(private val menu: HomeMenuState) {
    private var pendingQuickSettings by mutableStateOf(false)
    private var pendingManager by mutableStateOf(false)
    private var pendingJumpWeek by mutableStateOf(false)
    var jumpWeekMounted by mutableStateOf(false)
        private set
    var jumpWeekVisible by mutableStateOf(false)
        private set

    val awaitingDestination get() = pendingQuickSettings || pendingManager || pendingJumpWeek

    fun quickSettings() {
        pendingQuickSettings = true
        menu.request = null
    }

    fun scheduleManager() {
        pendingManager = true
        menu.request = null
    }

    fun jumpWeek() {
        pendingJumpWeek = true
        menu.request = null
    }

    fun dismissJumpWeek() {
        jumpWeekVisible = false
    }

    fun finishJumpWeek() {
        jumpWeekVisible = false
        jumpWeekMounted = false
    }

    @Composable
    fun Deliver(
        screen: () -> Screen,
        scheduleId: Int,
        onQuickSettings: () -> Unit,
        onScheduleManager: () -> Unit
    ) {
        fun ready() = screen() is Screen.Home && menu.motion.phase == HomeAnchoredOverlayPhase.Idle

        LaunchedEffect(pendingQuickSettings, menu.motion.phase, screen()) {
            if (!pendingQuickSettings || !ready()) return@LaunchedEffect
            pendingQuickSettings = false
            onQuickSettings()
        }
        LaunchedEffect(pendingManager, menu.motion.phase, screen(), scheduleId) {
            if (!pendingManager || !ready()) return@LaunchedEffect
            pendingManager = false
            onScheduleManager()
        }
        LaunchedEffect(pendingJumpWeek, menu.motion.phase, screen(), scheduleId) {
            if (!pendingJumpWeek || !ready()) return@LaunchedEffect
            pendingJumpWeek = false
            jumpWeekMounted = true
            jumpWeekVisible = true
        }
    }
}
