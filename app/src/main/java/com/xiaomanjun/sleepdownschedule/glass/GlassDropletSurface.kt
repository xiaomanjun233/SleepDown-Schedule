package com.xiaomanjun.sleepdownschedule.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.sleepdown.backdrop.effects.blur
import com.sleepdown.backdrop.isRuntimeShaderSupported
import com.sleepdown.backdrop.shadow.Shadow
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

internal data class GlassDropletGeometry(
    val drop: Rect,
    val dropRadius: Float,
    val dropTaper: Float = 0f,
    val radiusX: Float = dropRadius,
    val exponent: Float = 2f,
)

/** The menu content, shadow and sampled surface follow a single animated contour. */
internal class GlassDropletContentShape(
    private val geometry: () -> GlassDropletGeometry
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val g = geometry()
        val rx = g.radiusX.coerceIn(0f, size.width / 2f)
        val ry = g.dropRadius.coerceIn(0f, size.height / 2f)
        fun axis(v: Float) = if (g.exponent == 2f) v else sign(v) * abs(v).pow(2f / g.exponent)
        val path = Path()
        for (corner in 0..3) {
            val cx = if (corner == 0 || corner == 3) size.width - rx else rx
            val cy = if (corner < 2) size.height - ry else ry
            for (step in 0..16) {
                val angle = (corner + step / 16f) * PI.toFloat() / 2f
                val y = cy + ry * axis(sin(angle))
                val taper = 1f + g.dropTaper * (2f * y / size.height.coerceAtLeast(1f) - 1f)
                val x = size.width / 2 + (cx + rx * axis(cos(angle)) - size.width / 2) * taper
                if (corner == 0 && step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        path.close()
        return Outline.Generic(path)
    }
}

/** One backdrop consumer for the whole flight, including the resting menu. */
@Composable
internal fun Modifier.liquidMenuGlass(
    backdrop: Backdrop,
    shape: Shape,
    geometry: () -> GlassDropletGeometry,
    blend: () -> Float,
    dark: Boolean,
    sourceBlur: Dp,
): Modifier {
    val descriptor = rememberGlassSurfaceDescriptor("HomeMenu", GlassBackdropDomain.ChromeCombined,
        GlassMaterialRole.Popup, sceneKey = GlassSceneKeys.HomeThreeDotMenuMotion)
    val currentGeometry = rememberUpdatedState(geometry)
    val currentBlend = rememberUpdatedState(blend)
    val policy = AppMaterialPreferences.effectivePolicy
    val shader = isRuntimeShaderSupported() && !policy.solidSurfacesOnly
    val refracts = policy.glassRefractionEnabled
    val sourceTint = LiquidChrome.fill(!dark)
    val menuTint = LiquidChrome.popupTint(dark)
    val material = GlassMaterialSpec.popup(LiquidChrome.popupBlur)
    val rim = GlassRimSpec.container(dark)
    return sleepDownGlassSurface(
        backdrop = backdrop, descriptor = descriptor, material = material, shape = { shape },
        effectFrame = GlassEffectFrame(blur = null), fallbackColor = menuTint, darkOverride = dark,
        effectsOverride = {
            val p = currentBlend.value()
            val blurDp = policy.resolveFrostedBlurDp(
                androidx.compose.ui.util.lerp(sourceBlur.value, material.blur.value, p)
            )
            blur(blurDp.dp.toPx())
            if (shader) glassOptics(
                material, rim, dark,
                if (refracts) androidx.compose.ui.util.lerp(LiquidChrome.lensHeight.toPx(), LiquidChrome.popupLensHeight.toPx(), p) else 0f,
                if (refracts) LiquidChrome.lensAmount.toPx() else 0f,
                contour = currentGeometry.value(), tier = p,
                tint = lerp(sourceTint, menuTint, p),
            )
        },
        shadowOverride = {
            val p = currentBlend.value()
            val menu = LiquidChrome.menuShadow
            Shadow(
                radius = androidx.compose.ui.unit.lerp(LiquidChrome.buttonShadow.radius, menu.radius, p),
                offset = DpOffset(0.dp, androidx.compose.ui.unit.lerp(LiquidChrome.buttonShadow.offset.y, menu.offset.y, p)),
                color = Color.Black.copy(alpha = androidx.compose.ui.util.lerp(if (dark) 0f else .10f, menu.color.alpha, p))
            )
        },
        onDrawSurface = if (shader) null else ({ drawRect(lerp(sourceTint, menuTint, currentBlend.value())) })
    )
}
