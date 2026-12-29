package com.xiaomanjun.sleepdownschedule.feature.campus.session

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal val HttpUrl.origin: String get() = "$scheme://$host:$port"

/** In-memory-only Cookie jar for one campus pack session. Never persisted to disk. */
class CampusCookieJar : CookieJar {
    data class Entry(val origin: String, val cookie: Cookie)

    private val lock = Any()
    private val store = mutableListOf<Entry>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            for (incoming in cookies) {
                store.removeAll { (origin, cookie) ->
                    origin == url.origin && cookie.name == incoming.name &&
                        cookie.domain == incoming.domain && cookie.path == incoming.path
                }
                if (incoming.expiresAt > System.currentTimeMillis()) {
                    store.add(Entry(url.origin, incoming))
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        val now = System.currentTimeMillis()
        store.removeAll { it.cookie.expiresAt <= now }
        store.filter { it.origin == url.origin && it.cookie.matches(url) }
            .map { it.cookie }.sortedByDescending { it.path.length }
    }

    fun headerFor(url: String): String {
        val parsed = url.toHttpUrlOrNull() ?: return ""
        val matching = loadForRequest(parsed)
        return matching.joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun snapshot(): List<Entry> = synchronized(lock) { store.toList() }

    fun restore(cookies: List<Entry>) = synchronized(lock) {
        store.clear()
        store.addAll(cookies)
    }

    fun clear() = synchronized(lock) { store.clear() }
}
