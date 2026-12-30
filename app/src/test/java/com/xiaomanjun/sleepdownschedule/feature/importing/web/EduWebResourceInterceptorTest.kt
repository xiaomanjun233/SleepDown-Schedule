package com.xiaomanjun.sleepdownschedule.feature.importing.web

import android.app.Application
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
class EduWebResourceInterceptorTest {
    private fun request(
        url: String,
        method: String = "GET",
        main: Boolean = true,
        headers: Map<String, String> = emptyMap()
    ) = object : WebResourceRequest {
        override fun getUrl() = Uri.parse(url)
        override fun isForMainFrame() = main
        override fun isRedirect() = false
        override fun hasGesture() = false
        override fun getMethod() = method
        override fun getRequestHeaders() = headers
    }

    private fun interceptor() = EduWebResourceInterceptor(
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build()
    )

    @Test fun brokenLoginPageCanReloadWithoutThePackageHeaderAndKeepSessionAndBrowserHeaders() {
        MockWebServer().use { server ->
            server.start()
            val url = server.url("/eams/loginExt.action").toString()
            val loader = interceptor()
            val headers = mapOf("X-Requested-With" to "com.xiaomanjun.sleepdownschedule",
                "Referer" to server.url("/").toString(), "Accept-Language" to "zh-CN", "Cookie" to "stale=1")
            assertNull(loader.intercept(request(url, headers = headers), "installed-webview"))
            assertEquals(0, server.requestCount)
            assertTrue(loader.policy.enable(url))
            CookieManager.getInstance().setCookie(url, "session=current; Path=/")
            server.enqueue(MockResponse().setHeader("Content-Type", "text/html; charset=UTF-8")
                .setHeader("Set-Cookie", "updated=1; Path=/")
                .setBody("<head><script src='/eams/jquery.js'></script></head><body>登录</body>"))
            val response = loader.intercept(request(url, headers = headers), "installed-webview")!!
            assertTrue(response.data.bufferedReader().use { it.readText() }.contains("<head>"))
            val sent = server.takeRequest()
            assertNull(sent.getHeader("X-Requested-With"))
            assertEquals("installed-webview", sent.getHeader("User-Agent"))
            assertEquals(headers["Referer"], sent.getHeader("Referer"))
            assertEquals("zh-CN", sent.getHeader("Accept-Language"))
            assertTrue(sent.getHeader("Cookie")!!.contains("session=current"))
            assertFalse(sent.getHeader("Cookie")!!.contains("stale"))
            assertTrue(CookieManager.getInstance().getCookie(url).contains("updated=1"))
            assertFalse(loader.policy.enable(url))
        }
    }

    @Test fun gzipScriptIsDecodedWithMatchingResponseHeaders() {
        MockWebServer().use { server ->
            server.start()
            val page = server.url("/eams/loginExt.action").toString()
            val loader = interceptor()
            loader.policy.recordNavigation(page, "GET")
            assertTrue(loader.policy.enable(page))
            val text = "window.jQuery = {}; // 中文"
            val compressed = ByteArrayOutputStream().apply {
                GZIPOutputStream(this).use { it.write(text.toByteArray()) }
            }.toByteArray()
            server.enqueue(MockResponse().setHeader("Content-Type", "text/javascript; charset=utf-8")
                .setHeader("Content-Encoding", "gzip").setBody(Buffer().write(compressed)))
            val response = loader.intercept(request(server.url("/jquery.js").toString(), main = false,
                headers = mapOf("Accept-Encoding" to "gzip, br", "Sec-Fetch-Dest" to "script")), "browser")!!
            assertEquals(text, response.data.bufferedReader().use { it.readText() })
            assertNull(response.responseHeaders.webHeader("Content-Encoding"))
            assertNull(response.responseHeaders.webHeader("Content-Length"))
            assertEquals("gzip", server.takeRequest().getHeader("Accept-Encoding"))
        }
    }

