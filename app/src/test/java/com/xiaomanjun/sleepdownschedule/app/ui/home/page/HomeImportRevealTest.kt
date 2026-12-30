package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import android.app.Application
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuState
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.feature.home.HomeImportHandoffState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredMorphState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HomeImportRevealTest {
    @get:Rule val compose = createComposeRule()
    private val source = AppState(config = defaultConfig(1), loaded = true)
    private val target = AppState(
        config = defaultConfig(2), loaded = true,
        schedules = listOf(ScheduleProfileEntity(2, "课表", true)), allConfigs = listOf(defaultConfig(2))
    )
    private val schedules = mutableStateOf(source)
    private val rendered = mutableStateOf(source)
    private val handoff = HomeImportHandoffState()
    private val menu = HomeMenuState(HomeAnchoredMorphState())
    private val dialogs = HomeDialogState()
    private val opened = mutableListOf<Int>()
    private var resets = 0
    private lateinit var alpha: State<Float>

    @Test fun previewAndMenuFinishBeforeHomeSwitchesAndSetupWaitsForTheLiveFrame() {
        handoff.beginSubmission(source, emptyList(), 0)
        handoff.onPreviewMountedChanged(true)
        menu.motion.phase = HomeAnchoredOverlayPhase.Closing
        compose.setContent {
            alpha = rememberImportHomeReveal(2, handoff, dialogs, menu, schedules, rendered,
                returnToWeek = { resets++ }, onRevealed = { opened.add(it) })
        }
        compose.runOnIdle {
            assertSame(source, handoff.sourceState)
            assertEquals(1f, alpha.value)
            handoff.onPreviewMountedChanged(false)
        }
        compose.runOnIdle {
            assertEquals(0, resets)
            assertSame(source, handoff.sourceState)
            menu.motion.phase = HomeAnchoredOverlayPhase.Idle
        }
        compose.runOnIdle {
            assertEquals(1, resets)
            assertNull(handoff.sourceState)
            assertEquals(0f, alpha.value)
            rendered.value = target
        }
        compose.runOnIdle {
            assertTrue(handoff.submitting)
            assertTrue(opened.isEmpty())
            schedules.value = target
        }
        compose.runOnIdle {
            assertEquals(1f, alpha.value)
            assertFalse(handoff.submitting)
            assertEquals(listOf(2), opened)
            assertEquals(1, resets)
        }
    }
}
