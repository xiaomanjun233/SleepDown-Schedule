package com.xiaomanjun.sleepdownschedule.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveConsentState
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveThemeSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-scoped preferences for the opt-in lightweight festive theme system.
 * Strictly isolated from Room / BackupFormatV1 so zero user schedule data is touched.
 */
class FestiveThemePreferences private constructor(private val prefs: SharedPreferences) {
    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<FestiveThemeSettings> = _settings.asStateFlow()

    // SharedPreferences stores listeners weakly; keep a strong reference on the singleton.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _settings.value = readSettings()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    val current: FestiveThemeSettings
        get() = _settings.value

    fun acceptAndEnable() {
        prefs.edit {
            putString(KeyConsent, FestiveConsentState.ACCEPTED.wireValue)
            putBoolean(KeyEnabled, true)
        }
        _settings.value = readSettings()
    }

    fun decline() {
        prefs.edit {
            putString(KeyConsent, FestiveConsentState.DECLINED.wireValue)
            putBoolean(KeyEnabled, false)
        }
        _settings.value = readSettings()
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit {
            if (enabled) {
                putString(KeyConsent, FestiveConsentState.ACCEPTED.wireValue)
            }
            putBoolean(KeyEnabled, enabled)
        }
        _settings.value = readSettings()
    }

    fun setParticlesEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KeyParticlesEnabled, enabled) }
        _settings.value = readSettings()
    }

    fun lastIndexFetchAtMillis(): Long = prefs.getLong(KeyLastIndexFetchAt, 0L)

    fun recordIndexFetchAt(timestampMillis: Long) {
        prefs.edit { putLong(KeyLastIndexFetchAt, timestampMillis) }
    }

    internal fun resetForDebug() {
        prefs.edit {
            remove(KeyConsent)
            remove(KeyEnabled)
            remove(KeyLastIndexFetchAt)
        }
        _settings.value = readSettings()
    }

    private fun readSettings(): FestiveThemeSettings {
        val consent = FestiveConsentState.fromWire(prefs.getString(KeyConsent, null))
        val enabled = consent == FestiveConsentState.ACCEPTED && prefs.getBoolean(KeyEnabled, false)
        val particles = prefs.getBoolean(KeyParticlesEnabled, true)
        return FestiveThemeSettings(
            consentState = consent,
            enabled = enabled,
            particlesEnabled = particles,
        )
    }

    companion object {
        private const val PrefsName = "festive_theme_prefs"
        private const val KeyConsent = "consent_state"
        private const val KeyEnabled = "enabled"
        private const val KeyParticlesEnabled = "particles_enabled"
        private const val KeyLastIndexFetchAt = "last_index_fetch_at"

        @Volatile
        private var instance: FestiveThemePreferences? = null

        fun get(context: Context): FestiveThemePreferences = instance ?: synchronized(this) {
            instance ?: FestiveThemePreferences(
                context.applicationContext.getSharedPreferences(PrefsName, Context.MODE_PRIVATE)
            ).also { instance = it }
        }

        internal fun createForTest(prefs: SharedPreferences): FestiveThemePreferences =
            FestiveThemePreferences(prefs)
    }
}
