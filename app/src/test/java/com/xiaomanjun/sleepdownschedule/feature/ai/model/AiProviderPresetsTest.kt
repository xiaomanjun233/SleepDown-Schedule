package com.xiaomanjun.sleepdownschedule.feature.ai.model

import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.customProviderDraftHasContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderPresetsTest {
    @Test
    fun chatGptOnlyOffersAccountDiscoveredModelsAndNoUnverifiedReasoningLevels() {
        val preset = AiProviderPresets.chatGpt
        assertTrue(AiProviderPresets.modelOptions(preset).isEmpty())
        assertTrue(AiProviderPresets.modelOptions(preset.id).isEmpty())
        assertTrue(AiProviderPresets.reasoningEfforts(preset).isEmpty())
        assertEquals(AiAuthType.ChatGptOAuth, preset.authType)
        // ChatGPT file upload was enabled by the existing account upload transport.
        assertTrue(preset.supportsFileUpload)
        assertFalse(preset.supportsPdfDirect)
        val discovered = preset.copy(availableModels = listOf("account-model"))
        assertEquals(listOf("account-model"), AiProviderPresets.modelOptions(discovered).map { it.model })
    }

    @Test
    fun openAiDefaultsToCurrentStableAliasAndKeepsPreviousModels() {
        val models = AiProviderPresets.modelOptions(AiProviderPresets.openAI.id).map { it.model }

        assertEquals("gpt-5.6", AiProviderPresets.openAI.defaultModel)
        assertEquals("gpt-5.6", models.first())
        assertTrue("gpt-5.6-sol" in models)
        assertTrue("gpt-5.5" in models)
        assertTrue("gpt-5.4" in models)
        assertTrue("gpt-5.3-codex" in models)
    }

    @Test
    fun dynamicCustomProviderKeepsItsStableIdentity() {
        val id = "custom:profile-id"
        val profile = AiProviderPresets.byId(id)

        assertTrue(AiProviderPresets.isCustomId(id))
        assertEquals(id, profile.id)
        assertEquals(AiProviderType.OpenAIChatCompatible, profile.providerType)
    }

    @Test
    fun managedDailyFreeProviderHasNoBundledEndpointOrModel() {
        val profile = AiProviderPresets.dailyFree
        val models = AiProviderPresets.modelOptions(profile)

        assertEquals("每日免费 AI", profile.displayName)
        assertEquals("", profile.baseUrl)
        assertEquals("", profile.defaultModel)
        assertEquals(AiEndpointStyle.RESPONSES, profile.endpointStyle)
        assertEquals(AiAuthType.ApiKeyBearer, profile.authType)
        assertEquals(emptyList<String>(), models.map(AiModelOption::model))
        assertTrue(AiProviderPresets.shouldUseResponses(profile))
        assertTrue(AiProviderPresets.supportsImageInput(profile))
    }

    @Test
    fun managedCredentialIsNotBundledInThePreset() {
        assertTrue(AiProviderPresets.dailyFree.baseUrl.isBlank())
        assertTrue(AiProviderPresets.dailyFree.defaultModel.isBlank())
    }

    @Test
    fun blankCustomProviderDraftDoesNotCountAsContent() {
        assertTrue(!customProviderDraftHasContent("", " ", "", ""))
        assertTrue(customProviderDraftHasContent("武科大接口", "", "", ""))
        assertTrue(customProviderDraftHasContent("", "https://example.com/v1", "", ""))
    }

    @Test
    fun newCustomProviderStartsAsUnnamedTransientDraft() {
        val draft = AiImportSettingsStore.createCustomProvider()

        assertTrue(AiProviderPresets.isCustomId(draft.id))
        assertTrue(draft.displayName.isBlank())
    }

    @Test
    fun imageInputFollowsTheSelectedModelInsteadOfOnlyTheProvider() {
        val qwenText = AiProviderPresets.dashScope.copy(defaultModel = "qwen-plus")
        val qwenVision = AiProviderPresets.dashScope.copy(defaultModel = "qwen-vl-max")
        val deepSeekText = AiProviderPresets.deepSeek.copy(defaultModel = "deepseek-v4-pro")

        assertTrue(!AiProviderPresets.supportsImageInput(qwenText))
        assertTrue(AiProviderPresets.supportsImageInput(qwenVision))
        assertTrue(!AiProviderPresets.supportsImageInput(deepSeekText))
    }

    @Test
    fun customModelKeepsItsExplicitImageCapabilitySwitch() {
        val custom = AiProviderPresets.customProfile("custom:test").copy(
            defaultModel = "gpt-5.3-codex",
            supportsVision = true,
            endpointStyle = AiEndpointStyle.RESPONSES
        )

        assertTrue(AiProviderPresets.supportsImageInput(custom))
        assertTrue(!AiProviderPresets.supportsImageInput(custom.copy(supportsVision = false)))
    }

    @Test
    fun responsesSupportFollowsConcreteProviderModel() {
        assertTrue(AiProviderPresets.supportsResponses(AiProviderPresets.deepSeek))
        assertTrue(
            AiProviderPresets.supportsResponses(
                AiProviderPresets.deepSeek.copy(defaultModel = "deepseek-v4-pro")
            )
        )
        assertTrue(AiProviderPresets.supportsResponses(AiProviderPresets.mimo))
    }

    @Test
    fun retiredFlashAliasesUseCurrentMultimodalModelWithoutChangingOtherSettings() {
        val vision = AiProviderPresets.deepSeek.copy(defaultModel = "deepseek-v4-flash-vision-exp")

        assertEquals(AiEndpointStyle.RESPONSES, AiProviderPresets.deepSeek.endpointStyle)
        assertTrue(AiProviderPresets.supportsResponses(vision))
        assertTrue(AiProviderPresets.supportsImageInput(vision))
        assertTrue(AiProviderPresets.supportsImageInput(AiProviderPresets.deepSeek))
        val old = vision.copy(availableModels = listOf("deepseek-v4-flash", "deepseek-v4-flash-vision-exp", "custom-model"))
        val current = AiProviderPresets.normalizeDeepSeekProfile(old)
        assertEquals("deepseek-flash", current.defaultModel)
        assertEquals(listOf("deepseek-flash", "custom-model"), current.availableModels)
        assertEquals(old.reasoningEffort, current.reasoningEffort)
        assertEquals(listOf("deepseek-flash", "deepseek-v4-pro", "custom-model"), AiProviderPresets.modelOptions(current).map { it.model })
        val customEndpoint = old.copy(baseUrl = "https://example.com/v1")
        assertEquals(customEndpoint, AiProviderPresets.normalizeDeepSeekProfile(customEndpoint))
    }
}
