package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import kotlinx.coroutines.sync.Mutex
import okhttp3.Cookie

/**
 * Process-local in-memory session cache for authenticated campus packs.
 * Keys use `packId + md5(credentials)` so plaintext passwords are never retained in cache keys.
 */
class CampusSessionCache(
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    class CachedSession(
        val cookies: List<Cookie>,
        val outputs: Map<String, Any?>,
        val expiresAtMillis: Long,
    )

    private val lock = Any()
    private val sessions = HashMap<String, CachedSession>()
    private val keyMutexes = HashMap<String, Mutex>()

    fun mutexFor(key: String): Mutex = synchronized(lock) {
        keyMutexes.getOrPut(key) { Mutex() }
    }

    fun getValid(key: String): CachedSession? = synchronized(lock) {
        val entry = sessions[key] ?: return null
        if (entry.expiresAtMillis <= clockMillis()) {
            sessions.remove(key)
            return null
        }
        return entry
    }

    fun put(key: String, cookies: List<Cookie>, outputs: Map<String, Any?>, ttlMinutes: Int) {
        val safeMinutes = ttlMinutes.coerceIn(1, 120)
        synchronized(lock) {
            sessions[key] = CachedSession(
                cookies = cookies,
                outputs = LinkedHashMap(outputs),
                expiresAtMillis = clockMillis() + safeMinutes * 60_000L,
            )
        }
    }

    fun invalidate(key: String) = synchronized(lock) {
        sessions.remove(key)
    }

    fun invalidatePack(packId: String) = synchronized(lock) {
        val prefix = "$packId:"
        sessions.keys.removeAll { it.startsWith(prefix) }
    }

    fun clearAll() = synchronized(lock) {
        sessions.clear()
    }

    companion object {
        val shared: CampusSessionCache by lazy { CampusSessionCache() }
    }
}
