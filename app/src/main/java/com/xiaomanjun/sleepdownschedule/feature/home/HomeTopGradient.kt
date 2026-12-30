package com.xiaomanjun.sleepdownschedule.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.effects.blur
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeLightGlassGradientColor
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeTopOverlayHeight
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.core.wallpaper.homeFlatBackgroundColor
import com.xiaomanjun.sleepdownschedule.feature.home.day.WallpaperToneOverlay
import com.xiaomanjun.sleepdownschedule.feature.home.day.wallpaperGlassSamplingDim
import com.xiaomanjun.sleepdownschedule.feature.home.week.BoundlessWeekHeaderRowHeight
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.glass.ui.glassUsesLightStyle
import kotlinx.coroutines.flow.first
import com.xiaomanjun.sleepdownschedule.ui.layout.HomeAdaptiveMetrics

// Follow the actual header bottom with only a short fade into the course viewport.
internal fun boundlessHomeTopGradientHeight(metrics: HomeAdaptiveMetrics): Dp =
    metrics.safeTop + 66.dp + BoundlessWeekHeaderRowHeight + 12.dp

// Overlap threshold stays just above the initial day content start so resting pages stay clear.
internal fun dayHomeTopBarOverlapHeight(metrics: HomeAdaptiveMetrics): Dp =
    minOf(metrics.safeTop + 68.dp, metrics.dayContentTopPadding - 2.dp)
        .coerceAtLeast(metrics.safeTop + 36.dp)

// Visual gradient blur covers the full top bar plus a soft progressive tail into scrolled cards.
internal fun dayHomeTopGradientHeight(metrics: HomeAdaptiveMetrics): Dp =
    maxOf(metrics.safeTop + 66.dp + 24.dp, metrics.dayContentTopPadding + 16.dp)

internal fun dayHomeFullBlurHeight(metrics: HomeAdaptiveMetrics): Dp = metrics.safeTop + 56.dp

@Composable
fun HomeTopGradientBlur(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    height: Dp = HomeTopOverlayHeight,
    fullBlurHeight: Dp = 0.dp
) {
    val hasWallpaper = config.hasAnyWallpaper()
    val dark = appUsesDarkTheme(config)
    val lightGlass = glassUsesLightStyle(config)
    val tintColor = if (!hasWallpaper) {
        homeFlatBackgroundColor(dark)
    } else if (lightGlass) {
        HomeLightGlassGradientColor
    } else {
        ComposeColor(0xFF111111)
    }
    Box(modifier = modifier) {
        ProgressiveBackdropBlur(
            backdrop = backdrop,
            tintColor = tintColor,
            height = height,
            blurRadius = if (hasWallpaper) 7.dp else 11.dp,
            // With wallpaper, keep pure blur so the wallpaper is not washed out; without wallpaper,
            // blend smoothly into the flat page background just like the COUI top app bar.
            tintIntensity = if (hasWallpaper) 0f else if (dark) 0.86f else 0.90f,
            direction = ProgressiveBlurDirection.TopToBottom,
            // The progressive blur radius curve needs its own plateau; alpha-mask parameters alone do not
            // stop the blur radius from shrinking before the boundless weekday/date header.
            radiusFadeStart = (fullBlurHeight.value / height.value).coerceIn(0f, 0.95f),
            topMaskFadeStart = if (hasWallpaper) 0.85f else 0.62f,
            topMaskFadeEnd = 1f,
            topTintFadeStart = 0.40f,
            topTintFadeEnd = 1f,
            fallbackTintStops = if (hasWallpaper) {
                listOf(
                    0f to tintColor.copy(alpha = if (lightGlass) 0.12f else 0.16f),
                    0.6f to tintColor.copy(alpha = if (lightGlass) 0.05f else 0.07f),
                    1f to ComposeColor.Transparent
                )
            } else {
                listOf(
                    0f to tintColor.copy(alpha = 0.94f),
                    0.58f to tintColor.copy(alpha = 0.62f),
                    1f to ComposeColor.Transparent
                )
            }
        )
        // Wallpaper brightness: the backdrop sampled above already carries the glass sampling dim,
        // but the remainder dim (WallpaperToneOverlay) is kept outside the backdrop producers so
        // course cards stay bright. Re-apply that exact remainder inside the gradient zone so the
        // chrome does not read brighter ("发白") than the dimmed wallpaper around it.
        if (hasWallpaper) {
            val brightness = config.wallpaperBrightness.coerceIn(0.35f, 1f)
            val totalDim = (1f - brightness).coerceIn(0f, 0.65f)
            val samplingDim = wallpaperGlassSamplingDim(brightness)
            val remainderDim = if (samplingDim >= 0.999f) {
                0f
            } else {
                ((totalDim - samplingDim) / (1f - samplingDim)).coerceIn(0f, 0.65f)
            }
            if (remainderDim > 0.001f) {
                val dimColor = ComposeColor.Black.copy(alpha = remainderDim)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(height)
                        .drawBehind {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to dimColor,
                                    0.85f to dimColor.copy(alpha = dimColor.alpha * 0.6f),
                                    1f to ComposeColor.Transparent
                                )
                            )
                        }
                )
            }
        }
    }
}
