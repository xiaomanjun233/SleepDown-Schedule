package com.xiaomanjun.sleepdownschedule.app.ui

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizedAccentEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.data.preferences.VisualEffectsPreferences
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.platform.coloros.ProvideCouiMaterials

@Composable
internal fun ProvideVisualEffects(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val preferences = remember(context) { VisualEffectsPreferences.get(context) }
    val selected by preferences.mode.collectAsStateWithLifecycle()
    val personalizedAccentEnabled by preferences.personalizedAccentEnabled.collectAsStateWithLifecycle()
    val couiKitAvailable = Build.VERSION.SDK_INT >= 34
    // Old systems render the Compose edition without changing the saved selection.
    val effective = if (couiKitAvailable) selected else VisualEffectMode.LiquidGlass
    SideEffect { AppMaterialPreferences.syncVisualEffectMode(effective) }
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
        ProvideCouiMaterials(
            couiControlsEnabled = state.usesCouiControls,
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
