package com.xiaomanjun.sleepdownschedule.feature.experimental

import org.junit.Assert.assertEquals
import org.junit.Test

class ExperimentalNotificationModeTest {
    @Test
    fun eachVendorHasOnlyItsRequestedModes() {
        val base = listOf(ExperimentalNotificationMode.STANDARD, ExperimentalNotificationMode.LIVE_UPDATE)
        assertEquals(base + listOf(
            ExperimentalNotificationMode.FLUID_CLOUD,
            ExperimentalNotificationMode.FLUID_CLOUD_LIVE_UPDATE
        ), ExperimentalNotificationModes.availableForDevice(isHonor = false, isColorOSFamily = true, isXiaomi = false))
        assertEquals(base + ExperimentalNotificationMode.YOYO_LIVE_UPDATE,
            ExperimentalNotificationModes.availableForDevice(isHonor = true, isColorOSFamily = true, isXiaomi = false))
        assertEquals(base + ExperimentalNotificationMode.SUPER_ISLAND,
            ExperimentalNotificationModes.availableForDevice(isHonor = false, isColorOSFamily = false, isXiaomi = true))
        assertEquals(base, ExperimentalNotificationModes.availableForDevice(isHonor = false, isColorOSFamily = false, isXiaomi = false))
    }

    @Test
    fun detectsXiaomiFamilyBrands() {
        assertEquals(true, XiaomiSuperIsland.isXiaomiDevice("Xiaomi", "Xiaomi"))
        assertEquals(true, XiaomiSuperIsland.isXiaomiDevice("unknown", "Redmi"))
        assertEquals(true, XiaomiSuperIsland.isXiaomiDevice("unknown", "POCO"))
        assertEquals(false, XiaomiSuperIsland.isXiaomiDevice("HONOR", "HONOR"))
    }
}
