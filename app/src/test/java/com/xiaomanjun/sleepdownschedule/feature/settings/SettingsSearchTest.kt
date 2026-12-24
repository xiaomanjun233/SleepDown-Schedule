package com.xiaomanjun.sleepdownschedule.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35], application = android.app.Application::class, qualifiers = "zh-rCN")
class SettingsSearchTest {
    private val strings get() = org.robolectric.RuntimeEnvironment.getApplication().resources

    @Test @org.robolectric.annotation.Config(qualifiers = "en")
    fun findsLanguageInEnglishSettings() {
        assertEquals(listOf(SettingsPage.General), settingsSearchResults(strings, "language").map { it.page })
        assertEquals("General", strings.getString(SettingsPage.General.titleResource()))
    }

    @Test fun searchesLabelsAndFeatureKeywordsWithoutCaseSensitivity() {
        assertEquals(listOf(SettingsPage.BackupRestore), settingsSearchResults(strings, "webdav").map { it.page })
        assertEquals(listOf(SettingsPage.Notifications), settingsSearchResults(strings, "课前").map { it.page })
        assertEquals(listOf(SettingsPage.General), settingsSearchResults(strings, "深色 主题").map { it.page })
        assertEquals(listOf(SettingsPage.SoftwareUpdate), settingsSearchResults(strings, "Beta 更新").map { it.page })
    }

    @Test fun blankOrUnknownQueriesDoNotCreateNavigationResults() {
        assertTrue(settingsSearchResults(strings, "  ").isEmpty())
        assertTrue(settingsSearchResults(strings, "不存在的设置项").isEmpty())
    }
}
