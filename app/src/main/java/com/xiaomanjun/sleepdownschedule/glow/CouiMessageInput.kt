package com.xiaomanjun.sleepdownschedule.glow

import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.messageinput.CouiMessageInputBarDefaults
import com.itos.coui.messageinput.MessageInputBarCapsule
import com.itos.coui.shape.CouiCornerWeight
import com.itos.coui.shape.CouiShape
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceActive
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRequest

/** AI composer capsules use the Kit's continuous superelliptic corner instead of a circular arc. */
private val CouiAiInputShape = CouiShape(CouiMessageInputBarDefaults.cornerRadius, CouiCornerWeight)

@RequiresApi(34)
@Composable
internal fun CouiMessageInput(
    request: NativeMaterialSurfaceRequest,
    backdrop: CouiBackdrop,
    content: @Composable () -> Unit,
) {
    val tactile = !AppMaterialPreferences.effectiveSuperPerformance
    val press = rememberCouiPressMotion()
    val touch = rememberCouiTouchMotion(expanded = tactile)
    val (observe, light) = rememberCouiSpotlight(interactive = tactile, preset = SpotlightPreset.OpaqueMedium2,
        dark = request.dark, cancelOnConsumedMove = true)
    Box(request.modifier.then(observe)
        .couiPressMotion(press, enabled = tactile, cancelOnConsumedMove = true)
        .couiTouchMotion(touch, expanded = tactile)
        .graphicsLayer {
            scaleX = press.scale.value * touch.scaleX.value
            scaleY = press.scale.value * touch.scaleY.value
            translationX = touch.translationX.value
            translationY = touch.translationY.value
        }) {
        // Only the backing fades into the top assistant. Its field stays mounted during expansion.
        MessageInputBarCapsule(
            modifier = Modifier.matchParentSize().graphicsLayer { alpha = request.surfaceAlpha() },
            backdrop = backdrop, dark = request.dark,
            shape = CouiAiInputShape,
            sampleInvalidation = {
                // Keep sampled pixels stationary in window space during press/drag flex.
                press.scale.value
                touch.scaleX.value
                touch.scaleY.value
                touch.translationX.value
                touch.translationY.value
            },
        ) {
            // Floating conversations omit the kit's page-wide gradient. Keep its tonal
            // separation inside the capsule, including on a uniform wallpaper.
            // Light material already carries its own bright overlay; a heavy white scrim hid
            // the sampled backdrop and washed the capsule out.
            val tint = if (request.dark) Color(0x4019191A) else Color(0x1FFFFFFF)
            Spacer(Modifier.fillMaxSize().drawBehind {
                drawRect(tint)
                light?.invoke(this)
            })
        }
        CompositionLocalProvider(LocalNativeMaterialSurfaceActive provides true) {
            Box(
                Modifier.drawWithCache {
                    val clipOutline = Path().apply {
                        addOutline(CouiAiInputShape.createOutline(size, layoutDirection, this@drawWithCache))
                    }
                    onDrawWithContent {
                        clipPath(clipOutline) { this@onDrawWithContent.drawContent() }
                    }
                },
            ) { content() }
        }
    }
}
