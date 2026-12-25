package com.itos.coui.menu

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.shadow.ShadowContext
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.CouiShadowDefaults
import com.itos.coui.effect.CouiShadowOutline
import com.itos.coui.effect.CouiShadowRenderer
import com.itos.coui.motion.CouiTouchMotion
import kotlin.math.min

/** drawing 挂未变换的外层 Box, surface 挂原面板 Column; 两者不能合并到同一 LayoutNode。 */
internal data class CouiMenuShadow(val drawing: Modifier, val surface: Modifier)

@Composable
internal fun rememberCouiMenuShadow(
    shape: Shape,
    motion: CouiMenuMotion,
    touchMotion: CouiTouchMotion,
    transitionProgress: (() -> Float)? = null,
    parentTouchMotion: CouiTouchMotion? = null,
    nodeAlpha: () -> Float = { motion.frame.alpha },
    outlineAlpha: () -> Float = { 1f },
    clipTop: Float = 0f,
    clipHeight: Float = Float.POSITIVE_INFINITY,
    clipTopProvider: (() -> Float)? = null,
    clipHeightProvider: (() -> Float)? = null,
    dynamicPanelBounds: (() -> androidx.compose.ui.geometry.Rect)? = null,
): CouiMenuShadow {
    val dark = LocalCouiMenuStyle.current.isDark
    val child = parentTouchMotion != null
    val renderer = if (Build.VERSION.SDK_INT >= 34) remember { CouiShadowRenderer.createOrNull() } else null
    val softShape = if (shape is CouiDynamicSubRectShape) LocalCouiMenuStyle.current.shape else shape
    val softShadow = rememberMenuSoftShadow(
        shape = softShape,
        dark = dark,
        needsFallback = renderer == null,
        outlineAlpha = outlineAlpha,
        transitionProgress = transitionProgress,
        clipTop = clipTop,
        clipHeight = clipHeight,
        clipTopProvider = clipTopProvider,
        clipHeightProvider = clipHeightProvider,
    )
    if (renderer == null) return CouiMenuShadow(Modifier, softShadow)
    val density = LocalDensity.current
    val radius = with(density) { LocalCouiMenuStyle.current.resolvedRadius.toPx() }
    val style = CouiShadowDefaults.menu(dark)
    // 原厂资源先经 getDimensionPixelSize, 子面板 translationZ 则为 1 物理像素。
    val elevation = with(density) { style.elevation.roundToPx().toFloat() } + if (child) 1f else 0f
    val lightY = with(density) { style.lightY.roundToPx().toFloat() }
    val lightZ = with(density) { style.lightZ.roundToPx().toFloat() }
    val lightRadius = with(density) { style.lightRadius.roundToPx().toFloat() }
    val color = style.color.toArgb()
    var outer: LayoutCoordinates? by remember { mutableStateOf(null, neverEqualPolicy()) }
    var surface: LayoutCoordinates? by remember { mutableStateOf(null, neverEqualPolicy()) }
    val drawing = Modifier.onGloballyPositioned { outer = it }.drawWithContent {
        // 图层可独立更新; 显式订阅全部变换, 不等待下一次布局回调。
        val frame = motion.frame
        val scaleX = if (parentTouchMotion == null) frame.scale * touchMotion.scaleX.value else
            frame.scale * parentTouchMotion.scaleX.value + touchMotion.scaleX.value - 1f
        val scaleY = if (parentTouchMotion == null) frame.scale * touchMotion.scaleY.value else
            frame.scale * parentTouchMotion.scaleY.value + touchMotion.scaleY.value - 1f
        val translation = frame.translation + Offset(
            touchMotion.translationX.value + (parentTouchMotion?.translationX?.value ?: 0f),
            touchMotion.translationY.value + (parentTouchMotion?.translationY?.value ?: 0f),
        )
        transitionProgress?.invoke()
        val alpha = nodeAlpha().coerceIn(0f, 1f) * outlineAlpha().coerceIn(0f, 1f)
        val from = outer
        val target = surface
        val resolvedTop = clipTopProvider?.invoke() ?: clipTop
        val resolvedClipHeight = clipHeightProvider?.invoke() ?: clipHeight
        val panelRect = dynamicPanelBounds?.invoke()
        val targetWidth = panelRect?.width ?: target?.size?.width?.toFloat() ?: size.width
        val baseHeight = panelRect?.height ?: target?.size?.height?.toFloat() ?: size.height
        val height = min(baseHeight, resolvedClipHeight).coerceAtLeast(0f)
        if (Build.VERSION.SDK_INT >= 34 && from != null && from.isAttached && target != null && target.isAttached &&
            scaleX > 0f && scaleY > 0f && translation.isFinite && targetWidth > 0f && height > 0f
        ) {
            val point = Offset(panelRect?.left ?: 0f, (panelRect?.top ?: 0f) + resolvedTop)
            val origin = from.localPositionOf(target, point)
            val sx = (from.localPositionOf(target, point + Offset(targetWidth, 0f)).x - origin.x) / targetWidth
            val sy = (from.localPositionOf(target, point + Offset(0f, height)).y - origin.y) / height
            val window = target.localToWindow(point)
            val effectiveRadius = min(radius, min(targetWidth, height) * 0.5f)
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                if (native.isHardwareAccelerated) {
                    native.save()
                    native.translate(origin.x, origin.y)
                    renderer.draw(native, 0, targetWidth, height, sx, sy, window.x, window.y,
                        alpha, color, elevation, lightY - resolvedTop, lightZ, lightRadius,
                        CouiShadowOutline.RoundRect, effectiveRadius, clipping = false)
                    native.restore()
                }
            }
        }
        drawContent()
    }
    return CouiMenuShadow(drawing, softShadow.onGloballyPositioned { surface = it })
}

