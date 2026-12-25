package com.xiaomanjun.sleepdownschedule.core.locale

import android.app.Application
import android.content.res.Configuration
import android.os.LocaleList
import com.xiaomanjun.sleepdownschedule.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = Application::class, qualifiers = "en-rUS")
class AppLanguageTest {
    @Test fun storesAnExplicitChoiceAndRestoresSystemDefault() {
        val app = RuntimeEnvironment.getApplication()
        for (choice in listOf(AppLanguage.Chinese, AppLanguage.English, AppLanguage.System)) {
            AppLanguage.select(app, choice)
            assertEquals(choice, AppLanguage.current(app))
        }
    }

    @Test fun explicitChineseWinsOverEnglishFallback() {
        val app = RuntimeEnvironment.getApplication()
        val config = Configuration(app.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags("zh-CN,en-US"))
        val chinese = app.createConfigurationContext(config)
        assertEquals("选择语言", chinese.getString(R.string.language_title))
        assertEquals("Language", app.getString(R.string.language_title))
    }
}
