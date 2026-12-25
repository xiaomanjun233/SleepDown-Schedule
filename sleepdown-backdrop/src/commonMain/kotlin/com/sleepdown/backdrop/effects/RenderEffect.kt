package com.sleepdown.backdrop.effects

import androidx.compose.ui.graphics.RenderEffect
import com.sleepdown.backdrop.BackdropEffectScope
import com.sleepdown.backdrop.RuntimeShader
import com.sleepdown.backdrop.internal.RuntimeShaderEffect
import com.sleepdown.backdrop.internal.chain
import com.sleepdown.backdrop.isRenderEffectSupported
import com.sleepdown.backdrop.isRuntimeShaderSupported
import org.intellij.lang.annotations.Language
import kotlin.contracts.ExperimentalContracts

fun BackdropEffectScope.effect(effect: RenderEffect) {
    if (!isRenderEffectSupported()) return

    renderEffect = renderEffect.chain(effect)
}

@OptIn(ExperimentalContracts::class)
fun BackdropEffectScope.runtimeShaderEffect(
    key: String,
    @Language("AGSL") shaderString: String,
    uniformShaderName: String,
    block: RuntimeShader.() -> Unit
) {
    if (!isRuntimeShaderSupported()) return

    val effect =
        RuntimeShaderEffect(
            runtimeShader = obtainRuntimeShader(key, shaderString).apply(block),
            uniformShaderName = uniformShaderName
        )
    renderEffect = renderEffect.chain(effect)
}

