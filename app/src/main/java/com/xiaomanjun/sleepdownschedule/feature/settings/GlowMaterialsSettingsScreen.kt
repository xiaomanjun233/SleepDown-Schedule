package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.model.AppThemeSlice
import com.xiaomanjun.sleepdownschedule.model.toSettingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import top.yukonga.miuix.kmp.squircle.squircleClip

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
                    title = "视觉模糊",
                    subtitle = "底栏、弹窗和卡片开启磨砂模糊，关闭后改为纯色显示",
                    checked = visualBlur,
                    backdrop = backdrop,
                    onCheckedChange = {
                        GlowMaterialPreferences.setVisualBlurEnabled(context, it)
                    }
                )
                SettingsDivider()
                SettingsToggleRow(
                    title = "流光轮廓",
                    subtitle = "为底栏、弹窗和按钮边缘增加柔和流光",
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

@Composable
private fun GlowMaterialsPreviewCard(
    darkTheme: Boolean,
    contourGlow: Boolean,
    modifier: Modifier = Modifier,
) {
    val previewRes = when {
        darkTheme && contourGlow -> R.drawable.glow_material_stroke_on_dark
        darkTheme -> R.drawable.glow_material_stroke_off_dark
        contourGlow -> R.drawable.glow_material_stroke_on_light
        else -> R.drawable.glow_material_stroke_off_light
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(174.dp)
            .squircleClip(20.dp)
            .semantics { contentDescription = "质感视效控件实时预览" },
    ) {
        Crossfade(
            targetState = previewRes,
            label = "glow-materials-preview"
        ) { drawableRes ->
            Image(
                painter = painterResource(drawableRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
