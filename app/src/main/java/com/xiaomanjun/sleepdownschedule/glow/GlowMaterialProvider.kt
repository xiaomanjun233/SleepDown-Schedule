package com.xiaomanjun.sleepdownschedule.glow

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalGlowControlMaterialRenderers
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.ProvideControlMaterials
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects

@Composable
internal fun ProvideGlowControlMaterialsIfAvailable(content: @Composable () -> Unit) {
    val glow = LocalGlowControlMaterialRenderers.current
    if (glow != null) {
        val usesGlow = LocalVisualEffects.current.usesGlowMaterials
        val blurAllowed = Build.VERSION.SDK_INT >= 31 &&
            !AppMaterialPreferences.effectiveSuperPerformance &&
            (!usesGlow || GlowMaterialPreferences.visualBlurEnabled)
        CompositionLocalProvider(LocalCouiMaterialEnabled provides blurAllowed) {
            ProvideControlMaterials(glow, content = content)
        }
    } else content()
}
