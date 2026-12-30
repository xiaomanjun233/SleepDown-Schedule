package com.xiaomanjun.sleepdownschedule.feature.importing.web

import android.content.Context
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal fun Map<String, String>.webHeader(name: String): String? =
    entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

internal fun isEduStyleOrScript(url: String, headers: Map<String, String>): Boolean {
    val destination = headers.webHeader("Sec-Fetch-Dest")?.lowercase(Locale.ROOT)
    if (destination != null) return destination == "script" || destination == "style"
    val path = runCatching { URI(url).path.orEmpty().lowercase(Locale.ROOT) }.getOrDefault("")
    return path.endsWith(".js") || path.endsWith(".css")
}

/** One browser window's recovery state; never replay a form submission or persist a guess. */
internal class EduWebResourcePolicy {
    private data class Navigation(val url: String, val method: String)
    @Volatile private var navigation: Navigation? = null
    @Volatile private var closed = false
    private val origins = ConcurrentHashMap.newKeySet<String>()

    fun recordNavigation(url: String, method: String) {
        if (!closed) navigation = Navigation(url.substringBefore('#'), method)
    }

    fun canReload(url: String): Boolean {
        val current = navigation ?: return false
        return !closed && current.method.equals("GET", true) && current.url == url.substringBefore('#') &&
            !eduWebIsTransientAuthUrl(url)
    }

    fun enable(url: String): Boolean = canReload(url) &&
        eduWebOrigin(url)?.let(origins::add) == true

    fun shouldForward(url: String, method: String, mainFrame: Boolean, headers: Map<String, String>): Boolean {
        if (closed || method.uppercase(Locale.ROOT) !in setOf("GET", "HEAD")) return false
        // 认证回跳全程交给 Chromium：WebResourceResponse 表达不了 3xx，主框架一旦转发就只能
        // 返回 null 让 WebView 重发原地址，ticket / code 会被消费两次。
        if (eduWebIsTransientAuthUrl(url)) return false
        val origin = eduWebOrigin(url) ?: return false
        if (origin !in origins || headers.webHeader("Range") != null) return false
        if (mainFrame) return true
        if (headers.webHeader("X-Requested-With").equals("XMLHttpRequest", true)) return false
        // Keep cookies, CORS, downloads and streaming in Chromium. Only same-origin display
        // resources use the recovery transport; the main document's origin is checked too.
        if (eduWebOrigin(navigation?.url) != eduWebOrigin(url)) return false
        return when (headers.webHeader("Sec-Fetch-Dest")?.lowercase(Locale.ROOT)) {
            "script", "style", "image", "font" -> true
            null -> isEduStyleOrScript(url, headers)
            else -> false
        }
    }

    fun close() {
        closed = true
        navigation = null
        origins.clear()
    }
}

