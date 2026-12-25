package com.xiaomanjun.sleepdownschedule.feature.ai.provider

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiModelOption
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
class AiProviderModelCatalogTest {
    @Test fun officialEndpointsCannotRedirectProviderKeysToACustomSite() {
        assertEquals("https://api.deepseek.com/models", AiProviderModelCatalog.endpoint(AiProviderPresets.deepSeek))
        assertEquals("https://api.xiaomimimo.com/v1/models", AiProviderModelCatalog.endpoint(AiProviderPresets.mimo))
        assertNull(AiProviderModelCatalog.endpoint(AiProviderPresets.deepSeek.copy(baseUrl = "https://example.test/v1")))
        assertNull(AiProviderModelCatalog.endpoint(AiProviderPresets.custom))
        assertNull(AiProviderModelCatalog.endpoint(AiProviderPresets.chatGpt))
    }

    @Test fun serverOrderAndModalitiesDriveTheDeepSeekPicker() {
        val catalog = parseOfficialAiModels("""{"data":[
            {"id":"future-vision","name":"Next","input_modalities":["text","image"],"output_modalities":["text"]},
            {"id":"future-text","input_modalities":["text"],"output_modalities":["text"]},
            {"id":"speech","input_modalities":["audio"],"output_modalities":["audio"]},
            {"id":"future-text"}
        ]}""", AiProviderPresets.deepSeek)
        assertEquals(listOf("future-vision", "future-text"), catalog.map { it.model })
        assertTrue(catalog[0].supportsImageInput)
        assertFalse(catalog[1].supportsImageInput)
        val profile = AiProviderPresets.deepSeek.copy(defaultModel = "future-vision").withModelCatalog(catalog)
        assertEquals(catalog, AiProviderPresets.modelOptions(profile))
        assertFalse(AiProviderPresets.modelOptions(profile).any { it.model == "deepseek-flash" })
    }

    @Test fun mimoAudioOnlyEntriesDoNotEnterTheCourseAssistantPicker() {
        val catalog = parseOfficialAiModels("""{"data":[
            {"id":"mimo-v2.6-pro"},{"id":"mimo-v2.5-tts"},{"id":"mimo-v2.5-tts-voiceclone"},
            {"id":"mimo-v2.5-asr"},{"id":"mimo-v2.6-flash"}
        ]}""", AiProviderPresets.mimo)
        assertEquals(listOf("mimo-v2.6-pro", "mimo-v2.6-flash"), catalog.map { it.model })
        assertTrue(catalog.all { it.supportsImageInput && it.supportsResponses })
    }

    @Test fun refreshKeepsTheCurrentCustomChoiceAndSelectsItsActualRow() {
        val fetched = listOf(AiModelOption("Live model", "server-model"))
        val profile = AiProviderPresets.deepSeek.copy(defaultModel = "my-model").withModelCatalog(fetched)
        val options = AiProviderPresets.modelOptions(profile)
        assertEquals(listOf("server-model", "my-model"), options.map { it.model })
        assertEquals(1, aiModelSelectionIndex(options, "my-model"))
        assertEquals(1, aiModelSelectionIndex(options, " MY-MODEL "))
        assertEquals(options.size, aiModelSelectionIndex(options, ""))
        assertEquals("my-model", profile.defaultModel)
    }

    @Test fun cacheStoresMetadataWithoutChangingSelectedProviderOrBackupShape() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val profile = AiProviderPresets.deepSeek
        val selectedBefore = AiImportSettingsStore.load(context).profile.id
        val catalog = listOf(AiModelOption("New", "new-model", supportsImageInput = true))
        AiProviderModelCatalog.save(context, profile, catalog)
        assertEquals(catalog, AiProviderModelCatalog.cached(context, profile))
        assertEquals(selectedBefore, AiImportSettingsStore.load(context).profile.id)
        assertTrue(AiProviderModelCatalog.cached(context, profile.copy(baseUrl = "https://example.test")).isEmpty())
        val encoded = Json.encodeToString(profile.withModelCatalog(catalog))
        assertFalse(encoded.contains("modelCatalog"))
    }

    @Test fun emptyOrInvalidDiscoveryCannotReplaceTheLastUsableList() {
        assertThrows(IllegalArgumentException::class.java) { parseOfficialAiModels("""{"data":[]}""", AiProviderPresets.mimo) }
        assertThrows(IllegalStateException::class.java) { parseOfficialAiModels("""{"unexpected":[]}""", AiProviderPresets.mimo) }
    }

    @Test fun switchingModelsInWheelPreservesUserAddedCustomModelsWithOfficialCatalog() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val catalog = listOf(
            AiModelOption("Live 1", "mimo-live-1", supportsImageInput = true, supportsResponses = true),
            AiModelOption("Live 2", "mimo-live-2", supportsImageInput = true, supportsResponses = true)
        )
        AiProviderModelCatalog.save(context, AiProviderPresets.mimo, catalog)
        val initial = AiImportSettings(
            AiProviderPresets.mimo.copy(
                defaultModel = "my-custom-mimo",
                availableModels = listOf("my-custom-mimo", "second-custom-mimo")
            )
        )
        AiImportSettingsStore.save(context, initial)

        // Switching to a catalog model must still preserve user-added custom models in availableModels & picker.
        val switchedToCatalog = initial.copy(
            profile = initial.profile.copy(defaultModel = "mimo-live-1")
        )
        AiImportSettingsStore.save(context, switchedToCatalog)
        val reloaded = AiImportSettingsStore.loadProvider(context, AiProviderPresets.mimo.id)
        val optionsAfterSwitch = AiProviderPresets.modelOptions(reloaded.profile).map { it.model }
        assertTrue(optionsAfterSwitch.contains("mimo-live-1"))
        assertTrue(optionsAfterSwitch.contains("my-custom-mimo"))
        assertTrue(optionsAfterSwitch.contains("second-custom-mimo"))

        // Switching back to a user-added model updates defaultModel and keeps the other custom model.
        val switchedBack = reloaded.copy(
            profile = reloaded.profile.copy(defaultModel = "second-custom-mimo")
        )
        AiImportSettingsStore.save(context, switchedBack)
        val reloadedAgain = AiImportSettingsStore.loadProvider(context, AiProviderPresets.mimo.id)
        assertEquals("second-custom-mimo", reloadedAgain.profile.defaultModel)
        assertTrue(AiProviderPresets.modelOptions(reloadedAgain.profile).any { it.model == "my-custom-mimo" })
    }
}
