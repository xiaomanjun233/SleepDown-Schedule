package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAppearanceTest {
    @Test
    fun brightnessDragKeepsPreviousIconColorBetweenThresholds() {
        assertTrue(homeStatusBarIconPolarity(0.46f, darkIcons = true, darkTheme = true))
        assertFalse(homeStatusBarIconPolarity(0.459f, darkIcons = true, darkTheme = false))
        assertFalse(homeStatusBarIconPolarity(0.559f, darkIcons = false, darkTheme = false))
        assertTrue(homeStatusBarIconPolarity(0.56f, darkIcons = false, darkTheme = true))
    }

    @Test
    fun missingSampleUsesThemeRegardlessOfLastWallpaper() {
        assertFalse(homeStatusBarIconPolarity(null, darkIcons = true, darkTheme = true))
        assertTrue(homeStatusBarIconPolarity(null, darkIcons = false, darkTheme = false))
    }
}
