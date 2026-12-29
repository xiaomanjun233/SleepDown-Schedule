package com.xiaomanjun.sleepdownschedule.data.campus

/**
 * Shared synchronization lock for campus credential and cache storage, kept in its own leaf
 * file so CampusCredentialStore never depends upward on CampusCacheStore.
 */
internal object CampusStorageLock {
    val lock = Any()
}
