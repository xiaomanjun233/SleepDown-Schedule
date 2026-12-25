package com.xiaomanjun.sleepdownschedule.feature.importing

import android.app.Application
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.widget.FrameLayout
import com.xiaomanjun.sleepdownschedule.feature.importing.web.WebCompatDelegate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class AiEduBrowserSessionTest {
    @Test fun onlyTheVisibleRegisteredPageCanAdvanceOrRecoverTheSession() {
        val windows = EduBrowserWindows()
        val primary = TrackingWebView(RuntimeEnvironment.getApplication())
        val popup = TrackingWebView(RuntimeEnvironment.getApplication())
        val main = windows.register(primary, WebCompatDelegate(primary, CookieManager.getInstance(), false), false)
        val child = windows.register(popup, WebCompatDelegate(popup, CookieManager.getInstance(), false), true)
        try {
            assertFalse(windows.pageStarted(primary, main))
            assertTrue(windows.pageStarted(popup, child))
            assertEquals(1, windows.documentVersion)
            windows.release(popup, rendererGone = true)
            assertTrue(windows.isVisible(primary, main))
            assertFalse(windows.rendererGone(popup, child, "https://example.org/old"))
            assertTrue(windows.rendererGone(primary, main, "https://example.org/cas?ticket=unused", "https://example.org/login"))
            assertEquals("https://example.org/login", windows.restoreUrl)
            assertNull(windows.visible)
            assertEquals(1, windows.generation)
            assertFalse(windows.rendererGone(primary, main))
        } finally { windows.close() }
    }

    @Test fun rendererLossThenHostReleaseDestroysEachBrowserOnceAndRevokesOnlyItsLease() {
        val windows = EduBrowserWindows()
        fun createWindow(popup: Boolean): TrackingWebView {
            val browser = TrackingWebView(RuntimeEnvironment.getApplication())
            EduBrowserWebViewHost(browser.context, browser)
            val compat = WebCompatDelegate(browser, CookieManager.getInstance(), desktop = false)
            windows.register(browser, compat, isPopup = popup)
            return browser
        }
        val primary = createWindow(false)
        val popup = createWindow(true)
        val lease = checkNotNull(AiEduBrowserSessions.prepare(popup))
        try {
            windows.release(popup, rendererGone = true)
            windows.release(popup)
            assertFalse(lease.available)
            assertNull(popup.parent)
            assertEquals(1, popup.destroys)
            assertEquals(0, primary.destroys)
            assertNotNull(windows[primary])
        } finally {
            windows.close()
        }
        windows.release(primary)
        assertEquals(1, primary.destroys)
        assertEquals(1, popup.destroys)
    }

    @Test fun floatingHostReturnsTheSameDocumentWithoutReloading() = withSession { session, home, browser ->
        val floating = FrameLayout(browser.context)
        assertTrue(session.attach(floating))
        assertSame(browser, floating.getChildAt(0))
        assertEquals(0, home.childCount)
        session.restore(floating)
        assertSame(home, browser.parent)
        assertEquals("https://fixture.invalid/portal", browser.url)
        assertEquals(1, browser.loads)
    }

    @Test fun staleHostReleaseCannotDetachTheNewHost() = withSession { session, _, browser ->
        val old = FrameLayout(browser.context)
        val next = FrameLayout(browser.context)
        assertTrue(session.attach(old))
        session.restore(old)
        assertTrue(session.attach(next))
        session.restore(old)
        assertSame(next, browser.parent)
    }

    @Test fun aSecondVisibleWindowCannotStealTheBorrowedBrowser() = withSession { session, _, browser ->
        val first = FrameLayout(browser.context)
        val second = FrameLayout(browser.context)
        assertTrue(session.attach(first))
        assertFalse(session.attach(second))
        assertSame(first, browser.parent)
        assertEquals(0, second.childCount)
    }

    @Test fun releasingTheSourceInvalidatesTheWindowAndCannotResurrectTheView() = withSession { session, home, browser ->
        val floating = FrameLayout(browser.context)
        assertTrue(session.attach(floating))
        AiEduBrowserSessions.release(browser)
        assertNull(AiEduBrowserSessions.current.value)
        assertFalse(session.available)
        assertEquals(0, floating.childCount)
        session.restore(floating)
        assertEquals(0, home.childCount)
        assertFalse(session.attach(FrameLayout(browser.context)))
        AiEduBrowserSessions.bind("stale-task", session)
        assertNull(AiEduBrowserSessions.current.value)
    }

    @Test fun releasingAnOlderSourceStillRevokesItsLeaseWithoutClearingTheNewTask() = withSession { session, _, browser ->
        val floating = FrameLayout(browser.context)
        assertTrue(session.attach(floating))
        withSession { next, _, _ ->
            AiEduBrowserSessions.bind("next-task", next)
            AiEduBrowserSessions.release(browser)
            assertFalse(session.available)
            assertEquals(0, floating.childCount)
            assertSame(next, AiEduBrowserSessions.current.value?.session)
            assertEquals("next-task", AiEduBrowserSessions.current.value?.taskId)
            session.restore(floating)
            assertNull(browser.parent)
        }
    }

    private fun withSession(test: (AiEduBrowserSession, EduBrowserWebViewHost, TrackingWebView) -> Unit) {
        val browser = TrackingWebView(RuntimeEnvironment.getApplication()).apply { loadUrl("https://fixture.invalid/portal") }
        val home = EduBrowserWebViewHost(browser.context, browser)
        val session = checkNotNull(AiEduBrowserSessions.prepare(browser))
        AiEduBrowserSessions.bind("fixture", session)
        try { test(session, home, browser) } finally {
            AiEduBrowserSessions.release(browser)
            (browser.parent as? ViewGroup)?.removeView(browser)
            browser.destroy()
        }
    }

    private class TrackingWebView(app: Application) : WebView(app) {
        var loads = 0
        var destroys = 0
        override fun destroy() { destroys++; super.destroy() }
        override fun loadUrl(url: String) { loads++; super.loadUrl(url) }
    }
}
