package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.backdrops.LayerBackdrop
import com.sleepdown.backdrop.backdrops.MaterialBackdrop
import com.sleepdown.backdrop.backdrops.MaterialBackdropFilter
import com.xiaomanjun.sleepdownschedule.backdrop.CourseMaterialSampling
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalCourseBackdropFilter
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeCourseCardMode
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizationPreviewState
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperPixels
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperTexturePyramid
import com.xiaomanjun.sleepdownschedule.core.wallpaper.buildWallpaperTexturePyramid
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardGlassEffectFrame
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.SimpleCourseCardBlurMax
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** Resolve the prefix once for the entire timetable, including the Gaussian-only preference. */
@Composable
internal fun rememberCourseMaterialSampling(
    source: LayerBackdrop,
    config: ScheduleConfigEntity,
    quality: Float,
    pixels: State<WallpaperPixels?>,
    dark: Boolean,
    preview: PersonalizationPreviewState,
    samplingDim: () -> Float,
): CourseMaterialSampling {
    val nativeMode = LocalNativeCourseCardMode.current
    val nativeFilter = LocalCourseBackdropFilter.current
    val density = LocalDensity.current
    val blur = preview.cardBlur ?: config.courseCardBlur
    val glowBlurEnabled = com.itos.coui.theme.LocalCouiMaterialEnabled.current
    val recipe = when {
        !AppMaterialPreferences.effectivePolicy.denseMaterials || !config.hasAnyWallpaper() -> null
        nativeMode != null -> if (nativeMode.enabled && nativeFilter != null) {
            val radius = if (glowBlurEnabled) nativeMode.blurRadiusPx else 0f
            remember(nativeFilter, dark, radius) { MaterialBackdropFilter(radius, effect = nativeFilter(dark, radius)) }
        } else null
        config.courseCardGlassEnabled -> {
            val radiusPx = com.xiaomanjun.sleepdownschedule.glass.ui.GlassCourseBlurRadiusPx *
                (blur.coerceIn(0f, com.xiaomanjun.sleepdownschedule.model.LiquidCourseCardBlurMax) /
                    com.xiaomanjun.sleepdownschedule.model.LiquidCourseCardBlurMax) * quality
            MaterialBackdropFilter(radiusPx, vibrant = false)
        }
        config.courseCardGaussianBlurEnabled -> MaterialBackdropFilter(
            with(density) { (blur.coerceIn(0f, SimpleCourseCardBlurMax) * quality).dp.toPx() })
        else -> null
    }
    val filtered = remember(source) { MaterialBackdrop(source) }
    val pyramid = remember(source) { mutableStateOf<WallpaperTexturePyramid?>(null) }
    LaunchedEffect(pixels) {
        snapshotFlow { pixels.value?.bitmap }.collectLatest { bitmap ->
            pyramid.value = if (bitmap == null || Build.VERSION.SDK_INT < 33) null
                else withContext(Dispatchers.Default) { buildWallpaperTexturePyramid(bitmap) }
        }
    }
    val currentPixels = pixels.value
    val ready = currentPixels != null && currentPixels.previewBlur == null &&
        pyramid.value?.source === currentPixels.bitmap
    filtered.filter = recipe.takeUnless { ready && Build.VERSION.SDK_INT >= 33 }
    val radius = rememberUpdatedState(recipe?.radiusPx ?: 0f)
    val dim = rememberUpdatedState(samplingDim)
    return remember(filtered, pixels) {
        CourseMaterialSampling(filtered, pixels, pyramid, radius) { dim.value() }
    }
}
