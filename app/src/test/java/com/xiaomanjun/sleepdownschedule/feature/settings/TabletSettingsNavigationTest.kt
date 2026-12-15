package com.xiaomanjun.sleepdownschedule.feature.settings

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleDataOwner
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TabletSettingsNavigationTest.TestApp::class,
    qualifiers = "w1200dp-h840dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TabletSettingsNavigationTest {
    class TestApp : Application(), ScheduleDataOwner {
        override val database by lazy {
            Room.inMemoryDatabaseBuilder(this, AppDatabase::class.java).allowMainThreadQueries().build()
        }
        override val repository by lazy { ScheduleRepository(database) }
    }

    @get:Rule val compose = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as TestApp

    @After fun close() = app.database.close()

    @Test fun editCancelDiscardAndSaveUseTheCurrentRequestAndOnlySaveWritesToRoom() {
        val repository = app.repository
        val initial = runBlocking {
            repository.ensureDefaults()
            repository.scheduleSnapshot(1)
        }
        fun savedFlag() = runBlocking { repository.scheduleSnapshot(1).config.hideEmptyWeekends }
        val original = initial.config.hideEmptyWeekends
        val destinations = mutableListOf<String>()
        var exit: TabletSettingsExitState? = null
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalVisualEffects provides
                    VisualEffectsState(effectiveMode = VisualEffectMode.ColorOsGlow)) {
                    SettingsScreen(
                        active = true, onExitStateChange = { exit = it },
                        state = initial, backdrop = null, onPageChange = {},
                        onSave = { _, _ -> }, onSaveAdjustments = { _, _, _ -> },
                        onUpdateConfig = {}, onUpdateHomeChromeBlurScale = {}, onPreviewLiveUpdate = {}
                    )
                }
            }
        }
        fun click(text: String) = compose.onNodeWithText(text).performClick()
        fun request(destination: String) = compose.runOnIdle {
            requireNotNull(exit).request { destinations += destination }
        }
        click("当前课表设置")
        click("隐藏空周末")
        request("week")
        request("back")
        click("继续编辑")
        compose.runOnIdle {
            assertTrue(requireNotNull(exit).interceptsBack)
            assertTrue(destinations.isEmpty())
        }
        request("day")
        click("不保存")
        compose.runOnIdle {
            assertFalse(requireNotNull(exit).interceptsBack)
            assertEquals(listOf("day"), destinations)
        }
        assertEquals(original, savedFlag())
        click("隐藏空周末")
        request("week")
        request("back")
        click("保存并退出")
        compose.waitUntil(5_000) { destinations.size == 2 }
        compose.runOnIdle { assertEquals(listOf("day", "week"), destinations) }
        assertEquals(!original, savedFlag())
    }
}
