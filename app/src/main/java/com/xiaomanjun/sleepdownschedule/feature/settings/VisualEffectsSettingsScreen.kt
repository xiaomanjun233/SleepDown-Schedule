package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.DefaultHomeChromeBlurScale
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.VisualEffectsSettingsSlice
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.core.ui.controls.LiquidControlSlider
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.drawContinuousRoundRect
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.feature.home.ParallelHomeDock
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.adaptiveGlassStateFromLuminance
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.normalizedHomeChromeBlurScale
import kotlin.math.abs
import kotlin.math.pow
import top.yukonga.miuix.kmp.squircle.squircleClip

private const val HomeChromeBlurSliderAnchor = 0.5f
private const val HomeChromeBlurSliderSnapThreshold = 0.025f
private const val HomeChromeBlurSliderMaximum = 4f
private const val HomeChromeBlurUpperMidpoint = 2f

private fun anchoredHomeChromeBlurScale(value: Float): Float {
    val safe = normalizedHomeChromeBlurScale(value)
    return if (abs(safe - DefaultHomeChromeBlurScale) <= 0.04f) {
        DefaultHomeChromeBlurScale
    } else {
        safe
    }
}

/**
 * Keeps the existing visual midpoint and track proportions untouched. Only the value mapping is
 * segmented: 0%..50% = 0x..1x, 50%..75% = 1x..2x, 75%..100% = 2x..4x. The inverse below keeps
 * persisted values and the thumb position mutually stable.
 */
private fun homeChromeBlurScaleFromSlider(position: Float): Float {
    val safe = position.coerceIn(0f, 1f)
    return if (safe <= HomeChromeBlurSliderAnchor) {
        (safe / HomeChromeBlurSliderAnchor).pow(2.4f)
    } else {
        val progress = (safe - HomeChromeBlurSliderAnchor) / (1f - HomeChromeBlurSliderAnchor)
        if (progress <= 0.5f) {
            DefaultHomeChromeBlurScale +
                (HomeChromeBlurUpperMidpoint - DefaultHomeChromeBlurScale) * (progress / 0.5f)
        } else {
            HomeChromeBlurUpperMidpoint +
                (HomeChromeBlurSliderMaximum - HomeChromeBlurUpperMidpoint) *
                ((progress - 0.5f) / 0.5f)
        }
    }
}

private fun homeChromeBlurSliderFromScale(scale: Float): Float {
    val safe = normalizedHomeChromeBlurScale(scale)
    return if (safe <= DefaultHomeChromeBlurScale) {
        HomeChromeBlurSliderAnchor * safe.pow(1f / 2.4f)
    } else {
        val progress = if (safe <= HomeChromeBlurUpperMidpoint) {
            0.5f * ((safe - DefaultHomeChromeBlurScale) /
                (HomeChromeBlurUpperMidpoint - DefaultHomeChromeBlurScale)).coerceIn(0f, 1f)
        } else {
            0.5f + 0.5f * ((safe - HomeChromeBlurUpperMidpoint) /
                (HomeChromeBlurSliderMaximum - HomeChromeBlurUpperMidpoint)).coerceIn(0f, 1f)
        }
        HomeChromeBlurSliderAnchor +
            (1f - HomeChromeBlurSliderAnchor) * progress
    }
}

