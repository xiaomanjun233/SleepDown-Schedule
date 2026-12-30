package com.xiaomanjun.sleepdownschedule.core.wallpaper

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.model.DefaultCourseCardPalette
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import java.util.LinkedHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class HomeWallpaperImages(
    val source: Bitmap?,
    val reducedSource: Bitmap?,
    val blurredSource: Bitmap?,
    val blurBucket: Int,
    val representativeColors: List<Long> = DefaultCourseCardPalette,
    val readabilityBitmap: Bitmap? = null,
    val renderKey: String = ""
)

private data class WallpaperSourceImages(
    val source: Bitmap,
    val reducedSource: Bitmap?,
    val representativeColors: List<Long>,
    val readabilityBitmap: Bitmap?
)

private val wallpaperSourceCache = object : LinkedHashMap<String, WallpaperSourceImages>(6, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WallpaperSourceImages>?): Boolean = size > 3
}

private val wallpaperRenderCache = object : LinkedHashMap<String, HomeWallpaperImages>(8, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HomeWallpaperImages>?): Boolean = size > 4
}

@Suppress("DEPRECATION")
internal fun shouldClearHomeWallpaperCaches(trimLevel: Int): Boolean =
    trimLevel >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW

fun clearHomeWallpaperCaches() {
    synchronized(wallpaperSourceCache) {
        wallpaperSourceCache.clear()
    }
    synchronized(wallpaperRenderCache) {
        wallpaperRenderCache.clear()
    }
}

private fun HomeWallpaperImages.prepareToDraw() = apply {
    source?.prepareToDraw()
    reducedSource?.prepareToDraw()
    blurredSource?.prepareToDraw()
    readabilityBitmap?.prepareToDraw()
}

fun homeWallpaperRenderKey(
    config: ScheduleConfigEntity,
    useDarkDefaultWallpaper: Boolean
): String {
    val sourceKey = "${config.wallpaperUri.orEmpty()}|$useDarkDefaultWallpaper"
    return "$sourceKey|blur=${bucketWallpaperBlur(config.wallpaperBlur)}"
}

@Composable
fun rememberHomeWallpaperImages(
    config: ScheduleConfigEntity,
    useDarkDefaultWallpaper: Boolean
): State<HomeWallpaperImages> {
    val context = LocalContext.current.applicationContext
    val blurBucket = bucketWallpaperBlur(config.wallpaperBlur)
    val sourceKey = remember(config.wallpaperUri, useDarkDefaultWallpaper) {
        "${config.wallpaperUri.orEmpty()}|$useDarkDefaultWallpaper"
    }
    val renderKey = remember(sourceKey, blurBucket) {
        homeWallpaperRenderKey(config, useDarkDefaultWallpaper)
    }
    val explicitNoWallpaper = config.wallpaperUri.isNullOrBlank()
    // Keep the last rendered image while only the blur bucket is changing. Keying
    // this state by renderKey used to replace it with an empty bitmap for one frame,
    // which was visible as a flash whenever the blur slider crossed an integer.
    val images = remember {
        mutableStateOf(
            if (explicitNoWallpaper) {
                HomeWallpaperImages(null, null, null, blurBucket, renderKey = renderKey)
            } else {
                synchronized(wallpaperRenderCache) {
                    wallpaperRenderCache[renderKey] ?: HomeWallpaperImages(null, null, null, blurBucket)
                }
            }
        )
    }
    LaunchedEffect(renderKey) {
        if (explicitNoWallpaper) {
            val noWallpaper = HomeWallpaperImages(
                source = null,
                reducedSource = null,
                blurredSource = null,
                blurBucket = blurBucket,
                representativeColors = DefaultCourseCardPalette,
                readabilityBitmap = null,
                renderKey = renderKey
            )
            synchronized(wallpaperRenderCache) { wallpaperRenderCache[renderKey] = noWallpaper }
            images.value = noWallpaper
            return@LaunchedEffect
        }
        val cached = synchronized(wallpaperRenderCache) { wallpaperRenderCache[renderKey] }
        if (cached != null) {
            images.value = cached
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val cachedSource = synchronized(wallpaperSourceCache) { wallpaperSourceCache[sourceKey] }
                val sourceEntry = cachedSource ?: loadWallpaperBitmap(context, config, useDarkDefaultWallpaper)?.let { source ->
                    WallpaperSourceImages(
                        source = source,
                        reducedSource = createReducedWallpaperBitmap(source),
                        representativeColors = extractRepresentativeWallpaperColors(source),
                        readabilityBitmap = createWallpaperReadabilityBitmap(source)
                    ).also { entry ->
                        synchronized(wallpaperSourceCache) { wallpaperSourceCache[sourceKey] = entry }
                    }
                }
                val blurredSource = createBlurredWallpaperBitmap(sourceEntry?.source, blurBucket)
                HomeWallpaperImages(
                    source = sourceEntry?.source,
                    reducedSource = sourceEntry?.reducedSource,
                    blurredSource = blurredSource,
                    blurBucket = blurBucket,
                    representativeColors = sourceEntry?.representativeColors ?: DefaultCourseCardPalette,
                    readabilityBitmap = if (blurredSource != null) createWallpaperReadabilityBitmap(blurredSource)
                        else sourceEntry?.readabilityBitmap,
                    renderKey = renderKey
                ).prepareToDraw()
            }.getOrElse {
                // Mark this key as completed even when a persisted URI is no longer
                // readable, so the first-draw gate can reveal the normal fallback.
                HomeWallpaperImages(
                    source = null,
                    reducedSource = null,
                    blurredSource = null,
                    blurBucket = blurBucket,
                    renderKey = renderKey
                )
            }
        }
        synchronized(wallpaperRenderCache) { wallpaperRenderCache[renderKey] = loaded }
        images.value = loaded
    }
    return images
}

fun bucketWallpaperBlur(blur: Float): Int {
    val clampedBlur = blur.coerceIn(0f, WallpaperBlurMaxDp)
    return clampedBlur.roundToInt()
}
