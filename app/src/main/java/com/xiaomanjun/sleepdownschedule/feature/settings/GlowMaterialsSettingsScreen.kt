package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.model.AppThemeSlice
import com.xiaomanjun.sleepdownschedule.model.toSettingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import androidx.compose.ui.draw.clip
import com.itos.coui.shape.CouiShape
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow

/** 凝光视效设置页，独立控制视觉模糊与流光轮廓。 */
@Composable
fun GlowMaterialsSettingsScreen(
    theme: AppThemeSlice,
    backdrop: Backdrop?,
) {
    val context = LocalContext.current
    val topPadding = detailContentTopPadding()
    val visualConfig = settingsVisualConfig(theme.toSettingsVisualConfig())
    val darkTheme = appUsesDarkTheme(theme)
    val visualBlur = GlowMaterialPreferences.visualBlurEnabled
    val contourGlow = GlowMaterialPreferences.contourGlowEnabled

    SleepDownSecondaryPageList(
        contentTopPadding = topPadding,
        contentBottomPadding = detailContentBottomPadding(),
        sectionSpacing = 12.dp,
    ) {
        item(key = "glow-visual-and-contour") {
            SettingsGroup(
                backdrop = backdrop,
                config = visualConfig,
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsToggleRow(
                    title = context.getString(R.string.settings_detail_visual_blur),
                    subtitle = context.getString(R.string.settings_detail_visual_blur_summary),
                    checked = visualBlur,
                    backdrop = backdrop,
                    onCheckedChange = {
                        GlowMaterialPreferences.setVisualBlurEnabled(context, it)
                    }
                )
                SettingsDivider()
                SettingsToggleRow(
                    title = context.getString(R.string.settings_detail_contour_glow),
                    subtitle = context.getString(R.string.settings_detail_contour_glow_summary),
                    checked = contourGlow,
                    backdrop = backdrop,
                    onCheckedChange = {
                        GlowMaterialPreferences.setContourGlowEnabled(context, it)
                    }
                )
                GlowMaterialsPreviewCard(
                    darkTheme = darkTheme,
                    contourGlow = contourGlow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp)
                )
            }
        }
    }
}

internal const val GlowPreviewBaseWidthPx = 1884f
internal const val GlowPreviewBaseHeightPx = 522f
internal const val GlowPreviewOverlayLeftPx = 552f
internal const val GlowPreviewOverlayTopPx = 76f
internal const val GlowPreviewOverlayWidthPx = 780f
internal const val GlowPreviewOverlayHeightPx = 372f

internal data class GlowPreviewLayout(
    val baseLeftPx: Float,
    val baseTopPx: Float,
    val baseWidthPx: Float,
    val baseHeightPx: Float,
    val overlayLeftPx: Float,
    val overlayTopPx: Float,
    val overlayWidthPx: Float,
    val overlayHeightPx: Float,
)

/**
 * Computes subpixel-identical ContentScale.Crop coordinates for the shared 1884x522 glow base
 * image and its centered 780x372 contour-glow overlay layer (N16).
 */
internal fun computeGlowPreviewLayout(
    containerWidthPx: Float,
    containerHeightPx: Float,
): GlowPreviewLayout {
    if (containerWidthPx <= 0f || containerHeightPx <= 0f) {
        return GlowPreviewLayout(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    }
    val scale = maxOf(
        containerWidthPx / GlowPreviewBaseWidthPx,
        containerHeightPx / GlowPreviewBaseHeightPx,
    )
    val baseWidth = GlowPreviewBaseWidthPx * scale
    val baseHeight = GlowPreviewBaseHeightPx * scale
    val baseLeft = (containerWidthPx - baseWidth) / 2f
    val baseTop = (containerHeightPx - baseHeight) / 2f
    return GlowPreviewLayout(
        baseLeftPx = baseLeft,
        baseTopPx = baseTop,
        baseWidthPx = baseWidth,
        baseHeightPx = baseHeight,
        overlayLeftPx = baseLeft + GlowPreviewOverlayLeftPx * scale,
        overlayTopPx = baseTop + GlowPreviewOverlayTopPx * scale,
        overlayWidthPx = GlowPreviewOverlayWidthPx * scale,
        overlayHeightPx = GlowPreviewOverlayHeightPx * scale,
    )
}

@Composable
private fun GlowMaterialsPreviewCard(
    darkTheme: Boolean,
    contourGlow: Boolean,
    modifier: Modifier = Modifier,
) {
    val previewDescription = stringResource(R.string.settings_detail_material_preview)
    val strokeAlpha by animateFloatAsState(
        targetValue = if (contourGlow) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "glow-materials-stroke-alpha",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(174.dp)
            .clip(CouiShape(20.dp))
            .semantics { contentDescription = previewDescription },
    ) {
        Crossfade(
            targetState = darkTheme,
            label = "glow-materials-preview-theme",
        ) { isDark ->
            val basePainter = painterResource(
                if (isDark) R.drawable.glow_material_stroke_off_dark
                else R.drawable.glow_material_stroke_off_light,
            )
            val overlayPainter = painterResource(
                if (isDark) R.drawable.glow_material_stroke_overlay_dark
                else R.drawable.glow_material_stroke_overlay_light,
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val layout = computeGlowPreviewLayout(size.width, size.height)
                with(basePainter) {
                    translate(left = layout.baseLeftPx, top = layout.baseTopPx) {
                        draw(size = Size(layout.baseWidthPx, layout.baseHeightPx))
                    }
                }
                if (strokeAlpha > 0.001f) {
                    with(overlayPainter) {
                        translate(left = layout.overlayLeftPx, top = layout.overlayTopPx) {
                            draw(
                                size = Size(layout.overlayWidthPx, layout.overlayHeightPx),
                                alpha = strokeAlpha,
                            )
                        }
                    }
                }
            }
        }
    }
}