@Composable
private fun rememberMenuSoftShadow(
    shape: Shape,
    dark: Boolean,
    needsFallback: Boolean,
    outlineAlpha: () -> Float,
    transitionProgress: (() -> Float)? = null,
    clipTop: Float = 0f,
    clipHeight: Float = Float.POSITIVE_INFINITY,
    clipTopProvider: (() -> Float)? = null,
    clipHeightProvider: (() -> Float)? = null,
): Modifier {
    return if (!dark || needsFallback) {
        val ambient = Shadow(
            radius = if (dark) 12.dp else 26.dp,
            color = (if (dark) Color.Black else Color(0xFF0E1726)).copy(alpha = if (dark) .24f else .18f),
            offset = DpOffset(0.dp, if (dark) 3.dp else 7.dp),
        )
        val contact = if (dark) null else Shadow(
            radius = 8.dp,
            color = Color(0xFF0E1726).copy(alpha = .08f),
            offset = DpOffset(0.dp, 2.dp),
        )
        val shadowContext = remember { ShadowContext() }
        val ambientPainter = remember(shadowContext, shape, ambient) {
            shadowContext.createDropShadowPainter(shape, ambient)
        }
        val contactPainter = remember(shadowContext, shape, contact) {
            contact?.let { shadowContext.createDropShadowPainter(shape, it) }
        }
        val outlinePath = remember { Path() }
        remember(
            shape,
            ambientPainter,
            contactPainter,
            dark,
            outlineAlpha,
            transitionProgress,
            clipTop,
            clipHeight,
            clipTopProvider,
            clipHeightProvider,
        ) {
            Modifier.drawBehind {
                transitionProgress?.invoke()
                val a = outlineAlpha().coerceIn(0f, 1f)
                val resolvedTop = clipTopProvider?.invoke() ?: clipTop
                val resolvedHeight = min(size.height - resolvedTop, clipHeightProvider?.invoke() ?: clipHeight)
                    .coerceAtLeast(0f)
                if (a > 0.005f && size.width > 0f && resolvedHeight > 0f) {
                    val drawSize = Size(size.width, resolvedHeight)
                    translate(top = resolvedTop) {
                        if (dark) {
                            with(ambientPainter) { draw(drawSize, alpha = a) }
                        } else {
                            outlinePath.rewind()
                            outlinePath.addOutline(shape.createOutline(drawSize, layoutDirection, this))
                            clipPath(outlinePath, ClipOp.Difference) {
                                with(ambientPainter) { draw(drawSize, alpha = a) }
                                contactPainter?.let { with(it) { draw(drawSize, alpha = a) } }
                            }
                        }
                    }
                }
            }
        }
    } else Modifier
}
