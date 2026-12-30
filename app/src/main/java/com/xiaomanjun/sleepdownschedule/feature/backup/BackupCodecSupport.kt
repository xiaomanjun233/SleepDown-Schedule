package com.xiaomanjun.sleepdownschedule.feature.backup

import kotlinx.serialization.json.Json

class BackupCodecException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

object BackupCodecLimits {
    const val MAX_ARCHIVE_BYTES = 128L * 1024L * 1024L
    const val MAX_ENTRY_COUNT = 1024
    const val MAX_JSON_BYTES = 8L * 1024L * 1024L
    const val MAX_ASSET_BYTES = 32L * 1024L * 1024L
    const val MAX_TOTAL_UNCOMPRESSED_BYTES = 256L * 1024L * 1024L
    const val MAX_ASSET_COUNT = 256
    const val MAX_COMPRESSION_RATIO = 100L
    const val MAX_FIELD_LENGTH = 256
}

internal val BackupJson = Json {
    encodeDefaults = true
    explicitNulls = true
    ignoreUnknownKeys = true
    isLenient = false
    prettyPrint = false
}

internal fun invalidBackup(message: String): Nothing = throw BackupCodecException(message)
