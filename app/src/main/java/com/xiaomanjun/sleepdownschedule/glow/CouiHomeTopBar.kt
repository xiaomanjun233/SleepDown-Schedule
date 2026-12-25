package com.xiaomanjun.sleepdownschedule.glow

import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.topappbar.TopAppBarButton
import com.xiaomanjun.sleepdownschedule.backdrop.LocalHomeToolbarBackdrop
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeActionIconPainter
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialStyle

/** Set only inside the home top bar, so ordinary page icon buttons keep their existing route. */
internal val LocalCouiHomeTopBarActive = staticCompositionLocalOf { false }

/** 系统 Toolbar 按钮；与设置等页面的 40dp 表面及系统材质参数保持一致，仅在壁纸场景补充采样模糊。 */
@RequiresApi(34)
@Composable
internal fun CouiHomeIconButton(
    iconRes: Int,
    contentDescription: String,
    dark: Boolean,
    interactive: Boolean,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    enabled: Boolean,
) {
    val density = LocalDensity.current.density
    val contour = LocalCouiContourGlowEnabled.current
    val scheme = CouiTheme.colorSchemeFor(dark)
    val content = if (selected) MaterialTheme.colorScheme.primary else scheme.onSurface
    val homeStyle = LocalHomeMaterialStyle.current
    val homeHasWallpaper = homeStyle?.foreground != null
    val style = CouiTopAppBarButtonDefaults.style(dark).copy(
        contentColor = content,
        textStyle = rememberCouiTextStyle(CouiTextKind.TopBar),
        cursorColor = scheme.accent,
        material = { capsule ->
            val base = CouiTopAppBarButtonDefaults.systemMaterial(dark, capsule)
            if (homeHasWallpaper) {
                base.copy(
                    blurRadius = 20f,
                    sampleBrightness = homeStyle.sampleBrightness,
                )
            } else {
                base
            }
        },
        shadow = { capsule ->
            CouiTopAppBarButtonDefaults.shadow(dark, capsule, density, contour, alphaScale = 1f)
        },
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        TopAppBarButton(
            modifier = Modifier.size(40.dp),
            onClick = onClick,
            enabled = enabled && interactive,
            style = style,
            backdrop = checkNotNull(LocalHomeToolbarBackdrop.current),
        ) {
            Icon(
                homeActionIconPainter(iconRes),
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp),
                tint = if (enabled && interactive) content else content.copy(alpha = content.alpha * .38f),
            )
        }
    }
}
