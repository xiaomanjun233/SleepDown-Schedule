package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.UnifiedImportFormState
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDockTab
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerState
import com.xiaomanjun.sleepdownschedule.feature.settings.TabletSettingsExitState
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HomeTabNavigationTest {
    private val panes = HomePaneNavigation(
        mutableStateOf(HomeSidebarDestination.Settings), UnifiedImportFormState(SavedStateHandle())
    )
    private val tabs = HomeTabNavigation(panes, HomeMode.Day)
    private val picker = SchedulePickerState()

    @Test fun sidebarWaitsForPickerCancellationAndThenForSettingsApproval() {
        val settings = TabletSettingsExitState({ SettingsPage.Schedule }, { true }, {})
        panes.settingsExit = settings
        panes.showPane(HomeSidebarDestination.Settings)
        picker.phase = CustomizeUiState.Picker
        var finishPicker: (() -> Unit)? = null
        tabs.requestSidebarAction(picker, { finishPicker = it }) { tabs.showMode(HomeMode.Week) }
        assertFalse(panes.busy)
        assertEquals(HomeSidebarDestination.Schedules, tabs.sidebarSelection(picker.overlayVisible))
        assertEquals(HomeSidebarDestination.Settings, tabs.tabSelection)
        picker.phase = CustomizeUiState.Home
        requireNotNull(finishPicker).invoke()
        requireNotNull(settings.requestFor(SettingsPage.Schedule)).finish(false)
        assertEquals(HomeMode.Day, tabs.mode)
        assertEquals(HomeSidebarDestination.Settings, panes.activeDestination)
        tabs.selectDock(HomeDockTab.Week.ordinal)
        requireNotNull(settings.requestFor(SettingsPage.Schedule)).finish(true)
        assertEquals(Screen.Home, panes.screen)
        assertEquals(HomeMode.Week, tabs.mode)
        assertEquals(HomeSidebarDestination.Week, tabs.sidebarSelection(false))
    }

    @Test fun sidebarSkipsAnExitingPickerAndKeepsTheRetainedPaneOutOfHomeSelection() {
        panes.showPane(HomeSidebarDestination.EduImport)
        assertEquals(HomeSidebarDestination.EduImport, tabs.sidebarSelection(false))
        assertEquals(HomeSidebarDestination.Settings, tabs.tabSelection)
        picker.phase = CustomizeUiState.ExitingPicker
        tabs.requestSidebarAction(picker, { error("cancelled a second time") }) { error("left during exit") }
        panes.showHome()
        assertEquals(HomeSidebarDestination.Day, tabs.sidebarSelection(false))
    }

    @Test fun weekJumpWaitsForTheNextFrameAndBoundsTheTarget() = runBlocking {
        val clock = BroadcastFrameClock()
        tabs.showMode(HomeMode.Week)
        var target: Int? = null
        val job = launch(clock, start = CoroutineStart.UNDISPATCHED) {
            tabs.jumpToWeek(25, 18) { target = it }
        }
        assertNull(target)
        clock.sendFrame(16_000_000L)
        job.join()
        assertEquals(18, target)
    }
}
