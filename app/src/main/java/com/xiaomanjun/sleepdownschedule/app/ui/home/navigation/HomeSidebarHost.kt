package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeSceneSources
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeSchedulePicker
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebar
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerState
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun HomeSidebarHost(
    tabs: HomeTabNavigation,
    motion: HomePageMotion,
    metrics: HomeAdaptiveMetrics,
    scene: HomeSceneSources,
    config: ScheduleConfigEntity,
    pickerState: SchedulePickerState,
    picker: HomeSchedulePicker,
    scope: CoroutineScope,
    navigationEnabled: Boolean,
    onTabBarBoundsChanged: (Rect?) -> Unit,
    onJumpWeek: () -> Unit,
    onOpenCourses: () -> Unit
) {
    val panes = tabs.panes
    fun request(action: () -> Unit) {
        tabs.requestSidebarAction(pickerState, { done ->
            picker.exitPicker(apply = false, onFinished = done)
        }, action)
    }

    fun afterHomeTransition(action: suspend () -> Unit) {
        panes.showHome()
        scope.launch {
            withFrameNanos { }
            snapshotFlow { motion.root.moving }.first { !it }
            action()
        }
    }

    HomeSidebar(
        state = motion.sidebar,
        metrics = metrics,
        onTabBarBoundsChanged = onTabBarBoundsChanged,
        selected = tabs.sidebarSelection(pickerState.overlayVisible),
        config = config,
        backdrop = if (pickerState.overlayVisible) scene.picker else scene.chrome,
        followHomeGlass = panes.screen is Screen.Home,
        tabSelection = tabs.tabSelection,
        navigationEnabled = navigationEnabled,
        visible = metrics.isTabletLandscape || pickerState.phase is CustomizeUiState.Home ||
            pickerState.phase is CustomizeUiState.ShowingEntryButton,
        onJumpWeek = { request { afterHomeTransition { onJumpWeek() } } },
        onNavigate = { destination ->
            if (destination != HomeSidebarDestination.Schedules || !pickerState.overlayVisible) {
                request {
                    when (destination) {
                        HomeSidebarDestination.Day -> tabs.showMode(HomeMode.Day)
                        HomeSidebarDestination.Week -> tabs.showMode(HomeMode.Week)
                        HomeSidebarDestination.Settings, HomeSidebarDestination.EduImport -> panes.showPane(destination)
                        HomeSidebarDestination.Courses -> {
                            if (metrics.isTabletLandscape) panes.showPane(destination) else onOpenCourses()
                        }
                        HomeSidebarDestination.Schedules -> afterHomeTransition {
                            // Do not capture the picker until Home has had a frame at rest.
                            withFrameNanos { }
                            if (panes.screen is Screen.Home) picker.enterCustomizePage()
                        }
                    }
                }
            }
        }
    )
}
