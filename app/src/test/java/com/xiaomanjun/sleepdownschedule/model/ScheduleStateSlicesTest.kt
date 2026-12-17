package com.xiaomanjun.sleepdownschedule.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleStateSlicesTest {

    @Test
    fun themeSliceIgnoresNonThemeConfigMutations() {
        val base = defaultConfig(1)
        val nonThemeChanged = base.copy(
            cardAlpha = 0.5f,
            courseCardBlur = 12f,
            notificationLeadMinutes = 25,
            currentWeek = 8,
            hideEmptyWeekends = true,
        )
        assertEquals(base.toThemeSlice(), nonThemeChanged.toThemeSlice())

        val wallpaperChanged = base.copy(wallpaperUri = "content://wallpaper/1")
        assertNotEquals(base.toThemeSlice(), wallpaperChanged.toThemeSlice())

        val darkModeChanged = base.copy(followSystemDarkMode = false, darkMode = true)
        assertNotEquals(base.toThemeSlice(), darkModeChanged.toThemeSlice())
        assertEquals(AppThemeSlice(followSystemDarkMode = false, darkMode = true), darkModeChanged.toThemeSlice())
    }

    @Test
    fun globalSettingsPatchDiffsOnlyModifiedFieldsAndPreservesUntouchedSiblings() {
        val base = defaultConfig(2).copy(
            notificationsEnabled = true,
            notificationLeadMinutes = 10,
            darkMode = false,
            dockAlignment = DockAlignment.CENTER,
            wallpaperUri = "content://keep/me",
        )
        val leadPatch = GlobalSettingsPatch.diffNotification(
            baseline = base,
            updated = base.copy(notificationLeadMinutes = 15),
        )
        assertEquals(15, leadPatch.notificationLeadMinutes)
        assertNull(leadPatch.notificationsEnabled)
        assertNull(leadPatch.notificationMode)
        assertNull(leadPatch.liveUpdateActionsEnabled)
        assertNull(leadPatch.liveUpdateChipTextMode)

        // Applying leadPatch onto a row where Agent disabled notifications keeps notificationsEnabled = false.
        val afterAgentDisable = base.copy(notificationsEnabled = false)
        val merged = afterAgentDisable.applying(leadPatch)
        assertEquals(15, merged.notificationLeadMinutes)
        assertEquals(false, merged.notificationsEnabled)
        assertEquals("content://keep/me", merged.wallpaperUri)

        val noChange = GlobalSettingsPatch.diffGlobal(base, base)
        assertTrue(noChange.isEmpty)
    }

    @Test
    fun settingsSlicesIgnoreUnrelatedConfigMutationsAndApplyCleanly() {
        val base = defaultConfig(3).copy(
            darkMode = false,
            followSystemDarkMode = true,
            defaultHomeMode = HomeStartMode.WEEK,
            hideFromRecents = false,
            homeChromeBlurScale = 1.25f,
            autoCheckUpdates = true,
            wallpaperUri = "content://wallpaper/keep",
            notificationLeadMinutes = 15,
            currentWeek = 4,
        )
        val unrelated = base.copy(
            wallpaperUri = "content://wallpaper/other",
            notificationLeadMinutes = 30,
            currentWeek = 9,
            cardAlpha = 0.65f,
            hideEmptyWeekends = true,
        )
        assertEquals(base.toGeneralSettingsSlice(), unrelated.toGeneralSettingsSlice())
        assertEquals(base.toVisualEffectsSlice(), unrelated.toVisualEffectsSlice())
        assertEquals(base.toAutoUpdateSlice(), unrelated.toAutoUpdateSlice())

        val updatedSlice = base.toGeneralSettingsSlice().copy(
            darkMode = true,
            followSystemDarkMode = false,
            hideFromRecents = true,
        )
        val merged = base.applying(updatedSlice)
        assertEquals(true, merged.darkMode)
        assertEquals(false, merged.followSystemDarkMode)
        assertEquals(true, merged.hideFromRecents)
        assertEquals("content://wallpaper/keep", merged.wallpaperUri)
        assertEquals(15, merged.notificationLeadMinutes)
        assertEquals(1.25f, merged.homeChromeBlurScale, 0.0001f)
    }
}
