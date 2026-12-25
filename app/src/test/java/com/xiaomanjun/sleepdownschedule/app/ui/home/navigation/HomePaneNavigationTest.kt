package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.UnifiedImportFormState
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.feature.settings.TabletSettingsExitState
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePaneNavigationTest {
    private val panes = HomePaneNavigation(
        mutableStateOf(HomeSidebarDestination.Settings), UnifiedImportFormState(SavedStateHandle())
    )
    private val settings = TabletSettingsExitState({ SettingsPage.Schedule }, { true }, {})

    @Test fun systemBackCannotReplaceAnUnfinishedSidebarRequest() {
        panes.settingsExit = settings
        panes.showPane(HomeSidebarDestination.Settings)
        assertTrue(panes.interceptsBack)
        panes.requestExit { panes.showPane(HomeSidebarDestination.EduImport) }
        panes.onBack { error("back displaced the original request") }
        assertTrue(panes.busy)
        requireNotNull(settings.requestFor(SettingsPage.Schedule)).finish(true)
        assertEquals(HomeSidebarDestination.EduImport, panes.activeDestination)
        assertFalse(panes.busy)
    }

    @Test fun retainedSettingsDoNotInterceptHomeOrExecuteACancelledRequest() {
        panes.settingsExit = settings
        panes.showPane(HomeSidebarDestination.Settings)
        panes.onBack { error("navigation after dismissal") }
        val late = requireNotNull(settings.requestFor(SettingsPage.Schedule))
        panes.showHome()
        late.finish(true)
        assertNull(panes.activeDestination)
        assertFalse(panes.interceptsBack)
        assertFalse(panes.busy)
        panes.requestExit { panes.showPane(HomeSidebarDestination.Courses) }
        assertEquals(HomeSidebarDestination.Courses, panes.activeDestination)
    }

    @Test fun submittingPreventsLeavingImportAndBackReturnsHomeAfterCompletion() {
        panes.showPane(HomeSidebarDestination.EduImport)
        panes.importForm.submitting = true
        assertTrue(panes.busy)
        panes.requestExit { error("left during submission") }
        panes.onBack { error("finished activity") }
        assertEquals(HomeSidebarDestination.EduImport, panes.activeDestination)
        panes.importForm.submitting = false
        panes.onBack { error("finished activity") }
        assertEquals(Screen.Home, panes.screen)
        assertFalse(panes.interceptsBack)
    }

    @Test fun courseEditorDecidesWhetherToLeaveAndDoesNotInterceptOtherPanes() {
        panes.showPane(HomeSidebarDestination.Courses)
        var proceed: (() -> Unit)? = null
        panes.courseExitHandler = { proceed = it }
        panes.requestExit { panes.showPane(HomeSidebarDestination.Settings) }
        assertEquals(HomeSidebarDestination.Courses, panes.activeDestination)
        requireNotNull(proceed).invoke()
        panes.requestExit(panes::showHome)
        assertEquals(Screen.Home, panes.screen)
    }
}
