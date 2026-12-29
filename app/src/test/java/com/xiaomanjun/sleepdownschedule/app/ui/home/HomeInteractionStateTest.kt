package com.xiaomanjun.sleepdownschedule.app.ui.home

import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeInteractionStateTest {
    private val clear = HomeOverlayPresence(
        menu = null, menuActive = false, editorVisible = false,
        popupRequested = false, popupBackground = false, campusVisible = false,
    )

    private fun state(
        overlays: HomeOverlayPresence = clear,
        home: Boolean = true, loaded: Boolean = true, mode: HomeMode = HomeMode.Week,
        switching: Boolean = false, busy: Boolean = false,
        picker: CustomizeUiState = CustomizeUiState.Home,
        modal: Boolean = false, copying: Boolean = false, landscape: Boolean = false, preview: Boolean = false,
    ) = HomeInteractionState(home, loaded, mode, switching, busy, picker, overlays, modal, copying, landscape, preview)

    @Test fun modalAndMotionOwnersBlockNavigationAndWeekAdditionTogether() {
        listOf(
            state(clear.copy(editorVisible = true)),
            state(clear.copy(popupRequested = true)),
            state(clear.copy(popupBackground = true)),
            state(clear.copy(campusVisible = true)),
            state(clear.copy(menuActive = true)),
            state(modal = true), state(copying = true), state(switching = true), state(busy = true),
        ).forEach {
            assertFalse(it.canUseHomeNavigation)
            assertFalse(it.canSelectWeekAddSlot)
            assertFalse(it.canUseSidebar)
            assertTrue(it.campusGestureMounted)
        }
        assertTrue(state().canSelectWeekAddSlot)
        assertTrue(state(mode = HomeMode.Day).canUseHomeNavigation)
        assertFalse(state(mode = HomeMode.Day).canSelectWeekAddSlot)
        assertFalse(state(loaded = false).campusGestureMounted)
        assertFalse(state(home = false).campusGestureMounted)
        assertFalse(state(home = false).canUseHomeNavigation)
        assertTrue(state(home = false).canUseSidebar)
    }

    @Test fun retainedFramesOnlyFreezeWhenTheirBackdropCanBeReused() {
        val add = clear.copy(menu = HomeAnchoredOverlayKind.Add, menuActive = true)
        val returningEditor = clear.copy(editorVisible = true)
        assertFalse(state(clear.copy(popupRequested = true)).freezeBackground)
        assertTrue(state(clear.copy(popupBackground = true)).freezeBackground)
        assertTrue(state(add).freezeBackground)
        assertFalse(state(add, landscape = true).freezeBackground)
        assertTrue(state(add.copy(menu = HomeAnchoredOverlayKind.Personalize), landscape = true).freezeBackground)
        assertTrue(state(returningEditor, landscape = true).freezeBackground)
        assertFalse(state(returningEditor, switching = true).freezeBackground)
        assertFalse(state(returningEditor, preview = true).freezeBackground)
        assertFalse(state(returningEditor, home = false).freezeBackground)
    }

    @Test fun stablePickerAllowsPaneSwitchesWhileTransitionsKeepOwnership() {
        listOf(CustomizeUiState.Picker, CustomizeUiState.ShowingEntryButton).forEach {
            assertTrue(state(picker = it).canUseSidebar)
            assertFalse(state(picker = it).canUseHomeNavigation)
            assertFalse(state(picker = it).weekEditInteractionEnabled)
            assertFalse(state(picker = it, modal = true).canUseSidebar)
        }
        listOf(
            CustomizeUiState.CapturingSnapshots, CustomizeUiState.EnteringPicker, CustomizeUiState.CreatingCombination,
            CustomizeUiState.DeletingCombination, CustomizeUiState.Applying, CustomizeUiState.ExitingPicker,
        ).forEach {
            assertFalse(state(picker = it).canUseSidebar)
            assertFalse(state(picker = it).canSelectWeekAddSlot)
        }
    }
}
