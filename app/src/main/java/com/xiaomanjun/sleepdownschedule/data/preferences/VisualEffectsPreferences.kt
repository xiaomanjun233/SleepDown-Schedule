package com.xiaomanjun.sleepdownschedule.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class VisualEffectsPreferences private constructor(private val preferences: SharedPreferences) {
    private val selected = MutableStateFlow(readMode()).also {
        AppMaterialPreferences.syncVisualEffectMode(it.value)
    }
    val mode = selected.asStateFlow()
    private val personalizedAccent = MutableStateFlow(readPersonalizedAccent())
    val personalizedAccentEnabled = personalizedAccent.asStateFlow()

    // SharedPreferences retains listeners weakly; the process-wide owner keeps this one alive.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == ModeKey || key == null) {
            val updated = readMode()
            selected.value = updated
            AppMaterialPreferences.syncVisualEffectMode(updated)
        }
        if (key == PersonalizedAccentKey || key == null) {
            personalizedAccent.value = readPersonalizedAccent()
        }
    }

    init {
        preferences.registerOnSharedPreferenceChangeListener(listener)
    }

    fun select(mode: VisualEffectMode) {
        preferences.edit().putString(ModeKey, mode.id).apply()
        selected.value = mode
        AppMaterialPreferences.syncVisualEffectMode(mode)
    }

    fun setPersonalizedAccentEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(PersonalizedAccentKey, enabled).apply()
        personalizedAccent.value = enabled
    }

    private fun readMode() = VisualEffectMode.fromId(preferences.getString(ModeKey, null))
    private fun readPersonalizedAccent() = preferences.getBoolean(PersonalizedAccentKey, true)

    companion object {
        private const val ModeKey = "mode"
        private const val PersonalizedAccentKey = "personalized_accent_enabled"
        @Volatile private var instance: VisualEffectsPreferences? = null
        @Volatile private var ownerContext: Context? = null

        fun get(context: Context): VisualEffectsPreferences {
            val appContext = context.applicationContext
            instance?.takeIf { ownerContext === appContext }?.let { return it }
            return synchronized(this) {
                instance?.takeIf { ownerContext === appContext } ?: VisualEffectsPreferences(
                    appContext.getSharedPreferences("visual_effects", Context.MODE_PRIVATE)
                ).also {
                    ownerContext = appContext
                    instance = it
                }
            }
        }
    }
}
