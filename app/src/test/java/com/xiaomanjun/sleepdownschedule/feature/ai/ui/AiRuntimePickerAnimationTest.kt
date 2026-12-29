package com.xiaomanjun.sleepdownschedule.feature.ai.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiModelOption
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderProfile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderType
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiProviderModelCatalog
import com.xiaomanjun.sleepdownschedule.ui.overlay.AppOverlayHost
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownSettingsTheme
import org.junit.Assert.*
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
class AiRuntimePickerAnimationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun actualPopupRetainsItsSourceThroughExitAndReleasesItWhenPaused() {
        val context = RuntimeEnvironment.getApplication()
        val settings = AiImportSettings(AiProviderProfile("popup-animation-fixture", "动画测试",
            AiProviderType.OpenAIChatCompatible, "http://127.0.0.1", defaultModel = "model-A"))
        AiImportSettingsStore.save(context, settings)
        val state = AiRuntimePickerState(AiImportSettingsStore.loadProvider(context, settings.profile.id))
        val config = defaultConfig()
        val anchorAlignment = mutableStateOf<Alignment>(Alignment.BottomEnd)
        compose.setContent {
            MaterialTheme {
                SleepDownSettingsTheme(config) {
                    AppOverlayHost(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = anchorAlignment.value) {
                            AiRuntimePicker(state, config, null, embedded = true)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { state.open(); assertFalse(state.triggerTransferred) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(state.triggerTransferred) }
        val bottomAnchor = compose.onNodeWithText("model-A").fetchSemanticsNode().boundsInRoot
        assertTrue("A bottom anchor must expand upwards",
            compose.onNodeWithText(context.getString(R.string.ai_provider)).fetchSemanticsNode().boundsInRoot.top < bottomAnchor.top)
        compose.mainClock.autoAdvance = false
        compose.runOnIdle {
            state.commit(state.settings.copy(profile = state.settings.profile.copy(defaultModel = "a-longer-model-B")))
            state.dismiss()
            assertTrue(state.triggerTransferred)
            assertEquals("model-A", state.label)
        }
        compose.mainClock.advanceTimeBy(48)
        compose.runOnIdle { assertTrue(state.triggerTransferred); assertEquals("model-A", state.label) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("a-longer-model-B").assertIsDisplayed()
        val firstSession = state.popupSession
        compose.runOnIdle { assertFalse(state.triggerTransferred); anchorAlignment.value = Alignment.TopStart }
        compose.waitForIdle()
        val topAnchor = compose.onNodeWithText("a-longer-model-B").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { state.open(); assertEquals(firstSession + 1, state.popupSession) }
        compose.waitForIdle()
        assertTrue("A moved top anchor must expand below its new position",
            compose.onNodeWithText(context.getString(R.string.ai_provider)).fetchSemanticsNode().boundsInRoot.top >= topAnchor.top)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.runOnIdle { assertFalse(state.expanded); assertFalse(state.triggerTransferred) }
    }

    @Test fun wheelCanSwitchToUserAddedModelsOnCustomAndCatalogProviders() {
        val context = RuntimeEnvironment.getApplication()
        val catalog = listOf(AiModelOption("Live Pro", "mimo-live-pro", supportsImageInput = true, supportsResponses = true))
        AiProviderModelCatalog.save(context, AiProviderPresets.mimo, catalog)
        val settings = AiImportSettings(
            AiProviderPresets.mimo.copy(
                defaultModel = "mimo-live-pro",
                availableModels = listOf("my-custom-mimo-v2")
            )
        )
        AiImportSettingsStore.save(context, settings)
        val state = AiRuntimePickerState(AiImportSettingsStore.loadProvider(context, AiProviderPresets.mimo.id))
        val config = defaultConfig()
        compose.setContent {
            MaterialTheme {
                SleepDownSettingsTheme(config) {
                    AppOverlayHost(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                            AiRuntimePicker(state, config, null, embedded = true)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("mimo-live-pro").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.ai_model)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("my-custom-mimo-v2").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals("my-custom-mimo-v2", state.settings.profile.defaultModel)
        assertEquals("my-custom-mimo-v2", AiImportSettingsStore.load(context).profile.defaultModel)
    }

    @Test fun cascadingSubmenuPreservesPrimaryBoundsAndCollapsesCleanly() {
        val context = RuntimeEnvironment.getApplication()
        val catalog = listOf(
            AiModelOption("Live Pro", "mimo-live-pro", supportsImageInput = true, supportsResponses = true),
            AiModelOption("Live Flash", "mimo-live-flash", supportsImageInput = true, supportsResponses = true),
        )
        AiProviderModelCatalog.save(context, AiProviderPresets.mimo, catalog)
        val settings = AiImportSettings(
            AiProviderPresets.mimo.copy(
                defaultModel = "mimo-live-pro",
                availableModels = listOf("mimo-live-pro", "mimo-live-flash"),
            )
        )
        AiImportSettingsStore.save(context, settings)
        val state = AiRuntimePickerState(AiImportSettingsStore.loadProvider(context, AiProviderPresets.mimo.id))
        val config = defaultConfig()
        compose.setContent {
            MaterialTheme {
                SleepDownSettingsTheme(config) {
                    AppOverlayHost(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                            AiRuntimePicker(state, config, null, embedded = true)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val providerLabel = context.getString(R.string.ai_provider)
        val modelLabel = context.getString(R.string.ai_model)

        compose.onNodeWithText("mimo-live-pro").performClick()
        compose.waitForIdle()

        val initialProviderBounds = compose.onNodeWithText(providerLabel).fetchSemanticsNode().boundsInRoot
        val initialModelBounds = compose.onNodeWithText(modelLabel).fetchSemanticsNode().boundsInRoot

        // Expand provider submenu: header must stay horizontally aligned and same width (no width explosion or left-edge jump).
        compose.onNodeWithText(providerLabel).performClick()
        compose.waitForIdle()
        val expandedProviderBounds = compose.onNodeWithText(providerLabel).fetchSemanticsNode().boundsInRoot
        assertEquals(
            "Submenu header left must stay aligned with primary menu",
            initialProviderBounds.left,
            expandedProviderBounds.left,
            4f,
        )
        assertEquals(
            "Submenu header width must not explode",
            initialProviderBounds.width,
            expandedProviderBounds.width,
            4f,
        )

        // Collapse provider submenu via header click: primary menu rows must return to exact initial bounds (no stuck 2x zoom).
        compose.onNodeWithText(providerLabel).performClick()
        compose.waitForIdle()
        val restoredModelBounds = compose.onNodeWithText(modelLabel).fetchSemanticsNode().boundsInRoot
        assertEquals(initialModelBounds.left, restoredModelBounds.left, 4f)
        assertEquals(initialModelBounds.width, restoredModelBounds.width, 4f)
        assertEquals(initialModelBounds.height, restoredModelBounds.height, 4f)

        // Expand model submenu and verify tapping outside collapses submenu first without dismissing the whole popup.
        compose.onNodeWithText(modelLabel).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("mimo-live-flash").assertIsDisplayed()
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(8f, 8f)) }
        compose.waitForIdle()
        assertTrue("First outside tap should collapse secondary submenu, keeping primary popup open", state.expanded)
        compose.onNodeWithText(providerLabel).assertIsDisplayed()
        compose.onNodeWithText("mimo-live-flash").assertDoesNotExist()
    }
}
