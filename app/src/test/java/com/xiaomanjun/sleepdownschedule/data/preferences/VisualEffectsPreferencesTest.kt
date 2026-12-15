package com.xiaomanjun.sleepdownschedule.data.preferences

import android.app.Application
import android.content.Context
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VisualEffectsPreferencesTest {
    @Test
    fun visualModeAndPersonalizedAccentHaveIndependentDefaultsAndSavedValues() {
        val context = RuntimeEnvironment.getApplication()
        val raw = context.getSharedPreferences("visual_effects", Context.MODE_PRIVATE)
        raw.edit().clear().commit()

        val preferences = VisualEffectsPreferences.get(context)
        assertEquals(VisualEffectMode.Glow, preferences.mode.value)
        assertEquals(true, preferences.personalizedAccentEnabled.value)

        preferences.select(VisualEffectMode.LiquidGlass)
        assertEquals(VisualEffectMode.LiquidGlass, preferences.mode.value)
        assertEquals("liquid_glass", raw.getString("mode", null))

        preferences.setPersonalizedAccentEnabled(false)
        assertEquals(false, preferences.personalizedAccentEnabled.value)
        assertEquals(false, raw.getBoolean("personalized_accent_enabled", true))
        assertEquals(VisualEffectMode.LiquidGlass, preferences.mode.value)

        raw.edit().putString("mode", "coloros_glow").commit()
        assertEquals(VisualEffectMode.Glow, preferences.mode.value)
        assertEquals(false, preferences.personalizedAccentEnabled.value)

        preferences.select(VisualEffectMode.LiquidGlass)
        preferences.select(VisualEffectMode.Glow)
        assertEquals("coloros_glow", raw.getString("mode", null))

        preferences.setPersonalizedAccentEnabled(true)
        assertEquals(true, preferences.personalizedAccentEnabled.value)
        assertEquals(true, raw.getBoolean("personalized_accent_enabled", false))
    }
}
