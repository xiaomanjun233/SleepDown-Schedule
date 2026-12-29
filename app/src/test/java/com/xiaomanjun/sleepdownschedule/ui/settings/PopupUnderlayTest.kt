package com.xiaomanjun.sleepdownschedule.ui.settings

import android.app.Application
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.rememberCouiBackdropAdapter
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.backdrop.rememberGlassWindowBackdrop
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h891dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PopupUnderlayTest {
    @get:Rule val compose = createComposeRule()

    @Test fun glowDropdownReleasesItsUnderlayAfterDismissal() = checkPopup(VisualEffectMode.Glow)
    @Test fun glassDropdownReleasesItsUnderlayAfterDismissal() = checkPopup(VisualEffectMode.LiquidGlass, couiMaterialEnabled = false)

    @Test fun glowPopupKeepsMaterialInPowerSaveAndUsesTheOriginalSelectionCallback() {
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        Settings.Global.putInt(resolver, "low_power", 1)
        Settings.System.putInt(resolver, "super_powersave_mode_state", 1)
        Settings.System.putInt(resolver, "system_material_blur_enable", 0)
        checkPopup(VisualEffectMode.Glow, selectSecond = true)
    }

    private fun checkPopup(
        mode: VisualEffectMode,
        selectSecond: Boolean = false,
        couiMaterialEnabled: Boolean = true,
    ) {
        val show = mutableStateOf(false)
        val selections = mutableListOf<Int>()
        var retained = 0
        var samples = 0
        var finished = false
        val config = defaultConfig()
        compose.setContent {
            val parent = rememberCouiBackdropAdapter(
                source = mode,
                retain = { retained++ },
                release = { retained-- },
            ) { canvas, target ->
                if (target.isAttached && target.size.width > 0) samples++
                canvas.drawRect(Color.Cyan)
            }
            val scene = rememberGlassWindowBackdrop(parent)
            MaterialTheme {
                CompositionLocalProvider(
                    LocalVisualEffects provides VisualEffectsState(effectiveMode = mode),
                    LocalCouiMaterialEnabled provides couiMaterialEnabled,
                    LocalSettingsPopupBackdrop provides scene,
                ) {
                    SleepDownPopupHost(parent = parent) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Box {
                                Text("Anchor")
                                SettingsDropdownPopup(
                                    listOf("First", "Second"), 0, show.value, scene, config, 318.dp,
                                    onDismiss = { show.value = false },
                                    onDismissFinished = { finished = true },
                                    onSelected = { selections.add(it) },
                                    collapseContent = { Text("Anchor") },
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val idle = retained
        compose.runOnIdle { show.value = true }
        compose.waitForIdle()
        compose.onNodeWithText("Second").assertExists()
        compose.onRoot().captureToImage()
        assertTrue("The visible shell must sample its parent", samples > 0)
        assertEquals(idle + 1, retained)
        compose.mainClock.autoAdvance = false
        if (selectSecond) compose.onNodeWithText("Second").performClick()
        else compose.runOnIdle { show.value = false }
        compose.mainClock.advanceTimeBy(32L)
        compose.runOnIdle { assertEquals(idle + 1, retained) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.runOnIdle {
            assertTrue(finished)
            assertEquals(idle, retained)
            assertEquals(if (selectSecond) listOf(1) else emptyList<Int>(), selections)
        }
    }
}
