package com.xiaomanjun.sleepdownschedule.feature.campus.session

import kotlinx.coroutines.sync.Mutex

/**
 * Process-local in-memory session cache for authenticated campus packs.
 * Session keys include pack id, version and a fingerprint of the current configuration.
 */
class CampusSessionCache(
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    class CachedSession(
        val cookies: List<CampusCookieJar.Entry>,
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

    fun put(key: String, cookies: List<CampusCookieJar.Entry>, outputs: Map<String, Any?>, ttlMinutes: Int): CachedSession {
        val safeMinutes = ttlMinutes.coerceIn(1, 120)
        val session = CachedSession(cookies, LinkedHashMap(outputs), clockMillis() + safeMinutes * 60_000L)
        synchronized(lock) { sessions[key] = session }
        return session
    }

    fun invalidate(key: String, expired: CachedSession?) = synchronized(lock) {
        if (sessions[key] === expired) sessions.remove(key)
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
        /** Physically isolated cache for services with independent auth profiles. */
        val sharedServices: CampusSessionCache by lazy { CampusSessionCache() }
    }
}
