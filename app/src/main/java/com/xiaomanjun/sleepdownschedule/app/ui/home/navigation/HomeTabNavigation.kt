package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDockTab
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerState
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** The phone Dock and the sidebar share a mode, but the sidebar may first have to cancel a preview. */
internal class HomeTabNavigation(
    val panes: HomePaneNavigation,
    initialMode: HomeMode
) {
    var mode by mutableStateOf(initialMode)

    private val homeDestination get() = when (mode) {
        HomeMode.Day -> HomeSidebarDestination.Day
        HomeMode.Week -> HomeSidebarDestination.Week
    }

    val tabSelection get() = if (panes.screen is Screen.Config) HomeSidebarDestination.Settings else homeDestination

    fun sidebarSelection(pickerVisible: Boolean) = when {
        pickerVisible -> HomeSidebarDestination.Schedules
        else -> panes.activeDestination ?: homeDestination
    }

    fun selectDock(index: Int) {
        when (HomeDockTab.entries[index]) {
            HomeDockTab.Day -> panes.requestExit { showMode(HomeMode.Day) }
            HomeDockTab.Week -> panes.requestExit { showMode(HomeMode.Week) }
            HomeDockTab.Settings -> if (panes.activeDestination != HomeSidebarDestination.Settings) {
                panes.requestExit { panes.showPane(HomeSidebarDestination.Settings) }
            }
        }
    }

    fun showMode(next: HomeMode) {
        mode = next
        panes.showHome()
    }

    fun requestSidebarAction(
        picker: SchedulePickerState,
        cancelPicker: (onFinished: () -> Unit) -> Unit,
        action: () -> Unit
    ) {
        if (picker.phase is CustomizeUiState.Picker) {
            cancelPicker { panes.requestExit(action) }
        } else if (!picker.overlayVisible) {
            panes.requestExit(action)
        }
    }

    suspend fun jumpToWeek(requestedWeek: Int, totalWeeks: Int, select: (Int) -> Unit) {
        val boundedWeek = requestedWeek.coerceIn(1, totalWeeks.coerceAtLeast(1))
        if (mode != HomeMode.Week) {
            mode = HomeMode.Week
            // Settle the current week surface before starting the target week's transition.
            delay(220)
        } else {
            withFrameNanos { }
        }
        select(boundedWeek)
    }
}

@Composable
internal fun rememberHomeDockSelection(tabs: HomeTabNavigation): (Int) -> Unit {
    // Keep the callback stable when the default mode or the active schedule changes.
    val current = rememberUpdatedState(tabs)
    return remember { { index: Int -> current.value.selectDock(index) } }
}
