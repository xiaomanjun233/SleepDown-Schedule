package com.itos.coui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.isSpecified
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.CouiSpotlightTouch
import com.itos.coui.motion.CouiTouchMotion
import com.itos.coui.motion.rememberCouiTouchMotion

/** 仅复用 Menu 的外壳，宿主负责显示周期、几何动画和选项交互。源必须在浮层之外录制。 */
@Composable
fun CouiMenuSurface(
    backdrop: CouiBackdrop?,
    dark: Boolean,
    modifier: Modifier = Modifier,
    touchMotion: CouiTouchMotion = rememberCouiTouchMotion(false),
    interactive: Boolean = true,
    externalTouch: (() -> CouiSpotlightTouch)? = null,
    blurOverride: Boolean? = null,
    content: @Composable () -> Unit = {},
) {
    val style = CouiMenuDefaults.style(dark)
    CompositionLocalProvider(LocalCouiMenuStyle provides style) {
        val surface = if (backdrop == null) {
            Modifier.background(style.colors.container, style.shape)
        } else {
            val material = couiMenuMaterial(
                backdrop = backdrop,
                shape = style.shape,
                interactive = interactive,
                motion = remember { CouiMenuMotion(stationary = true) },
                touchMotion = touchMotion,
                themeTintEnabled = style.themeTint.isSpecified && style.themeTint.alpha > 0f,
                externalTouch = externalTouch,
                blurOverride = blurOverride,
            )
            material.drawing.then(material.input)
        }
        Box(modifier.then(surface), propagateMinConstraints = true) { content() }
    }
}
