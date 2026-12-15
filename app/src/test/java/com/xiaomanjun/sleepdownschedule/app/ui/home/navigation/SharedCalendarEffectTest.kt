package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.UnifiedImportFormState
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.feature.settings.TabletSettingsExitState
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SharedCalendarEffectTest {
    @get:Rule val compose = createComposeRule()
    private val panes = HomePaneNavigation(
        mutableStateOf(HomeSidebarDestination.Settings), UnifiedImportFormState(SavedStateHandle())
    )
    private val uri = Uri.parse("content://test/first.ics")
    private val incoming = mutableStateOf<Uri?>(uri)
    private val reading = mutableListOf<Uri>()
    private val opened = mutableListOf<Uri>()
    private val finishRead = CompletableDeferred<Unit>()

    private fun receiveShare() {
        compose.setContent {
            SharedCalendarEffect(incoming.value, !panes.busy, panes, { incoming.value = null }) {
                reading += it
                finishRead.await()
                opened += it
            }
        }
        compose.waitForIdle()
    }

    @Test fun clearingTheIncomingIntentDoesNotCancelASlowRead() {
        receiveShare()
        assertNull(incoming.value)
        assertEquals(listOf(uri), reading)
        compose.runOnIdle { finishRead.complete(Unit) }
        compose.runOnIdle { assertEquals(listOf(uri), opened) }
    }

    @Test fun cancellingSettingsExitSkipsReadAndAnotherShareCanBeApproved() {
        val settings = TabletSettingsExitState({ SettingsPage.Schedule }, { true }, {})
        panes.settingsExit = settings
        panes.showPane(HomeSidebarDestination.Settings)
        receiveShare()
        compose.runOnIdle { requireNotNull(settings.requestFor(SettingsPage.Schedule)).finish(false) }
        compose.runOnIdle {
            assertEquals(HomeSidebarDestination.Settings, panes.activeDestination)
            assertTrue(reading.isEmpty())
            incoming.value = uri
        }
        compose.runOnIdle { requireNotNull(settings.requestFor(SettingsPage.Schedule)).finish(true) }
        compose.runOnIdle {
            assertEquals(Screen.Home, panes.screen)
            finishRead.complete(Unit)
        }
        compose.runOnIdle { assertEquals(listOf(uri), opened) }
    }

    @Test fun leavingHomeDuringReadPreventsDelayedPreviewEvenAfterReturning() {
        receiveShare()
        compose.runOnIdle { panes.showPane(HomeSidebarDestination.Settings) }
        compose.runOnIdle { panes.showHome() }
        compose.runOnIdle { finishRead.complete(Unit) }
        compose.runOnIdle {
            assertEquals(listOf(uri), reading)
            assertTrue(opened.isEmpty())
        }
    }

    @Test fun newerShareReplacesAnUnfinishedRead() {
        receiveShare()
        val newer = Uri.parse("content://test/second.ics")
        compose.runOnIdle { incoming.value = newer }
        compose.runOnIdle { finishRead.complete(Unit) }
        compose.runOnIdle {
            assertEquals(listOf(uri, newer), reading)
            assertEquals(listOf(newer), opened)
        }
    }
}
