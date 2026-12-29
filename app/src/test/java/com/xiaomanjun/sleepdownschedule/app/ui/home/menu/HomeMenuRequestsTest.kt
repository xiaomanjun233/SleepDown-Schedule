package com.xiaomanjun.sleepdownschedule.app.ui.home.menu

import android.app.Application
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredMorphState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HomeMenuRequestsTest {
    @get:Rule val compose = createComposeRule()

    private val menu = HomeMenuState(HomeAnchoredMorphState())
    private val requests = HomeMenuRequests(menu)
    private val screen = mutableStateOf<Screen>(Screen.Home)
    private val scheduleId = mutableIntStateOf(1)
    private val opened = mutableListOf<String>()

    private fun startClosing() {
        menu.addButtonBounds = Rect(0f, 0f, 48f, 48f)
        menu.open(HomeAnchoredOverlayKind.Add)
        menu.motion.phase = HomeAnchoredOverlayPhase.Closing
        compose.setContent {
            val id = scheduleId.intValue
            requests.Deliver(
                screen = { screen.value },
                scheduleId = id,
                onQuickSettings = { opened += "quick-$id" },
                onScheduleManager = { opened += "manager-$id" }
            )
        }
    }

    @Test
    fun jumpWeekWaitsForHomeAndRetainsInputBlockThroughDismissal() {
        startClosing()
        compose.runOnIdle { requests.jumpWeek() }
        compose.runOnIdle {
            assertNull(menu.request)
            assertTrue(requests.awaitingDestination)
            assertFalse(requests.jumpWeekMounted)
            screen.value = Screen.Config
            menu.motion.phase = HomeAnchoredOverlayPhase.Idle
        }
        compose.runOnIdle {
            assertFalse(requests.jumpWeekMounted)
            screen.value = Screen.Home
        }
        compose.runOnIdle {
            assertFalse(requests.awaitingDestination)
            assertTrue(requests.jumpWeekMounted && requests.jumpWeekVisible)
            requests.dismissJumpWeek()
            assertFalse(requests.jumpWeekVisible)
            assertTrue(requests.jumpWeekMounted)
            requests.finishJumpWeek()
            assertFalse(requests.jumpWeekMounted)
            assertTrue(opened.isEmpty())
        }
    }

    @Test
    fun scheduleActionsUseCurrentSelectionAndAreDeliveredOnlyOnce() {
        startClosing()
        compose.runOnIdle { requests.quickSettings() }
        compose.runOnIdle {
            assertTrue(opened.isEmpty())
            scheduleId.intValue = 2
            menu.motion.phase = HomeAnchoredOverlayPhase.Idle
        }
        compose.runOnIdle {
            assertEquals(listOf("quick-2"), opened)
            screen.value = Screen.Config
            requests.scheduleManager()
        }
        compose.runOnIdle {
            assertEquals(listOf("quick-2"), opened)
            scheduleId.intValue = 3
            screen.value = Screen.Home
        }
        compose.runOnIdle { scheduleId.intValue = 4 }
        compose.runOnIdle { assertEquals(listOf("quick-2", "manager-3"), opened) }
    }
}
