package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExprEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.nio.charset.Charset
import java.util.Locale
import java.util.concurrent.TimeUnit

class CampusHttpException(val status: Int, message: String) : IOException(message)

data class CampusHttpResult(
    val status: Int,
    val finalUrl: String,
    val bytes: ByteArray,
    val contentType: String,
)

/** In-memory-only Cookie jar for one campus pack session. Never persisted to disk. */
class CampusCookieJar : CookieJar {
    private val lock = Any()
    private val store = mutableListOf<Cookie>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            for (incoming in cookies) {
                store.removeAll { it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path }
                if (incoming.expiresAt > System.currentTimeMillis()) {
                    store.add(incoming)
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        val now = System.currentTimeMillis()
        store.removeAll { it.expiresAt <= now }
        store.filter { it.matches(url) }
    }

    fun headerFor(url: String): String {
        val parsed = url.toHttpUrlOrNull() ?: return ""
        val matching = loadForRequest(parsed)
        return matching.joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun snapshot(): List<Cookie> = synchronized(lock) { store.toList() }

    fun restore(cookies: List<Cookie>) = synchronized(lock) {
        store.clear()
        store.addAll(cookies)
    }

    fun clear() = synchronized(lock) { store.clear() }
}

/**
 * Pure HTTP transport for Campus Packs built on OkHttp 4.12.
 * Supports manual 3xx redirect chaining (up to 12 hops absorbing `Set-Cookie`),
 * response charset sniffing (UTF-8 / GBK / GB18030), and bounded body reads.
 */
class CampusHttpClient(
    connectTimeoutSeconds: Long = 20L,
    readTimeoutSeconds: Long = 20L,
    private val maxResponseBytes: Long = 8L * 1024L * 1024L,
) {
    private val baseClient = OkHttpClient.Builder()
        .connectTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
        .build()

    fun execute(
        method: String,
        url: String,
        headers: List<Pair<String, String>>,
        bodyBytes: ByteArray?,
        contentType: String?,
        cookieJar: CampusCookieJar,
        manualRedirect: Boolean,
        acceptHttpError: Boolean,
    ): CampusHttpResult {
        val origin = url.toHttpUrlOrNull() ?: throw IOException("请求地址无效")
        val explicitCookie = headers.firstOrNull { it.first.equals("Cookie", true) }?.second
        val client = baseClient.newBuilder()
            .cookieJar(cookieJar)
            .apply {
                // OkHttp's bridge replaces an explicit header once a response sets any cookie.
                // Preserve the pack's expression on its original origin only, also across redirects.
                if (explicitCookie != null) addNetworkInterceptor { chain ->
                    val request = chain.request()
                    val target = request.url
                    val value = if (target.scheme == origin.scheme && target.host == origin.host && target.port == origin.port) {
                        explicitCookie
                    } else cookieJar.headerFor(target.toString())
                    val builder = request.newBuilder().removeHeader("Cookie")
                    if (value.isNotBlank()) builder.header("Cookie", value)
                    chain.proceed(builder.build())
                }
            }
            .followRedirects(!manualRedirect)
            .followSslRedirects(!manualRedirect)
            .build()

        var currentUrl = origin
        var currentMethod = method.uppercase(Locale.ROOT)
        var currentBody = bodyBytes
        var currentContentType = contentType
        var hops = 0

        while (true) {
            val requestBuilder = Request.Builder().url(currentUrl)
            var hasUserAgent = false
            for ((name, value) in headers) {
                if (name.isBlank()) continue
                if (name.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
                requestBuilder.header(name, value)
            }
            if (!hasUserAgent) {
                requestBuilder.header("User-Agent", DefaultUserAgent)
            }
            val requestBody = when {
                currentMethod == "GET" || currentMethod == "HEAD" -> null
                currentBody != null -> currentBody.toRequestBody(currentContentType?.toMediaTypeOrNull())
                else -> ByteArray(0).toRequestBody(currentContentType?.toMediaTypeOrNull())
            }
            requestBuilder.method(currentMethod, requestBody)
            client.newCall(requestBuilder.build()).execute().use { response ->
                val status = response.code
                if (manualRedirect && status in RedirectStatuses) {
                    val location = response.header("Location") ?: throw IOException("重定向缺少 Location")
                    if (++hops > MaxRedirects) throw IOException("重定向次数过多")
                    currentUrl = currentUrl.resolve(location) ?: throw IOException("重定向地址无效")
                    if (status == 301 || status == 302 || status == 303 || (currentMethod != "GET" && currentMethod != "HEAD" && status !in 307..308)) {
                        currentMethod = "GET"
                        currentBody = null
                        currentContentType = null
                    }
                    return@use
                }
                val body = response.body
                val contentLength = body?.contentLength() ?: -1L
                if (contentLength > maxResponseBytes) throw IOException("响应内容超过大小限制")
                val bytes = body?.byteStream()?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        total += read
                        if (total > maxResponseBytes) throw IOException("响应内容超过大小限制")
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: ByteArray(0)
                if (!response.isSuccessful && !acceptHttpError) {
                    throw CampusHttpException(status, "请求失败：HTTP $status")
                }
                return CampusHttpResult(
                    status = status,
                    finalUrl = response.request.url.toString(),
                    bytes = bytes,
                    contentType = response.header("Content-Type").orEmpty(),
                )
            }
        }
    }

    companion object {
        private const val MaxRedirects = 12
        private const val DefaultUserAgent =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        private val RedirectStatuses = setOf(301, 302, 303, 307, 308)
        private val CharsetMetaRegex = Regex("(?i)charset\\s*=\\s*[\"']?([A-Za-z0-9_\\-]+)")
        private val json = Json { ignoreUnknownKeys = true }

        fun resolveCharset(explicit: String, contentType: String, bytes: ByteArray): Charset {
            val fromExplicit = explicit.trim().takeIf { it.isNotEmpty() }
            val fromHeader = CharsetMetaRegex.find(contentType)?.groupValues?.get(1)
            val fromBody = if (fromExplicit == null && fromHeader == null && bytes.isNotEmpty()) {
                val head = bytes.copyOf(minOf(bytes.size, 4096)).toString(Charsets.ISO_8859_1)
                CharsetMetaRegex.find(head)?.groupValues?.get(1)
            } else {
                null
            }
            val candidate = (fromExplicit ?: fromHeader ?: fromBody ?: "utf-8").lowercase(Locale.ROOT)
            val normalized = if (candidate in setOf("gbk", "gb2312", "gb18030", "x-gbk")) "GB18030" else candidate
            return runCatching { Charset.forName(normalized) }.getOrDefault(Charsets.UTF_8)
        }

        fun decodeBodyAsValue(bytes: ByteArray, raw: Boolean, charset: Charset): Any? {
            val text = bytes.toString(charset)
            if (raw) return text
            return runCatching { jsonElementToValue(json.parseToJsonElement(text)) }.getOrDefault(text)
        }

        fun valueToJsonString(value: Any?): String = valueToJsonElement(value).toString()

        private fun jsonElementToValue(element: JsonElement): Any? = when (element) {
            JsonNull -> null
            is JsonPrimitive -> when {
                element.isString -> element.content
                element.booleanOrNull != null -> element.booleanOrNull
                element.longOrNull != null -> element.longOrNull
                element.doubleOrNull != null -> element.doubleOrNull
                else -> element.content
            }
            is JsonArray -> element.map(::jsonElementToValue)
            is JsonObject -> LinkedHashMap<String, Any?>(element.size).also { out ->
                element.forEach { (k, v) -> out[k] = jsonElementToValue(v) }
            }
        }

        private fun valueToJsonElement(value: Any?): JsonElement = when (value) {
            null -> JsonNull
            is JsonElement -> value
            is Boolean -> JsonPrimitive(value)
            is Number -> JsonPrimitive(value)
            is String -> JsonPrimitive(value)
            is List<*> -> JsonArray(value.map(::valueToJsonElement))
            is Map<*, *> -> JsonObject(value.entries.associate { (k, v) ->
                CampusExprEngine.toText(k) to valueToJsonElement(v)
            })
            else -> JsonPrimitive(CampusExprEngine.toText(value))
        }
    }
}
