package com.itos.coui.effect

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.itos.coui.theme.LocalCouiMaterialEnabled

internal data class CouiMaterialSettings(val blur: Boolean, val stroke: Boolean)

@Composable
internal fun rememberCouiMaterialSettings(): CouiMaterialSettings {
    // 由宿主统一提供用户选择，省电模式和厂商的系统材质策略不覆盖应用设置。
    val blur = LocalCouiMaterialEnabled.current
    val contourGlow = LocalCouiContourGlowEnabled.current
    val stroke = blur && contourGlow
    return remember(blur, stroke) { CouiMaterialSettings(blur, stroke) }
}
