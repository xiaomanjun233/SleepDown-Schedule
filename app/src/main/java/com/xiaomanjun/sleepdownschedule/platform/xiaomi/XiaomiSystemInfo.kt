package com.xiaomanjun.sleepdownschedule.platform.xiaomi

import android.os.Build

/** Device brand and HyperOS major-version helpers for Xiaomi-specific system integration. */
object XiaomiSystemInfo {
    private val xiaomiBrands = setOf("xiaomi", "redmi", "poco")
    private val hyperOsVersionRegex = Regex("^OS(\\d+)(?:\\.|$)", RegexOption.IGNORE_CASE)

    fun isXiaomiDevice(manufacturer: String, brand: String): Boolean =
        manufacturer.lowercase(java.util.Locale.ROOT) in xiaomiBrands ||
            brand.lowercase(java.util.Locale.ROOT) in xiaomiBrands

    fun isHyperOs4OrLater(versionCodeRaw: String?, versionName: String?): Boolean {
        val code = versionCodeRaw?.trim()?.toIntOrNull()
        if (code != null && code >= 4) return true
        val major = versionName?.trim()?.let { hyperOsVersionRegex.find(it)?.groupValues?.getOrNull(1) }
            ?.toIntOrNull()
        return major != null && major >= 4
    }

    fun readSystemProperty(key: String): String? = runCatching {
        val systemProperties = Class.forName("android.os.SystemProperties")
        val method = systemProperties.getMethod("get", String::class.java, String::class.java)
        (method.invoke(null, key, "") as? String)?.trim()?.takeIf(String::isNotEmpty)
    }.getOrNull()

    fun isCurrentXiaomiDevice(): Boolean =
        isXiaomiDevice(Build.MANUFACTURER.orEmpty(), Build.BRAND.orEmpty())

    fun isCurrentXiaomiHyperOs4OrLater(): Boolean =
        isCurrentXiaomiDevice() && isHyperOs4OrLater(
            versionCodeRaw = readSystemProperty("ro.mi.os.version.code"),
            versionName = readSystemProperty("ro.mi.os.version.name")
        )
}
