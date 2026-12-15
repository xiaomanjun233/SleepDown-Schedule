package com.xiaomanjun.sleepdownschedule.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualEffectModeTest {
    @Test
    fun effectiveStylePreservesSelectionAndUsesTheSamePlatformBoundary() {
        val glow = VisualEffectMode.Glow
        assertEquals(VisualEffectMode.LiquidGlass, glow.effectiveOn(33))
        assertEquals(glow, glow.effectiveOn(34))
        assertEquals(VisualEffectMode.LiquidGlass, VisualEffectMode.LiquidGlass.effectiveOn(35))
    }

    @Test
    fun missingPreferenceDefaultsToGlowWhileSavedValuesStay() {
        assertEquals(VisualEffectMode.Glow, VisualEffectMode.fromId(null))
        assertEquals(VisualEffectMode.Glow, VisualEffectMode.fromId("unknown"))
        assertEquals(VisualEffectMode.LiquidGlass, VisualEffectMode.fromId("liquid_glass"))
        assertEquals(VisualEffectMode.Glow, VisualEffectMode.fromId("coloros_glow"))
        VisualEffectMode.entries.forEach { assertEquals(it, VisualEffectMode.fromId(it.id)) }
    }

}