/** Opt-in resource forwarding, scoped to this window and read-only requests. */
internal class EduWebResourceInterceptor(
    private val client: OkHttpClient,
    private val cookies: CookieManager = CookieManager.getInstance(),
    val policy: EduWebResourcePolicy = EduWebResourcePolicy()
) {
    fun intercept(request: WebResourceRequest, userAgent: String): WebResourceResponse? {
        val url = request.url.toString()
        if (request.isForMainFrame) policy.recordNavigation(url, request.method)
        val forward = policy.shouldForward(url, request.method, request.isForMainFrame, request.requestHeaders)
        if (request.isForMainFrame) {
            Log.i("EduNav", "policy forward=$forward transient=${eduWebIsTransientAuthUrl(url)}")
        }
        if (!forward) return null
        val initialOrigin = eduWebOrigin(url)
        var currentUrl = url
        var currentHeaders = request.requestHeaders
        var hops = 0
        try {
            while (true) {
                val builder = Request.Builder().url(currentUrl).method(request.method, null)
                currentHeaders.forEach { (name, value) ->
                    if (name.lowercase(Locale.ROOT) !in OmittedHeaders) builder.header(name, value)
                }
                if (userAgent.isNotBlank()) builder.header("User-Agent", userAgent)
                cookies.getCookie(currentUrl)?.takeIf(String::isNotBlank)?.let { builder.header("Cookie", it) }
                val response = client.newCall(builder.build()).execute()
                val status = response.code
                if (request.isForMainFrame) {
                    Log.i("EduNav", "forwarded status=$status location=${eduWebLogUrl(response.header("Location"))}")
                }
                val updatedCookies = response.headers.values("Set-Cookie")
                commitCookies(currentUrl, updatedCookies)
                // WebResourceResponse 表达不了重定向。主框架改用回跳桩页，让 Chromium 直接请求 Location，
                // 避免二次消费一次性凭证；子资源在安全前提下逐跳跟随，避免退回 Chromium 重新触发拦截。
                val disposition = response.header("Content-Disposition")
                if (status in 300..399 && disposition == null) {
                    val destination = response.header("Location")
                        ?.let { response.request.url.resolve(it)?.toString() }
                        ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                    if (destination != null && request.isForMainFrame) {
                        response.close()
                        return redirectStub(destination)
                    }
                    val downgrade = currentUrl.startsWith("https://", true) && destination?.startsWith("http://", true) == true
                    if (destination != null && !request.isForMainFrame && !downgrade &&
                        !eduWebIsTransientAuthUrl(destination) && ++hops <= MaxSubresourceRedirects
                    ) {
                        response.close()
                        // Cross-origin redirects must not carry the original origin's headers.
                        if (eduWebOrigin(destination) != initialOrigin) currentHeaders = emptyMap()
                        currentUrl = destination
                        continue
                    }
                }
                if (status in 300..399 || disposition?.contains("attachment", ignoreCase = true) == true) {
                    response.close()
                    return null
                }
                val body = response.body ?: run { response.close(); return null }
                val type = body.contentType()
                val headers = response.headers.toMultimap()
                    .filterKeys { !it.equals("Set-Cookie", true) }
                    .mapValues { it.value.joinToString(", ") }
                // OkHttp handles gzip and removes its encoding/length headers together.
                // Closing this stream also closes the response body and releases the connection.
                return WebResourceResponse(
                    type?.let { "${it.type}/${it.subtype}" } ?: "application/octet-stream",
                    type?.charset()?.name(), response.code, response.message.ifBlank { "OK" },
                    headers, body.byteStream()
                )
            }
        } catch (_: java.io.IOException) {
            // Only GET/HEAD reach here; the native request can safely handle transport errors.
            return null
        }
    }

    private fun commitCookies(url: String, setCookieHeaders: List<String>) {
        if (setCookieHeaders.isEmpty()) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            setCookieHeaders.forEach { cookies.setCookie(url, it) }
            cookies.flush()
            return
        }
        val latch = CountDownLatch(setCookieHeaders.size)
        setCookieHeaders.forEach { header ->
            cookies.setCookie(url, header) { latch.countDown() }
        }
        runCatching { latch.await(500, TimeUnit.MILLISECONDS) }
        cookies.flush()
    }

    /** 200 的本地跳转页：不重发被转发请求的地址，避免一次性凭证被二次消费。 */
    private fun redirectStub(destination: String): WebResourceResponse {
        val html = "<html><script>window.location.replace(${JSONObject.quote(destination)});</script></html>"
        return WebResourceResponse(
            "text/html", "UTF-8", 200, "OK", mapOf("Cache-Control" to "no-store"),
            html.byteInputStream(Charsets.UTF_8)
        )
    }

    companion object {
        private const val MaxSubresourceRedirects = 6
        private val OmittedHeaders = setOf(
            "x-requested-with", "x-webview-post-id", "accept-encoding", "content-length", "cookie", "host"
        )
        @Volatile private var sharedClient: OkHttpClient? = null

        fun create(context: Context, cookies: CookieManager): EduWebResourceInterceptor {
            val client = sharedClient ?: synchronized(this) {
                sharedClient ?: OkHttpClient.Builder()
                    .followRedirects(false).followSslRedirects(false)
                    .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
                    .cache(Cache(File(context.applicationContext.cacheDir, "edu-web-resources"), 32L * 1024 * 1024))
                    .build().also { sharedClient = it }
            }
            // Never use a response cached by the auto-refresh browser in the standalone profile.
            val profileClient = if (cookies === CookieManager.getInstance()) client
                else client.newBuilder().cache(null).build()
            return EduWebResourceInterceptor(profileClient, cookies)
        }
    }
}
