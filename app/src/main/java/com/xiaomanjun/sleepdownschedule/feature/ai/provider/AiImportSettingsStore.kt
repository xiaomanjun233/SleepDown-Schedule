package com.xiaomanjun.sleepdownschedule.feature.ai.provider

import android.content.Context
import androidx.core.content.edit
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptAuthManager
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.resolveChatGptModelProfile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiCustomProviderEntry
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderProfile
import com.xiaomanjun.sleepdownschedule.model.backup.BackupAiImportPreferences
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object AiImportSettingsStore {
    private const val PrefName = "ai_import_settings"
    private const val KeyProviderId = "provider_id"
    private const val KeyEncryptedApiKey = "encrypted_api_key"
    private const val KeyCustomProviders = "custom_provider_profiles_v1"
    private const val KeyManagedFreeOfferDecision = "managed_free_offer_decision_v1"
    private const val KeyAutoUploadEduAdapter = "auto_upload_edu_adapter_v1"
    private const val ManagedFreeOfferEnabled = "enabled"
    private const val ManagedFreeOfferDeclined = "declined"
    internal const val AutoUploadDisabledFreeAiMessage =
        "已关闭「在 AI 导入课表后自动上传适配器」，不能使用我们的每日免费 AI 额度。请在 AI 设置中重新开启该开关，或改用自己的 API Key。"
    private val settingsJson = Json { ignoreUnknownKeys = true }
    private val changeVersion = MutableStateFlow(0L)
    val changes = changeVersion.asStateFlow()
    private fun apiKeyKey(providerId: String): String = "${KeyEncryptedApiKey}_${providerId}"
    private fun notifyChanged() {
        changeVersion.value = changeVersion.value + 1L
    }

    internal const val MigratedOpenAiId = "custom:legacy-openai"

    /** Move the retired entry once, including opaque ciphertext, without decrypting or dropping it. */
    @Synchronized
    private fun migrateLegacyOpenAi(prefs: android.content.SharedPreferences) {
        val oldId = "openai"
        val active = prefs.getString(KeyProviderId, null) == oldId
        if (!active && !AiProfilePreferences.contains(prefs, oldId) && !prefs.contains(apiKeyKey(oldId))) return
        val legacy = AiProfilePreferences.read(prefs, AiProviderPresets.openAI, useGlobalKeys = active)
        val migrated = legacy.copy(id = MigratedOpenAiId, displayName = "已迁移的自定义接口")
        val encryptedKey = prefs.getString(apiKeyKey(oldId), null)
            ?: if (active) prefs.getString(KeyEncryptedApiKey, null) else null
        val editor = prefs.edit()
        AiProfilePreferences.write(editor, migrated, useGlobalKeys = false)
        writeCustomProviderEntry(prefs, editor, migrated)
        if (encryptedKey != null) editor.putString(apiKeyKey(MigratedOpenAiId), encryptedKey)
        if (active) {
            editor.putString(KeyProviderId, MigratedOpenAiId)
            AiProfilePreferences.write(editor, migrated, useGlobalKeys = true)
            editor.remove(KeyEncryptedApiKey)
        }
        removeProviderSettings(editor, oldId)
        check(editor.commit()) { "无法迁移旧版 AI 接口设置" }
    }

    fun notifyRemoteConfigChanged() = notifyChanged()
    internal fun notifyModelCatalogChanged() = notifyChanged()

    private fun managedFreeSettings(context: Context, prefs: android.content.SharedPreferences): AiImportSettings {
        val effort = AiProfilePreferences.managedReasoning(prefs, AiProviderPresets.dailyFree)
        return ManagedAiRemoteConfig.managedFreeSettings(context, effort)
    }

    fun hasUserConfiguredApiKey(context: Context): Boolean {
        val profiles = (AiProviderPresets.all + selectableProfiles(context))
            .distinctBy(AiProviderProfile::id)
            .filterNot { it.id == AiProviderPresets.none.id || AiProviderPresets.isManagedFreeId(it.id) }
        return profiles.any { profile -> loadProvider(context, profile.id).apiKey.isNotBlank() }
    }

    private fun AiImportSettings.isReadyForUse(): Boolean =
        profile.id != AiProviderPresets.none.id &&
            apiKey.isNotBlank() &&
            profile.baseUrl.isNotBlank() &&
            profile.defaultModel.isNotBlank()

    /**
     * Resolves the configuration an AI entry point can actually use.
     *
     * The settings page keeps keys scoped to each provider, so the selected provider can be
     * "关闭" (or an incomplete draft) while a valid bound provider still exists. Entry points
     * must not interpret that state as "no key". If no user provider is usable, the remotely
     * managed daily-free provider is a valid fallback whenever its signed configuration is ready.
     */
    fun resolveAvailableSettings(context: Context): AiImportSettings? {
        val selected = load(context)
        // Account sign-in, expiry and quota errors belong to the selected ChatGPT provider.
        // Never conceal them by using a separately billed API key or the daily-free service.
        if (AiProviderPresets.isChatGptId(selected.profile.id)) return selected
        selected.takeIf { it.isReadyForUse() }?.let { return it }

        val userSettings = selectableProfiles(context)
            .asSequence()
            .filterNot {
                it.id == AiProviderPresets.none.id || AiProviderPresets.isManagedFreeId(it.id) ||
                    AiProviderPresets.isChatGptId(it.id)
            }
            .map { loadProvider(context, it.id) }
            .firstOrNull { it.isReadyForUse() }
        if (userSettings != null) return userSettings

        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KeyAutoUploadEduAdapter, true)) return null
        // A user who explicitly declined the managed offer must not be silently switched back
        // after a later remote-config refresh. Otherwise an updated bootstrap would overwrite the
        // user's provider choice even though the encrypted credential is correctly cached.
        if (prefs.getString(KeyManagedFreeOfferDecision, null) == ManagedFreeOfferDeclined) return null
        return managedFreeSettings(context, prefs).takeIf { it.isReadyForUse() }
    }

    fun isAutoUploadEduAdapterEnabled(context: Context): Boolean =
        context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
            .getBoolean(KeyAutoUploadEduAdapter, true)

    fun setAutoUploadEduAdapterEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        val currentProviderId = prefs.getString(KeyProviderId, AiProviderPresets.none.id).orEmpty()
        val committed = prefs.edit().apply {
            putBoolean(KeyAutoUploadEduAdapter, enabled)
            if (!enabled && AiProviderPresets.isManagedFreeId(currentProviderId)) {
                putString(KeyProviderId, AiProviderPresets.none.id)
                AiProfilePreferences.write(this, AiProviderPresets.none, useGlobalKeys = true)
            }
        }.commit()
        check(committed) { "无法保存自动上传适配器设置" }
        notifyChanged()
    }

    /** Makes the resolved fallback active so the service and runtime picker read the same model. */
    fun activateAvailableSettings(context: Context): AiImportSettings? {
        val current = load(context)
        if (AiProviderPresets.isChatGptId(current.profile.id)) return current
        if (current.isReadyForUse()) return current
        return resolveAvailableSettings(context)?.also { resolved ->
            if (resolved.profile.id != current.profile.id) save(context, resolved)
        }
    }

    /**
     * Reads the configuration that a network request can actually use. UI settings may display an
     * incomplete selected draft, but request services must fall back to a complete user profile or
     * the signed daily-free configuration instead of sending an empty key.
     */
    fun loadForRuntime(context: Context): AiImportSettings? = resolveAvailableSettings(context)

    fun shouldOfferManagedFreeAi(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KeyAutoUploadEduAdapter, true)) return false
        if (prefs.contains(KeyManagedFreeOfferDecision)) return false
        val selectedId = load(context).profile.id
        if (selectedId == AiProviderPresets.dailyFree.id || AiProviderPresets.isChatGptId(selectedId)) return false
        return !hasUserConfiguredApiKey(context) && ManagedAiRemoteConfig.isManagedFreeAvailable(context)
    }

    fun enableManagedFreeAi(context: Context) {
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KeyAutoUploadEduAdapter, true)) return
        prefs.edit { putString(KeyManagedFreeOfferDecision, ManagedFreeOfferEnabled) }
        save(context, managedFreeSettings(context, prefs))
    }

    fun isManagedFreeDeclined(context: Context): Boolean =
        context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
            .getString(KeyManagedFreeOfferDecision, null) == ManagedFreeOfferDeclined

    fun declineManagedFreeAi(context: Context) {
        context.getSharedPreferences(PrefName, Context.MODE_PRIVATE).edit {
            putString(KeyManagedFreeOfferDecision, ManagedFreeOfferDeclined)
        }
    }

    fun selectableProfiles(context: Context): List<AiProviderProfile> {
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        migrateLegacyOpenAi(prefs)
        val entries = readCustomProviders(prefs)
        val namesById = entries.associate { it.id to it.displayName }
        val builtIns = AiProviderPresets.selectable.map { preset ->
            if (AiProviderPresets.isCustomId(preset.id)) {
                preset.copy(displayName = namesById[preset.id] ?: preset.displayName)
            } else {
                preset
            }
        }
        val additionalCustomProfiles = entries
            .filter { entry -> entry.id != AiProviderPresets.custom.id }
            .map { entry -> AiProviderPresets.customProfile(entry.id, entry.displayName) }
        return builtIns + additionalCustomProfiles
    }

    /**
     * Reads provider configuration for backup without touching encrypted API-key values. The
     * selected provider uses the legacy global keys; other providers use their scoped keys.
     */
    fun exportForBackup(context: Context): BackupAiImportPreferences {
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        migrateLegacyOpenAi(prefs)
        val selectedProviderId = prefs.getString(KeyProviderId, AiProviderPresets.none.id).orEmpty()
        val presets = (selectableProfiles(context) + AiProviderPresets.byId(selectedProviderId))
            .distinctBy(AiProviderProfile::id)
        val profiles = presets.map { preset ->
            AiProfilePreferences.read(prefs, preset, useGlobalKeys = preset.id == selectedProviderId)
        }
        return BackupAiImportPreferences(
            selectedProviderId = selectedProviderId.ifBlank { AiProviderPresets.none.id },
            managedFreeOfferDecision = prefs.getString(KeyManagedFreeOfferDecision, null),
            providers = profiles.map { it.toBackupProvider() },
            autoUploadEduAdapter = prefs.getBoolean(KeyAutoUploadEduAdapter, true)
        )
    }

    /** Applies only the non-secret provider fields; existing encrypted API keys are untouched. */
    fun applyBackupPreferences(context: Context, backup: BackupAiImportPreferences) {
        val presets = selectableProfiles(context) + AiProviderPresets.all + AiProviderPresets.openAI
        val providerProfiles = backup.providers
            .map { provider -> provider.fromBackupProvider(presets) }
            .distinctBy(AiProviderProfile::id)
        val profiles = if (providerProfiles.isEmpty() && backup.selectedProviderId == AiProviderPresets.none.id) {
            listOf(AiProviderPresets.none)
        } else {
            providerProfiles
        }
        val selected = profiles.firstOrNull { it.id == backup.selectedProviderId }
            ?: throw IllegalArgumentException("AI selectedProviderId 不在备份 provider 列表中")
        val effectiveSelected = if (!backup.autoUploadEduAdapter && AiProviderPresets.isManagedFreeId(selected.id)) {
            AiProviderPresets.none
        } else {
            selected
        }
        val customEntries = profiles
            .filter { AiProviderPresets.isCustomId(it.id) }
            .map { AiCustomProviderEntry(it.id, it.displayName.trim().ifBlank { AiProviderPresets.custom.displayName }) }
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        val committed = prefs.edit().apply {
            profiles.forEach { profile ->
                AiProfilePreferences.write(this, profile, useGlobalKeys = false)
            }
            if (customEntries.isEmpty()) remove(KeyCustomProviders)
            else putString(KeyCustomProviders, settingsJson.encodeToString(customEntries))
            putBoolean(KeyAutoUploadEduAdapter, backup.autoUploadEduAdapter)
            putString(KeyProviderId, effectiveSelected.id)
            AiProfilePreferences.write(this, effectiveSelected, useGlobalKeys = true)
            if (backup.managedFreeOfferDecision == null) {
                remove(KeyManagedFreeOfferDecision)
            } else {
                putString(KeyManagedFreeOfferDecision, backup.managedFreeOfferDecision)
            }
        }.commit()
        check(committed) { "无法提交 AI import preferences" }
        migrateLegacyOpenAi(prefs)
        notifyChanged()
    }

    fun createCustomProvider(): AiProviderProfile {
        val id = "${AiProviderPresets.custom.id}:${UUID.randomUUID()}"
        // This remains an in-memory draft until the user enters actual content.
        // Merely opening "add custom provider" must not grow the saved list.
        return AiProviderPresets.customProfile(id, "")
    }

    fun deleteCustomProvider(context: Context, providerId: String): Boolean {
        if (!AiProviderPresets.isCustomId(providerId)) return false
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        val wasActive = prefs.getString(KeyProviderId, AiProviderPresets.none.id) == providerId
        val remainingEntries = readCustomProviders(prefs).filterNot { it.id == providerId }
        prefs.edit {
            putString(KeyCustomProviders, settingsJson.encodeToString(remainingEntries))
            removeProviderSettings(this, providerId)
        }
        if (wasActive) {
            save(context, AiImportSettings(AiProviderPresets.none, ""))
        }
        return true
    }

    private fun removeProviderSettings(editor: android.content.SharedPreferences.Editor, providerId: String) {
        editor.remove(apiKeyKey(providerId))
        AiProfilePreferences.remove(editor, providerId)
    }

    private fun presetFor(context: Context, providerId: String): AiProviderProfile =
        selectableProfiles(context).firstOrNull { it.id == providerId }
            ?: AiProviderPresets.byId(providerId)

    private fun readCustomProviders(prefs: android.content.SharedPreferences): List<AiCustomProviderEntry> {
        val encoded = prefs.getString(KeyCustomProviders, null) ?: return emptyList()
        return runCatching {
            settingsJson.decodeFromString<List<AiCustomProviderEntry>>(encoded)
                .filter { AiProviderPresets.isCustomId(it.id) }
                .distinctBy { it.id }
        }.getOrDefault(emptyList())
    }

    private fun writeCustomProviderEntry(
        prefs: android.content.SharedPreferences,
        editor: android.content.SharedPreferences.Editor,
        profile: AiProviderProfile
    ) {
        if (!AiProviderPresets.isCustomId(profile.id)) return
        val displayName = profile.displayName.trim().ifBlank { AiProviderPresets.custom.displayName }
        val entries = readCustomProviders(prefs).toMutableList()
        val index = entries.indexOfFirst { it.id == profile.id }
        val entry = AiCustomProviderEntry(profile.id, displayName)
        if (index >= 0) entries[index] = entry else entries += entry
        editor.putString(KeyCustomProviders, settingsJson.encodeToString(entries))
    }

    fun load(context: Context): AiImportSettings {
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        migrateLegacyOpenAi(prefs)
        val savedProviderId = prefs.getString(KeyProviderId, AiProviderPresets.none.id).orEmpty()
        val preset = selectableProfiles(context).firstOrNull { it.id == savedProviderId }
            ?: AiProviderPresets.none
        if (AiProviderPresets.isManagedFreeId(preset.id)) {
            return if (prefs.getBoolean(KeyAutoUploadEduAdapter, true)) {
                managedFreeSettings(context, prefs)
            } else {
                AiImportSettings(AiProviderPresets.none, "")
            }
        }
        if (AiProviderPresets.isChatGptId(preset.id)) {
            return chatGptSettings(context, AiProfilePreferences.read(prefs, preset, useGlobalKeys = true))
        }
        val profile = AiProfilePreferences.read(prefs, preset, useGlobalKeys = true, trimModel = true)
        val scopedEncryptedApiKey = prefs.getString(apiKeyKey(profile.id), null)
        val legacyEncryptedApiKey = prefs.getString(KeyEncryptedApiKey, null)
        val apiKey = scopedEncryptedApiKey?.let(AiApiKeyCipher::decrypt)
            ?: legacyEncryptedApiKey?.let(AiApiKeyCipher::decrypt).orEmpty()
        if (scopedEncryptedApiKey == null && legacyEncryptedApiKey != null) {
            prefs.edit {
                putString(apiKeyKey(profile.id), legacyEncryptedApiKey)
                remove(KeyEncryptedApiKey)
            }
        }
        return AiImportSettings(AiProviderModelCatalog.applyCached(context, profile), apiKey)
    }

    fun loadProvider(context: Context, providerId: String): AiImportSettings {
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        val current = load(context)
        val preset = presetFor(context, if (providerId == "openai") MigratedOpenAiId else providerId)
        if (AiProviderPresets.isManagedFreeId(preset.id)) return managedFreeSettings(context, prefs)
        if (AiProviderPresets.isChatGptId(preset.id)) {
            return chatGptSettings(
                context,
                AiProfilePreferences.read(prefs, preset, useGlobalKeys = current.profile.id == preset.id)
            )
        }
        val profile = if (current.profile.id == preset.id) current.profile
            else AiProfilePreferences.read(prefs, preset, useGlobalKeys = false, trimModel = true)
        val apiKey = prefs.getString(apiKeyKey(profile.id), null)?.let(AiApiKeyCipher::decrypt).orEmpty()
        return AiImportSettings(AiProviderModelCatalog.applyCached(context, AiProviderPresets.normalizeDeepSeekProfile(profile)), apiKey)
    }

    private fun chatGptSettings(context: Context, profile: AiProviderProfile): AiImportSettings {
        val models = ChatGptAuthManager.cachedModels(context)
        return AiImportSettings(
            resolveChatGptModelProfile(profile, models),
            apiKey = ""
        )
    }

    private fun sanitizeSettings(settings: AiImportSettings): AiImportSettings =
        if (AiProviderPresets.isChatGptId(settings.profile.id)) {
            AiImportSettings(AiProviderPresets.normalizeChatGptProfile(settings.profile), apiKey = "")
        } else settings

    fun hasUnreadableApiKey(context: Context, providerId: String): Boolean {
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        return AiApiKeyCipher.isUnreadableCiphertext(prefs.getString(apiKeyKey(providerId), null))
    }

    fun save(context: Context, value: AiImportSettings) {
        val settings = sanitizeSettings(value)
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        if (AiProviderPresets.isManagedFreeId(settings.profile.id)) {
            if (!prefs.getBoolean(KeyAutoUploadEduAdapter, true)) {
                prefs.edit {
                    putString(KeyProviderId, AiProviderPresets.none.id)
                    AiProfilePreferences.write(this, AiProviderPresets.none, useGlobalKeys = true)
                }
                notifyChanged()
                return
            }
            prefs.edit {
                putString(KeyProviderId, AiProviderPresets.dailyFree.id)
                AiProfilePreferences.writeManagedReasoning(this, settings.profile.reasoningEffort)
                putString(KeyManagedFreeOfferDecision, ManagedFreeOfferEnabled)
                remove(apiKeyKey(AiProviderPresets.dailyFree.id))
            }
            notifyChanged()
            return
        }
        prefs.edit {
            putString(KeyProviderId, settings.profile.id)
            AiProfilePreferences.write(this, settings.profile, useGlobalKeys = true)
            writeCustomProviderEntry(prefs, this, settings.profile)
            AiProfilePreferences.write(this, settings.profile, useGlobalKeys = false)
            if (settings.apiKey.isBlank()) {
                // Leaving settings also saves a draft. A failed read is not a request to clear the key.
                if (!hasUnreadableApiKey(context, settings.profile.id)) remove(apiKeyKey(settings.profile.id))
            } else {
                putString(apiKeyKey(settings.profile.id), AiApiKeyCipher.encrypt(settings.apiKey))
            }
        }
        notifyChanged()
    }

    fun saveProvider(context: Context, value: AiImportSettings) {
        val settings = sanitizeSettings(value)
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        if (AiProviderPresets.isManagedFreeId(settings.profile.id)) {
            prefs.edit {
                AiProfilePreferences.writeManagedReasoning(this, settings.profile.reasoningEffort)
                remove(apiKeyKey(AiProviderPresets.dailyFree.id))
            }
            return
        }
        prefs.edit {
            writeCustomProviderEntry(prefs, this, settings.profile)
            AiProfilePreferences.write(this, settings.profile, useGlobalKeys = false)
            if (settings.apiKey.isNotBlank()) {
                putString(apiKeyKey(settings.profile.id), AiApiKeyCipher.encrypt(settings.apiKey))
            }
        }
        notifyChanged()
    }

    fun clearApiKey(context: Context, providerId: String? = null) {
        val prefs = context.getSharedPreferences(PrefName, Context.MODE_PRIVATE)
        val currentProviderId = providerId ?: prefs.getString(KeyProviderId, AiProviderPresets.none.id).orEmpty()
        if (AiProviderPresets.isManagedFreeId(currentProviderId)) return
        prefs.edit {
            remove(apiKeyKey(currentProviderId))
        }
        notifyChanged()
    }
}

internal fun customProviderDraftHasContent(
    name: String,
    baseUrl: String,
    model: String,
    apiKey: String
): Boolean = listOf(name, baseUrl, model, apiKey).any { it.isNotBlank() }
