package com.xiaomanjun.sleepdownschedule.feature.importing.web

import android.app.Application
import android.webkit.WebView
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class EduWebSecurityTest {
    @Test
    @Suppress("DEPRECATION")
    fun configureEduImportSecurityDisablesFileAndContentUrlAccess() {
        val webView = WebView(RuntimeEnvironment.getApplication())
        webView.configureEduImportSecurity()

        assertFalse(webView.settings.allowFileAccess)
        assertFalse(webView.settings.allowContentAccess)
        assertFalse(webView.settings.allowFileAccessFromFileURLs)
        assertFalse(webView.settings.allowUniversalAccessFromFileURLs)
    }
}
