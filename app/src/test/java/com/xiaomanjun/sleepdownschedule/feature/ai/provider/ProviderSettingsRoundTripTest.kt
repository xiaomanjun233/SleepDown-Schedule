package com.xiaomanjun.sleepdownschedule.feature.ai.provider

import android.app.Application
import android.content.Context
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiInputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.StructuredOutputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ProviderSettingsRoundTripTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("ai_import_settings", Context.MODE_PRIVATE)
    private val store = AiImportSettingsStore
    private val custom = AiProviderPresets.customProfile("custom:campus", "测试接口").let { preset ->
        preset.copy(
            baseUrl = "https://campus.example/v1",
            defaultModel = "course-model",
            availableModels = listOf("another-model", "course-model"),
            endpointStyle = AiEndpointStyle.RESPONSES,
            inputMode = AiInputMode.RESPONSES_FILE,
            structuredOutputMode = StructuredOutputMode.JSON_OBJECT,
            reasoningEffort = AiReasoningEffort.HIGH,
            supportsPdfDirect = true, supportsVision = true, supportsFileUpload = true,
            capabilities = preset.capabilities.copy(
                supportsResponses = true, supportsImageInput = true, supportsPdfFileInput = true,
                supportsFileUpload = true, supportsJsonMode = true, supportsJsonSchema = true
            )
        )
    }

    @Before fun clear() {
        prefs.edit().clear().commit()
    }

    @Test fun activeAndInactiveProfilesAndBackupUseTheSameSavedFields() {
        store.save(context, AiImportSettings(custom, ""))
        assertEquals(custom, store.load(context).profile)
        val backup = store.exportForBackup(context)
        store.save(context, AiImportSettings(AiProviderPresets.none, ""))
        assertEquals(custom, store.loadProvider(context, custom.id).profile)
        assertEquals(backup.providers.single { it.id == custom.id },
            store.exportForBackup(context).providers.single { it.id == custom.id })
        assertTrue(store.deleteCustomProvider(context, custom.id))
        assertFalse(prefs.all.keys.any { it.endsWith("_" + custom.id) })
        store.applyBackupPreferences(context, backup)
        assertEquals(custom, store.load(context).profile)
    }

    @Test fun legacyAliasesAndUnknownOptionsResolveTheSameWayAfterSwitchingProviders() {
        val preset = AiProviderPresets.deepSeek
        store.save(context, AiImportSettings(preset.copy(
            defaultModel = "  deepseek-v4-flash-vision-exp  ",
            availableModels = listOf("deepseek-v4-flash", "deepseek-v4-flash-vision-exp")
        ), ""))
        prefs.edit()
            .putString("input_mode", "future-option")
            .putString("input_mode_" + preset.id, "future-option")
            .commit()
        val first = store.load(context).profile
        assertEquals("deepseek-flash", first.defaultModel)
        assertEquals(preset.inputMode, first.inputMode)
        assertEquals(listOf("deepseek-flash"), first.availableModels)
        store.save(context, AiImportSettings(AiProviderPresets.none, ""))
        assertEquals(first, store.loadProvider(context, preset.id).profile)
    }

    @Test fun inactiveDraftKeepsTheOpaqueKeyUntilExplicitlyCleared() {
        val key = "encrypted_api_key_" + custom.id
        prefs.edit().putString(key, "opaque").commit()
        store.saveProvider(context, AiImportSettings(custom, ""))
        assertEquals("opaque", prefs.getString(key, null))
        assertEquals(AiProviderPresets.none.id, store.load(context).profile.id)
        store.save(context, AiImportSettings(custom, ""))
        assertEquals("opaque", prefs.getString(key, null))
        assertTrue(store.hasUnreadableApiKey(context, custom.id))
        store.clearApiKey(context, custom.id)
        assertFalse(prefs.contains(key))
        assertFalse(store.hasUnreadableApiKey(context, custom.id))
    }

    @Test fun migratingLegacyProviderDoesNotEraseOtherProviderIdsWithTheSameSuffix() {
        val id = "custom:campus_openai"
        prefs.edit()
            .putString("base_url_openai", "https://legacy.example/v1")
            .putString("encrypted_api_key_openai", "legacy")
            .putString("base_url_" + id, "https://campus.example/v1")
            .putString("encrypted_api_key_" + id, "other")
            .commit()
        store.selectableProfiles(context)
        assertEquals("other", prefs.getString("encrypted_api_key_" + id, null))
        assertEquals("https://campus.example/v1", prefs.getString("base_url_" + id, null))
        assertFalse(prefs.contains("base_url_openai"))
        assertEquals("legacy", prefs.getString("encrypted_api_key_" + store.MigratedOpenAiId, null))
    }
}
