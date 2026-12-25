package com.xiaomanjun.sleepdownschedule.glass

import com.xiaomanjun.sleepdownschedule.core.performance.*
import org.junit.Assert.*
import org.junit.Test

class MaterialPolicyTest {
    @Test fun superModeCannotBeBypassedByRestoredSettingsOrWallpaper() {
        val policy = EffectiveMaterialPolicy(AppMaterialLevel.SUPER_PERFORMANCE)
        for (glass in listOf(false, true)) for (gaussian in listOf(false, true)) {
            assertFalse(policy.courseSamples(glass, gaussian, true))
        }
        assertFalse(policy.samples(MaterialUsage.CONTROL))
        assertTrue(policy.samples(MaterialUsage.SCENE_BLUR))
        assertTrue(policy.simplifiedProgressiveBlur)
        assertEquals(AppMaterialLevel.SUPER_PERFORMANCE,
            restoredMaterialLevel(AppMaterialLevel.SUPER_PERFORMANCE, AppMaterialLevel.QUALITY))
    }
    @Test fun manualMaterialSwitchesStopCourseRecordingInOtherGradesToo() {
        for (level in listOf(AppMaterialLevel.QUALITY, AppMaterialLevel.PERFORMANCE)) {
            val policy = EffectiveMaterialPolicy(level)
            assertFalse(policy.courseSamples(false, false, true))
            assertFalse(policy.courseSamples(true, true, false))
            assertTrue(policy.courseSamples(true, false, true))
            assertTrue(policy.courseSamples(false, true, true))
        }
    }
    @Test fun opacityMappingIsFiniteMonotonicAndBounded() {
        val policy = EffectiveMaterialPolicy(AppMaterialLevel.SUPER_PERFORMANCE)
        assertEquals(0.15f, policy.opacity(0f, 24f), 0.001f)
        assertEquals(1f, policy.opacity(24f, 24f), 0.001f)
        assertTrue(policy.opacity(12f, 24f) < policy.opacity(18f, 24f))
        assertTrue(policy.opacity(Float.NaN, 24f).isFinite())
    }
    @Test fun meowDesignThreeTierPolicyRulesHold() {
        val liquid = EffectiveMaterialPolicy(AppMaterialLevel.QUALITY)
        assertTrue(liquid.glassRefractionEnabled)
        assertFalse(liquid.usesFrostedBackdrop)
        assertFalse(liquid.solidSurfacesOnly)
        assertTrue(liquid.glassRimEnabled)
        assertEquals(2.5f, liquid.resolveFrostedBlurDp(2.5f), 0.001f)

        val frosted = EffectiveMaterialPolicy(AppMaterialLevel.PERFORMANCE)
        assertFalse(frosted.glassRefractionEnabled)
        assertTrue(frosted.usesFrostedBackdrop)
        assertFalse(frosted.solidSurfacesOnly)
        assertTrue(frosted.glassRimEnabled)
        assertEquals(10f, frosted.resolveFrostedBlurDp(2.5f), 0.001f)
        assertEquals(16f, frosted.resolveFrostedBlurDp(16f), 0.001f)
        assertEquals(0f, frosted.resolveFrostedBlurDp(0f), 0.001f)

        val solid = EffectiveMaterialPolicy(AppMaterialLevel.SUPER_PERFORMANCE)
        assertFalse(solid.glassRefractionEnabled)
        assertFalse(solid.usesFrostedBackdrop)
        assertTrue(solid.solidSurfacesOnly)
        assertFalse(solid.glassRimEnabled)
    }
}
