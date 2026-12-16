package com.xiaomanjun.sleepdownschedule.feature.ai.files

import android.content.Context
import android.net.Uri
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.core.ai.normalizeAiImportMimeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

suspend fun loadAiImportFile(context: Context, uri: Uri): Result<AiImportFile> =
    withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val reportedMime = resolver.getType(uri)
            val metadata = runCatching {
                resolver.query(
                    uri,
                    arrayOf(
                        android.provider.OpenableColumns.DISPLAY_NAME,
                        android.provider.OpenableColumns.SIZE
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (!cursor.moveToFirst()) {
                        null
                    } else {
                        val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                        val displayName = if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                            cursor.getString(nameIndex)
                        } else {
                            null
                        }
                        val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                            cursor.getLong(sizeIndex)
                        } else {
                            null
                        }
                        displayName to size
                    }
                }
            }.getOrNull()
            val name = metadata?.first
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "schedule-file"
            val mime = normalizeAiImportMimeType(name, reportedMime)
            metadata?.second
                ?.takeIf { it >= 0 }
                ?.let { size ->
                    require(size <= MaxAiImportFileBytes) { "文件不能超过 20MB" }
                }
            val rawBytes = resolver.openInputStream(uri)
                ?.use { it.readBytesWithLimit(MaxAiImportFileBytes) }
                ?: error("无法读取文件")
            // Retain original image pixels for local detail tools; only the overview is compressed.
            AiImportFile(uri, name, mime, rawBytes)
        }
    }
