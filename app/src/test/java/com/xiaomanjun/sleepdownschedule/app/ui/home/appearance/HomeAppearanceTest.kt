package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAppearanceTest {
    @Test
    fun homeStatusBarFollowsPageInversionColor() {
        assertTrue(resolveHomeStatusBarDarkIcons(isHome = true, assistantVisible = false, pageDarkIcons = true, darkTheme = true))
        assertFalse(resolveHomeStatusBarDarkIcons(isHome = true, assistantVisible = false, pageDarkIcons = false, darkTheme = false))
    }

    @Test
    fun assistantAndSecondaryScreensOverridePageInversion() {
        assertFalse(resolveHomeStatusBarDarkIcons(isHome = true, assistantVisible = true, pageDarkIcons = true, darkTheme = false))
        assertFalse(resolveHomeStatusBarDarkIcons(isHome = false, assistantVisible = false, pageDarkIcons = true, darkTheme = true))
        assertTrue(resolveHomeStatusBarDarkIcons(isHome = false, assistantVisible = false, pageDarkIcons = false, darkTheme = false))
    }
}
