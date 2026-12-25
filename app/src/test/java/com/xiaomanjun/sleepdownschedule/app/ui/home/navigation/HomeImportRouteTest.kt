package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import android.app.Application
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.lifecycleScope
import com.xiaomanjun.sleepdownschedule.app.ui.UnifiedImportFormState
import com.xiaomanjun.sleepdownschedule.core.ui.material.DockImportSource
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.feature.settings.TabletSettingsExitState
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HomeImportRouteTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val form = UnifiedImportFormState(SavedStateHandle())
    private val panes = HomePaneNavigation(mutableStateOf(HomeSidebarDestination.Settings), form)
    private val largeScreen = mutableStateOf(true)

    @Test fun pendingSettingsDecisionAndSubmissionProtectTheExistingForm() {
        compose.runOnIdle {
            val route = HomeImportRoute(compose.activity, panes, largeScreen, compose.activity.lifecycleScope)
            val settings = TabletSettingsExitState({ SettingsPage.Schedule }, { true }, {})
            val file = Uri.parse("content://test/example.ics")
            panes.settingsExit = settings
            panes.showPane(HomeSidebarDestination.Settings)
            form.input = "original"
            route.open("cancelled")
            requireNotNull(settings.requestFor(SettingsPage.Schedule)).finish(false)
            assertEquals("original", form.input)
            route.open("approved", listOf(file))
            assertEquals("original", form.input)
            requireNotNull(settings.requestFor(SettingsPage.Schedule)).finish(true)
            assertEquals(HomeSidebarDestination.EduImport, panes.activeDestination)
            assertEquals("approved", form.input)
            assertEquals(listOf(file), form.initialFiles)
            form.submitting = true
            assertFalse(route.open("ignored"))
            assertEquals("approved", form.input)
        }
    }

    @Test fun blockedAndLargeScreenDockLaunchesEachReleaseTheSourceOnce() {
        compose.runOnIdle {
            val route = HomeImportRoute(compose.activity, panes, largeScreen, compose.activity.lifecycleScope)
            var releases = 0
            largeScreen.value = false
            route.openFromDock(DockImportSource(Rect.Zero, release = { releases++ })) { true }
            assertEquals(1, releases)
            assertFalse(route.dockOpening)
            largeScreen.value = true
            route.openFromDock(DockImportSource(Rect.Zero, release = { releases++ })) { false }
            assertEquals(2, releases)
            assertFalse(route.dockOpening)
            assertEquals(HomeSidebarDestination.EduImport, panes.activeDestination)
        }
    }
}
