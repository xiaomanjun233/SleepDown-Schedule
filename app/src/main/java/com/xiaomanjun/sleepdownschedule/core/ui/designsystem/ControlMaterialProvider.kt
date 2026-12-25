package com.xiaomanjun.sleepdownschedule.core.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import com.xiaomanjun.sleepdownschedule.core.ui.material.HomeMaterialControls
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialControls

/** Capsule materials must not sample through their own dialog window. */
internal val LocalControlDialogSurface = compositionLocalOf { false }

/** An absent capability leaves the existing Compose control in charge of rendering and input. */
@Immutable
internal data class ControlMaterialRenderers(
    val home: HomeMaterialControls = object : HomeMaterialControls {},
    val button: (@Composable (ButtonMaterialRequest, androidx.compose.foundation.interaction.MutableInteractionSource) -> androidx.compose.ui.Modifier?)? = null,
    val followLight: (@Composable (NativeFollowLightRequest) -> Boolean)? = null,
    val courseCard: (@Composable (NativeCourseCardRequest, @Composable () -> Unit) -> Boolean)? = null,
    val courseBackdropFilter: ((Boolean, Float) -> androidx.compose.ui.graphics.RenderEffect)? = null,
    val surface: NativeMaterialSurfaceRenderer? = null,
    val cardLight: (@Composable (NativeCardLightRequest) -> Boolean)? = null,
    val pageIndicator: (@Composable (NativePagerIndicatorRequest) -> Boolean)? = null,
    val slider: (@Composable (NativeSliderRequest) -> Boolean)? = null,
    val switch: (@Composable (NativeSwitchRequest) -> Boolean)? = null,
    val menuSurface: (@Composable (NativeMenuSurfaceRequest, @Composable () -> Unit) -> Boolean)? = null
) {
    companion object {
        val LiquidGlass = ControlMaterialRenderers()
    }
}

/** Glow renderers remain available on API 34+ so shared overlays can match across modes. */
internal val LocalGlowControlMaterialRenderers = compositionLocalOf<ControlMaterialRenderers?> { null }

/** Resolve the active material capabilities, regardless of which settings entry selected them. */
@Composable
internal fun usesNativeMaterialMotion(): Boolean =
    LocalNativeMaterialSurfaceRenderer.current != null || LocalNativeCourseCardMode.current?.enabled == true

@Composable
internal fun ProvideGlowControlMaterialsIfAvailable(content: @Composable () -> Unit) {
    val glow = LocalGlowControlMaterialRenderers.current
    if (glow != null) {
        val usesGlow = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesGlowMaterials
        val blurAllowed = android.os.Build.VERSION.SDK_INT >= 31 &&
            !com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.effectiveSuperPerformance &&
            (!usesGlow || com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences.visualBlurEnabled)
        CompositionLocalProvider(com.itos.coui.theme.LocalCouiMaterialEnabled provides blurAllowed) {
            ProvideControlMaterials(glow, content = content)
        }
    } else content()
}

@Composable
internal fun ProvideControlMaterials(
    renderers: ControlMaterialRenderers,
    courseCardMode: NativeCourseCardMode? = null,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalHomeMaterialControls provides renderers.home,
        LocalButtonMaterial provides renderers.button,
        LocalNativeFollowLightRenderer provides renderers.followLight,
        LocalNativeCourseCardMode provides courseCardMode,
        LocalNativeCourseCardRenderer provides renderers.courseCard,
        LocalCourseBackdropFilter provides renderers.courseBackdropFilter,
        LocalNativeMaterialSurfaceRenderer provides renderers.surface,
        LocalNativeCardLightRenderer provides renderers.cardLight,
        LocalNativePagerIndicatorRenderer provides renderers.pageIndicator,
        LocalNativeSliderRenderer provides renderers.slider,
        LocalNativeSwitchRenderer provides renderers.switch,
        LocalNativeMenuSurfaceRenderer provides renderers.menuSurface,
        content = content
    )
}