@Composable
fun VisualEffectsSettingsScreen(
    slice: VisualEffectsSettingsSlice,
    backdrop: Backdrop?,
    onUpdateBlurScale: (Float) -> Unit
) {
    val strings = LocalContext.current.resources
    val superPerformance = com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.isSuperPerformance
    val effects = LocalVisualEffects.current
    if (effects.usesGlowMaterials || superPerformance) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = if (effects.usesGlowMaterials) strings.getString(R.string.settings_detail_glow_active) else strings.getString(R.string.settings_detail_liquid_disabled),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    var previewBlurScale by remember(slice.scheduleId) {
        mutableFloatStateOf(normalizedHomeChromeBlurScale(slice.homeChromeBlurScale))
    }
    LaunchedEffect(slice.homeChromeBlurScale) {
        previewBlurScale = normalizedHomeChromeBlurScale(slice.homeChromeBlurScale)
    }

    val topPadding = detailContentTopPadding()
    val darkTheme = appUsesDarkTheme(slice.toThemeSlice())
    val previewConfig = slice.toPreviewConfig(previewBlurScale)

    SleepDownSecondaryPageList(
        modifier = Modifier.fillMaxSize(),
        contentTopPadding = topPadding + if (com.xiaomanjun.sleepdownschedule.BuildConfig.SLEEPDOWN_COUI_SETTINGS) 16.dp else 32.dp,
        contentBottomPadding = detailContentBottomPadding(),
        sectionSpacing = if (com.xiaomanjun.sleepdownschedule.BuildConfig.SLEEPDOWN_COUI_SETTINGS) 16.dp else 24.dp,
    ) {
        item(key = "liquid-glass-preview") {
            LiquidGlassDockPreview(
                config = previewConfig,
                darkTheme = darkTheme
            )
        }
        item(key = "liquid-glass-blur") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassBlurEndpointIcon(
                        filled = false,
                        modifier = Modifier.semantics { contentDescription = strings.getString(R.string.settings_detail_more_transparent) }
                    )
                    LiquidControlSlider(
                        value = homeChromeBlurSliderFromScale(previewBlurScale),
                        onValueChange = { position ->
                            val next = anchoredHomeChromeBlurScale(
                                homeChromeBlurScaleFromSlider(position)
                            )
                            previewBlurScale = next
                            onUpdateBlurScale(next)
                        },
                        onLiveValueChange = { position ->
                            previewBlurScale = anchoredHomeChromeBlurScale(
                                homeChromeBlurScaleFromSlider(position)
                            )
                        },
                        valueRange = 0f..1f,
                        snapValue = HomeChromeBlurSliderAnchor,
                        visibilityThreshold = HomeChromeBlurSliderSnapThreshold,
                        backdrop = backdrop,
                        modifier = Modifier.weight(1f)
                    )
                    GlassBlurEndpointIcon(
                        filled = true,
                        modifier = Modifier.semantics { contentDescription = strings.getString(R.string.settings_detail_more_blur) }
                    )
                }
                Text(
                    text = strings.getString(R.string.settings_detail_blur_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun GlassBlurEndpointIcon(
    filled: Boolean,
    modifier: Modifier = Modifier
) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = modifier.size(width = 30.dp, height = 24.dp)) {
        val strokeWidth = 1.6.dp.toPx()
        val radius = 5.dp.toPx()
        val panelSize = Size(width = size.width * 0.66f, height = size.height * 0.62f)
        val backOffset = Offset(x = 1.dp.toPx(), y = 2.dp.toPx())
        val frontOffset = Offset(x = size.width * 0.30f, y = size.height * 0.30f)
        if (filled) {
            drawContinuousRoundRect(
                color = color.copy(alpha = 0.42f),
                topLeft = backOffset,
                size = panelSize,
                cornerRadius = CornerRadius(radius)
            )
            drawContinuousRoundRect(
                color = color.copy(alpha = 0.82f),
                topLeft = frontOffset,
                size = panelSize,
                cornerRadius = CornerRadius(radius)
            )
        } else {
            drawContinuousRoundRect(
                color = color.copy(alpha = 0.60f),
                topLeft = backOffset,
                size = panelSize,
                cornerRadius = CornerRadius(radius),
                style = Stroke(strokeWidth)
            )
            drawContinuousRoundRect(
                color = color.copy(alpha = 0.86f),
                topLeft = frontOffset,
                size = panelSize,
                cornerRadius = CornerRadius(radius),
                style = Stroke(strokeWidth)
            )
        }
    }
}

@Composable
private fun LiquidGlassDockPreview(
    config: ScheduleConfigEntity,
    darkTheme: Boolean
) {
    val strings = androidx.compose.ui.platform.LocalContext.current.resources
    val previewBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Background,
        providerId = "liquid-glass-settings-preview"
    )
    val adaptiveGlass = remember(darkTheme) {
        adaptiveGlassStateFromLuminance(
            luminance = if (darkTheme) 0.28f else 0.72f,
            preferLightGlass = !darkTheme
        )
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val previewWidth = minOf(maxWidth, 560.dp)
        val previewHeight = (previewWidth * 0.905f).coerceIn(250.dp, 500.dp)
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(previewWidth)
                .height(previewHeight)
                .squircleClip(32.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassBackdropProducer(previewBackdrop)
            ) {
                Image(
                    painter = painterResource(
                        if (darkTheme) R.drawable.liquid_glass_preview_dark
                        else R.drawable.liquid_glass_preview_light
                    ),
                    contentDescription = strings.getString(R.string.settings_detail_glass_preview),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            CompositionLocalProvider(LocalAdaptiveGlass provides adaptiveGlass) {
                ParallelHomeDock(
                    selectedIndex = 0,
                    config = config,
                    backdrop = previewBackdrop,
                    onSelect = {},
                    onOpenMenu = { it.release() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}
