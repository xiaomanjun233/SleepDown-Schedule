package com.xiaomanjun.sleepdownschedule.ui.festive

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.xiaomanjun.sleepdownschedule.model.festive.ActiveFestiveTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Provides the currently active festive theme across Home, DayAgentCard, and Docks without
 * threading parameters through intermediate feature layers. Null when disabled or outside holidays.
 */
val LocalActiveFestiveTheme = compositionLocalOf<ActiveFestiveTheme?> { null }

private object FestiveBitmapCache {
    private const val MaxEntries = 16
    private val cache = object : LruCache<String, ImageBitmap>(MaxEntries) {}

    @Synchronized
    fun get(key: String): ImageBitmap? = cache.get(key)

    @Synchronized
    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }
}

@Composable
internal fun rememberFestiveImageBitmap(filePath: String?): ImageBitmap? {
    if (filePath.isNullOrBlank()) return null
    val initial = remember(filePath) { FestiveBitmapCache.get(filePath) }
    var bitmap by remember(filePath) { mutableStateOf(initial) }
    LaunchedEffect(filePath) {
        if (bitmap != null) return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                if (!file.isFile || file.length() <= 0L) return@runCatching null
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            }.getOrNull()
        }
        if (decoded != null) {
            FestiveBitmapCache.put(filePath, decoded)
            bitmap = decoded
        }
    }
    return bitmap
}
