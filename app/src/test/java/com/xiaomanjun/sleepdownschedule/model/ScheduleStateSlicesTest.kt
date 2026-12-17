package com.xiaomanjun.sleepdownschedule.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    fun generalAndNotificationSlicesRoundTripWithoutMutatingOtherFields() {
        val base = defaultConfig(2).copy(
            wallpaperUri = "content://keep/me",
            cardAlpha = 0.72f,
            totalWeeks = 18,
            currentWeek = 5,
        )
        val updatedGeneral = GeneralSettingsSlice(
            followSystemDarkMode = false,
            darkMode = true,
            dockAlignment = DockAlignment.RIGHT,
            defaultWallpaperStyle = DefaultWallpaperStyle.KANBAN,
            defaultHomeMode = HomeStartMode.DAY,
            hideFromRecents = true,
            autoCheckUpdates = false,
        )
        val updatedNotifications = NotificationSettingsSlice(
            notificationsEnabled = false,
            notificationMode = NotificationMode.LIVE_UPDATE,
            notificationLeadMinutes = 20,
            liveUpdateChipTextMode = LiveUpdateChipTextMode.COUNTDOWN,
            liveUpdateActionsEnabled = false,
        )

        val merged = base.applying(updatedGeneral).applying(updatedNotifications)
        assertEquals(updatedGeneral, merged.toGeneralSettingsSlice())
        assertEquals(updatedNotifications, merged.toNotificationSettingsSlice())
        // Untouched schedule/personalization fields stay intact.
        assertEquals(base.id, merged.id)
        assertEquals(base.wallpaperUri, merged.wallpaperUri)
        assertEquals(base.cardAlpha, merged.cardAlpha)
        assertEquals(base.totalWeeks, merged.totalWeeks)
        assertEquals(base.currentWeek, merged.currentWeek)
    }

    @Test
    fun termAndHomeChromeSlicesProjectAccurateValues() {
        val config = defaultConfig(7).copy(
            totalWeeks = 24,
            currentWeek = 9,
            termStartDate = "2026-09-01",
            autoCurrentWeek = false,
            termState = ScheduleTermState.ACTIVE,
            weekStartsOnSunday = true,
            homeTextLight = true,
            homeChromeBlurScale = 2.5f,
            dockAlignment = DockAlignment.LEFT,
            defaultHomeMode = HomeStartMode.DAY,
            hideEmptyWeekends = true,
            showNonCurrentWeekCourses = true,
        )

        assertEquals(
            ScheduleTermSlice(
                scheduleId = 7,
                totalWeeks = 24,
                currentWeek = 9,
                termStartDate = "2026-09-01",
                autoCurrentWeek = false,
                termState = ScheduleTermState.ACTIVE,
                weekStartsOnSunday = true,
            ),
            config.toTermSlice()
        )
        assertEquals(
            HomeChromeSlice(
                homeTextLight = true,
                homeChromeBlurScale = 2.5f,
                dockAlignment = DockAlignment.LEFT,
                defaultHomeMode = HomeStartMode.DAY,
                hideEmptyWeekends = true,
                showNonCurrentWeekCourses = true,
            ),
            config.toHomeChromeSlice()
        )
    }
}
