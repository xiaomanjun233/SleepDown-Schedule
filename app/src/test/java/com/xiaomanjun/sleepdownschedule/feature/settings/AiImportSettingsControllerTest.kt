package com.xiaomanjun.sleepdownschedule.feature.settings

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownSettingsTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h1200dp-420dpi", application = Application::class)
class AiImportSettingsControllerTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var context: Application
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val custom = AiProviderPresets.custom.copy(
            id = "${AiProviderPresets.custom.id}:test-1",
            displayName = "测试自定义接口",
            baseUrl = "https://example.com/v1",
            defaultModel = "gpt-4o",
            endpointStyle = AiEndpointStyle.CHAT_COMPLETIONS,
            reasoningEffort = AiReasoningEffort.MEDIUM,
        )
        AiImportSettingsStore.save(context, AiImportSettings(custom, ""))
    }

    @After
    fun tearDown() {
        scope.cancel()
        AiImportSettingsStore.save(context, AiImportSettings(AiProviderPresets.none, ""))
    }

    @Test
    fun connectionTestShowsTestingOnlyWhileRunningAndReportsSuccessAndFailure() {
        val responses = ArrayDeque<CompletableDeferred<Result<String>>>()
        val controller = AiImportSettingsController(context, scope) {
            responses.removeFirst().await()
        }
        controller.draft.apiKeyInput = "sk-initial"

        val first = CompletableDeferred<Result<String>>()
        responses += first
        controller.testConnection()

        var ui = controller.connectionTestUiState()
        assertTrue(ui.testing)
        assertEquals("正在测试连接…", ui.subtitle)

        first.complete(Result.success("连接测试成功\nOK"))
        ui = controller.connectionTestUiState()
        assertFalse(ui.testing)
        assertEquals("连接测试成功\nOK", ui.subtitle)

        val second = CompletableDeferred<Result<String>>()
        responses += second
        controller.testConnection()

        ui = controller.connectionTestUiState()
        assertTrue(ui.testing)
        assertEquals("正在测试连接…", ui.subtitle)

        second.complete(Result.failure(IllegalStateException("HTTP 401")))
        ui = controller.connectionTestUiState()
        assertFalse(ui.testing)
        assertEquals("HTTP 401", ui.subtitle)
    }

    @Test
    fun lateResponseAfterEditingUrlModelOrApiKeyDoesNotKeepTestingSubtitleOrWriteStaleResult() {
        val edits = listOf<(AiProviderDraft) -> Unit>(
            { it.baseUrl = "https://edited.example.com/v1" },
            { it.model = "gpt-4.1" },
            { it.apiKeyInput = "sk-edited" },
        )

        edits.forEach { applyEdit ->
            val pending = CompletableDeferred<Result<String>>()
            val controller = AiImportSettingsController(context, scope) { pending.await() }
            controller.draft.apiKeyInput = "sk-initial"

            controller.testConnection()
            assertTrue(controller.connectionTestUiState().testing)
            assertEquals("正在测试连接…", controller.connectionTestUiState().subtitle)

            applyEdit(controller.draft)
            val duringEdit = controller.connectionTestUiState()
            assertFalse("Editing config should immediately allow re-testing", duringEdit.testing)
            assertNull("Editing config should hide the in-flight status of the old config", duringEdit.subtitle)

            pending.complete(Result.success("连接测试成功\nOLD"))
            val afterLateResult = controller.connectionTestUiState()
            assertFalse(afterLateResult.testing)
            assertNull("Late result from previous config must not appear after edit", afterLateResult.subtitle)
        }
    }

    @Test
    fun togglingResponsesApiOrReasoningInvalidatesInFlightAndCompletedResults() {
        val responses = ArrayDeque<CompletableDeferred<Result<String>>>()
        val controller = AiImportSettingsController(context, scope) {
            responses.removeFirst().await()
        }
        controller.draft.apiKeyInput = "sk-initial"

        // Toggle Responses API while request A is in flight.
        val requestA = CompletableDeferred<Result<String>>()
        responses += requestA
        controller.testConnection()
        assertTrue(controller.connectionTestUiState().testing)

        controller.draft.responsesEnabled = true
        assertFalse(controller.connectionTestUiState().testing)
        assertNull(controller.connectionTestUiState().subtitle)

        requestA.complete(Result.success("连接测试成功\nCHAT"))
        assertNull("Chat Completions result must not appear under Responses API mode", controller.connectionTestUiState().subtitle)

        // Complete request B under Responses API, then switch mode/reasoning after completion.
        val requestB = CompletableDeferred<Result<String>>()
        responses += requestB
        controller.testConnection()
        assertTrue(controller.connectionTestUiState().testing)
        requestB.complete(Result.success("连接测试成功\nRESPONSES"))
        assertEquals("连接测试成功\nRESPONSES", controller.connectionTestUiState().subtitle)

        controller.draft.reasoningEffort = AiReasoningEffort.HIGH
        assertNull(controller.connectionTestUiState().subtitle)

        controller.draft.reasoningEffort = AiReasoningEffort.MEDIUM
        controller.draft.responsesEnabled = false
        assertNull(controller.connectionTestUiState().subtitle)
    }

    @Test
    fun switchingProviderOrReloadingDiscardsInFlightConnectionTest() {
        val pending = CompletableDeferred<Result<String>>()
        val controller = AiImportSettingsController(context, scope) { pending.await() }
        val initialProviderId = controller.draft.selectedProviderId

        controller.testConnection()
        assertTrue(controller.connectionTestUiState().testing)

        controller.selectProvider(AiProviderPresets.deepSeek.id)
        assertFalse(controller.connectionTestUiState().testing)
        assertNull(controller.connectionTestUiState().subtitle)

        // Switching back creates a new draft; the superseded request still must not affect it.
        controller.selectProvider(initialProviderId)
        pending.complete(Result.success("连接测试成功\nSTALE"))
        assertFalse(controller.connectionTestUiState().testing)
        assertNull(controller.connectionTestUiState().subtitle)
    }

    @Test
    fun retestingAfterEditKeepsSecondRequestActiveUntilItsOwnCompletion() {
        val first = CompletableDeferred<Result<String>>()
        val second = CompletableDeferred<Result<String>>()
        val responses = ArrayDeque(listOf(first, second))
        val controller = AiImportSettingsController(context, scope) {
            responses.removeFirst().await()
        }
        controller.draft.apiKeyInput = "sk-initial"

        controller.testConnection()
        assertTrue(controller.connectionTestUiState().testing)

        controller.draft.baseUrl = "https://second.example.com/v1"
        assertFalse(controller.connectionTestUiState().testing)

        controller.testConnection()
        assertTrue(controller.connectionTestUiState().testing)
        assertEquals("正在测试连接…", controller.connectionTestUiState().subtitle)

        // First (stale) test finishes while second test is still in flight.
        first.complete(Result.failure(IllegalStateException("旧请求失败")))
        assertTrue(
            "Finishing a superseded test must not clear the newer test's loading state",
            controller.connectionTestUiState().testing
        )
        assertEquals("正在测试连接…", controller.connectionTestUiState().subtitle)

        second.complete(Result.success("连接测试成功\nSECOND"))
        assertFalse(controller.connectionTestUiState().testing)
        assertEquals("连接测试成功\nSECOND", controller.connectionTestUiState().subtitle)
    }

    @Test
    fun clickingTestImmediatelyAfterEditingUrlBeforeRecompositionUsesNewUrlInUi() {
        val requestedUrls = mutableListOf<String>()
        val controller = AiImportSettingsController(context, scope) { settings ->
            requestedUrls += settings.profile.baseUrl
            Result.success("连接测试成功\n${settings.profile.baseUrl}")
        }
        controller.draft.apiKeyInput = "sk-initial"

        mountTestingSection(controller)

        val editedUrl = "https://edited-before-recompose.example.com/v1"
        val testButton = compose.onNode(hasText("测试") and hasClickAction())
        // Mutate baseUrl and invoke the button click semantics in the same UI callback before
        // recomposition so any stale profile captured in onClick would be exposed.
        compose.runOnUiThread {
            val clickAction = testButton.fetchSemanticsNode().config[SemanticsActions.OnClick].action
            controller.draft.baseUrl = editedUrl
            checkNotNull(clickAction).invoke()
        }
        compose.waitForIdle()

        assertEquals(listOf(editedUrl), requestedUrls)
        compose.onNodeWithText("连接测试成功\n$editedUrl").assertIsDisplayed()
        compose.onNodeWithText("连接测试成功\nhttps://example.com/v1").assertDoesNotExist()
        // Clear in-memory key before DisposableEffect persistForExit runs without AndroidKeyStore.
        compose.runOnIdle { controller.draft.apiKeyInput = "" }
    }

    @Test
    fun clickingTestAfterEditingUrlAndRecompositionUsesNewUrlInUi() {
        val requestedUrls = mutableListOf<String>()
        val controller = AiImportSettingsController(context, scope) { settings ->
            requestedUrls += settings.profile.baseUrl
            Result.success("连接测试成功\n${settings.profile.baseUrl}")
        }
        controller.draft.apiKeyInput = "sk-initial"

        mountTestingSection(controller)

        val editedUrl = "https://recomposed.example.com/v1"
        compose.runOnIdle {
            controller.draft.baseUrl = editedUrl
        }
        compose.waitForIdle()
        compose.onNode(hasText("测试") and hasClickAction()).performClick()
        compose.waitForIdle()

        assertEquals(listOf(editedUrl), requestedUrls)
        compose.onNodeWithText("连接测试成功\n$editedUrl").assertIsDisplayed()
        compose.runOnIdle { controller.draft.apiKeyInput = "" }
    }

    private fun mountTestingSection(controller: AiImportSettingsController) {
        val config = defaultConfig().copy(darkMode = false, followSystemDarkMode = false)
        compose.setContent {
            CompositionLocalProvider(LocalVisualEffects provides VisualEffectsState(effectiveMode = VisualEffectMode.Glow)) {
                SleepDownSettingsTheme(config) {
                    AiImportSettingsSection(
                        state = AppState(config = config),
                        backdrop = null,
                        controller = controller,
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("连接测试"))
        compose.waitForIdle()
        compose.onNode(hasText("测试") and hasClickAction()).assertIsDisplayed()
    }
}