    @Test fun mainFrameRedirectReturnsAStubPageInsteadOfReplayingTheOriginalRequest() {
        MockWebServer().use { server ->
            server.start()
            val page = server.url("/eams/loginExt.action").toString()
            val loader = interceptor()
            loader.policy.recordNavigation(page, "GET")
            assertTrue(loader.policy.enable(page))
            server.enqueue(
                MockResponse().setResponseCode(302)
                    .setHeader("Set-Cookie", "sso_state=ok; Path=/")
                    .setHeader("Location", "https://sso.example/login")
            )
            val response = loader.intercept(request(page), "browser")!!
            assertEquals(200, response.statusCode)
            assertEquals("text/html", response.mimeType)
            val body = response.data.bufferedReader().use { it.readText() }
            assertTrue(
                body,
                body.contains("window.location.replace(${org.json.JSONObject.quote("https://sso.example/login")})")
            )
            assertEquals(1, server.requestCount)
            assertTrue(CookieManager.getInstance().getCookie(page).orEmpty().contains("sso_state=ok"))
        }
    }

    @Test fun subresourceRedirectFollowsSafelyAcrossOriginsWithoutLeakingHeaders() {
        MockWebServer().use { primary ->
            MockWebServer().use { cdn ->
                primary.start()
                cdn.start()
                val page = primary.url("/eams/login.action").toString()
                val script = primary.url("/eams/static/app.js").toString()
                val target = cdn.url("/assets/app.js").toString()
                val loader = interceptor()
                loader.policy.recordNavigation(page, "GET")
                assertTrue(loader.policy.enable(page))
                primary.enqueue(
                    MockResponse().setResponseCode(302)
                        .setHeader("Set-Cookie", "edge=1; Path=/")
                        .setHeader("Location", target)
                )
                cdn.enqueue(
                    MockResponse().setHeader("Content-Type", "application/javascript; charset=utf-8")
                        .setBody("window.ok = true;")
                )
                val response = loader.intercept(
                    request(
                        script,
                        main = false,
                        headers = mapOf("Sec-Fetch-Dest" to "script", "Referer" to page, "X-Custom" to "secret")
                    ),
                    "browser"
                )!!
                assertEquals(200, response.statusCode)
                assertEquals("window.ok = true;", response.data.bufferedReader().use { it.readText() })
                val cdnReq = cdn.takeRequest()
                assertNull(cdnReq.getHeader("Referer"))
                assertNull(cdnReq.getHeader("X-Custom"))
                assertTrue(CookieManager.getInstance().getCookie(page).orEmpty().contains("edge=1"))
            }
        }
    }

    @Test fun blankUserAgentPreservesRequestUserAgentWithoutSendingEmptyHeader() {
        MockWebServer().use { server ->
            server.start()
            val page = server.url("/eams/loginExt.action").toString()
            val loader = interceptor()
            loader.policy.recordNavigation(page, "GET")
            assertTrue(loader.policy.enable(page))
            server.enqueue(MockResponse().setHeader("Content-Type", "text/html").setBody("<html>ok</html>"))
            loader.intercept(request(page, headers = mapOf("User-Agent" to "request-ua")), "")!!
            assertEquals("request-ua", server.takeRequest().getHeader("User-Agent"))
        }
    }

    @Test fun oneTimeAndProtocolAuthCallbacksAreNeverForwardedOrReloaded() {
        val loader = interceptor()
        val urls = listOf(
            "https://portal.example.edu/login?ticket=ST-20261118",
            "https://cas.example.edu/cas/login?service=https%3A%2F%2Fportal.example.edu%2Flogin",
            "https://webvpn.example.edu/https/777264/cas/?service=https%3A%2F%2Fwebvpn.example.edu%2Flogin%3Fcas_login%3Dtrue",
            "https://webvpn.example.edu/https/777264/lyuapServer/login?service=https%3A%2F%2Fjw.example.edu%2Fsso",
            "https://sso.example.edu/tpass/login?service=https%3A%2F%2Fjw.example.edu%2Fsso",
            "https://iam.example.edu/esc-sso/login/page",
            "https://jw.example.edu/ucas-sso/login",
            "https://cas.example.edu/login?type=usernamepassword&service=https%3A%2F%2Fjw.example.edu%2Flogin",
            "https://portal.example.edu/callback?code=oauth-code&state=state1",
            "http://203.0.113.10:9527/#/authserver/login?redirect_uri=abc"
        )
        urls.forEach { authUrl ->
            loader.policy.recordNavigation(authUrl, "GET")
            assertFalse("canReload should be false for $authUrl", loader.policy.canReload(authUrl))
            assertFalse("enable should be false for $authUrl", loader.policy.enable(authUrl))
            assertNull("intercept should be null for $authUrl", loader.intercept(request(authUrl), "browser"))
        }
    }

    @Test fun postNavigationCannotBeForwardedOrAutomaticallyReplayedEvenAtTheSameUrl() {
        val loader = interceptor()
        val page = "https://school.example/login"
        loader.policy.recordNavigation(page, "GET")
        assertTrue(loader.policy.enable(page))
        assertNull(loader.intercept(request(page, method = "POST"), "browser"))
        assertFalse(loader.policy.canReload(page))
        assertFalse(loader.policy.enable(page))
    }
}
