package com.xiaomanjun.sleepdownschedule.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.icons.CouiIcons
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.ui.environment.LocalCouiSettingsEnabled

internal val LocalPopupUnderlayOwner = compositionLocalOf<Backdrop?> { null }

/** Business model for global cascading & dropdown menus backed by COUI-Kit Menu visuals. */
@Immutable
internal data class SleepDownLiquidMenuItem(
    val key: String,
    val text: String,
    val iconRes: Int? = null,
    val summary: String? = null,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val accent: Boolean = false,
    val children: List<SleepDownLiquidMenuItem> = emptyList(),
    val onClick: () -> Unit = {}
)

internal data class CouiPopupBackdropBinding(
    val source: CouiBackdrop?,
    val blurEnabled: Boolean,
    val needsSceneCapture: Boolean,
)

@Composable
internal fun rememberCouiPopupBackdropSource(backdrop: Backdrop?): CouiPopupBackdropBinding {
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials
    val owner = LocalPopupUnderlayOwner.current
    val windowBackdrop = rememberCouiWindowBackdrop()
    if (superPerformance || Build.VERSION.SDK_INT < 31 || backdrop == null) {
        return CouiPopupBackdropBinding(null, blurEnabled = false, needsSceneCapture = false)
    }
    val usesWindowUnderlay = backdrop === owner && windowBackdrop != null
    val source = if (usesWindowUnderlay) windowBackdrop else rememberCouiGlassBackdrop(backdrop)
    // In Glow mode follow the explicit in-app blur toggle (independent of page-level top-bar blur
    // flags); in LiquidGlass mode keep COUI Menu blur active on API 31+.
    val blurEnabled = if (usesGlow) GlowMaterialPreferences.visualBlurEnabled else true
    return CouiPopupBackdropBinding(
        source = source,
        blurEnabled = blurEnabled,
        needsSceneCapture = !usesWindowUnderlay,
    )
}

/**
 * The unified forward indicator every row uses when it opens a secondary surface. Rows that cannot
 * be a plain [SettingsNavigationRow] still reuse the current settings family's arrow.
 */
@Composable
internal fun SettingsForwardIndicator(modifier: Modifier = Modifier) {
    val dark = if (LocalCouiSettingsEnabled.current) com.itos.coui.theme.CouiTheme.isDark
    else MaterialTheme.colorScheme.background.luminance() < 0.5f
    CouiForwardIndicator(
        modifier = modifier,
        tint = ComposeColor(if (dark) 0x4DFFFFFF else 0x42000000),
    )
}

@Composable
internal fun CouiForwardIndicator(
    tint: ComposeColor,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    Icon(
        imageVector = CouiIcons.Next,
        contentDescription = contentDescription,
        modifier = modifier.size(width = 12.dp, height = 24.dp),
        tint = tint
    )
}
