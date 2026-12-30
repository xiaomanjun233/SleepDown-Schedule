package com.xiaomanjun.sleepdownschedule.glow

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeCourseCardMode

@Composable
internal fun rememberGlowCourseCardMode(): NativeCourseCardMode {
    val blurRadius = CouiCourseBlurRadiusPx
    val host = LocalContext.current.applicationContext
    val enabled = remember { mutableStateOf(true) }
    DisposableEffect(host) {
        GlowMaterialPreferences.reloadCourseCardMaterial(host)
        val unregister = GlowMaterialPreferences.observeCourseCardMaterial(host)
        onDispose { unregister() }
    }
    return remember(host, blurRadius) {
        NativeCourseCardMode(
            enabledState = enabled,
            onEnabledChange = {},
            tintState = GlowMaterialPreferences.courseTintStrengthState,
            blurScaleState = GlowMaterialPreferences.courseBlurScaleState,
            defaultBlurRadiusPx = blurRadius,
            onTintStrengthChange = { value, commit ->
                GlowMaterialPreferences.updateCourseTintStrength(host, value, commit)
            },
            onBlurRadiusScaleChange = { value, commit ->
                GlowMaterialPreferences.updateCourseBlurScale(host, value, commit)
            },
            onPreviewFinished = {
                GlowMaterialPreferences.reloadCourseCardMaterial(host)
            }
        )
    }
}
