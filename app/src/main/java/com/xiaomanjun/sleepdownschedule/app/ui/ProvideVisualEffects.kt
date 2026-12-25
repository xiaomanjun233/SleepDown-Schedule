package com.xiaomanjun.sleepdownschedule.app.ui

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.xiaomanjun.sleepdownschedule.glow.CouiHomeMenuSurface
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.ControlMaterialRenderers
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalGlowControlMaterialRenderers
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalGlowMaterialSurfaceRenderer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.ProvideControlMaterials
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizedAccentEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.data.preferences.VisualEffectsPreferences
import com.xiaomanjun.sleepdownschedule.glow.glowRenderers
import com.xiaomanjun.sleepdownschedule.glow.rememberGlowCourseCardMode
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode

@Composable
internal fun ProvideVisualEffects(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val preferences = remember(context) { VisualEffectsPreferences.get(context) }
    val selected by preferences.mode.collectAsStateWithLifecycle()
    val personalizedAccentEnabled by preferences.personalizedAccentEnabled.collectAsStateWithLifecycle()
    val couiKitAvailable = VisualEffectMode.supportsGlow(Build.VERSION.SDK_INT)
    // Old systems render the Compose edition without changing the saved selection.
    val effective = selected.effectiveOn(Build.VERSION.SDK_INT)
    val state = remember(selected, effective, couiKitAvailable, preferences) {
        VisualEffectsState(
            selectedMode = selected,
            effectiveMode = effective,
            couiKitAvailable = couiKitAvailable,
        ) { mode -> preferences.select(mode) }
    }
    val visualBlur = !state.usesGlowMaterials || GlowMaterialPreferences.visualBlurEnabled
    val contourGlow = !state.usesGlowMaterials || GlowMaterialPreferences.contourGlowEnabled
    CompositionLocalProvider(
        LocalVisualEffects provides state,
        LocalPersonalizedAccentEnabled provides personalizedAccentEnabled,
        LocalCouiMaterialEnabled provides (visualBlur && Build.VERSION.SDK_INT >= 31),
        LocalCouiContourGlowEnabled provides contourGlow,
    ) {
        ProvideVisualMaterials(
            glowEnabled = state.usesGlowMaterials,
            content = {
                // Keep screen state mounted when switching the window source on or off.
                ProvideCouiMenuBackdrop(isolateContent = false, recordWhenIdle = false,
                    enabled = true) { source ->
                    Box(Modifier.fillMaxSize().then(source)) { content() }
                }
            },
        )
    }
}

/** Both modes use the same window. Dialogs can consume a Glow surface in either mode. */
@Composable
internal fun ProvideVisualMaterials(
    glowEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    val glow = if (Build.VERSION.SDK_INT >= VisualEffectMode.MinGlowApi) remember { glowRenderers() } else null
    val activeGlow = glow?.takeIf { glowEnabled }
    val renderers = activeGlow ?: remember {
        if (Build.VERSION.SDK_INT >= 31) ControlMaterialRenderers.LiquidGlass.copy(
            // Keep the Liquid host's original motion. Only replace the sampled menu background.
            menuSurface = { request, body -> CouiHomeMenuSurface(request.copy(motion = null), body) },
        ) else ControlMaterialRenderers.LiquidGlass
    }
    val courseMode = if (activeGlow != null) rememberGlowCourseCardMode() else null
    CompositionLocalProvider(
        LocalGlowMaterialSurfaceRenderer provides glow?.surface,
        LocalGlowControlMaterialRenderers provides glow,
    ) {
        ProvideControlMaterials(renderers, courseCardMode = courseMode, content = content)
    }
}
