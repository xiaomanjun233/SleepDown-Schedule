package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.content.Context
import android.os.Build
import android.os.Trace
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.CouiCoveredWindowShaderWarmup
import com.itos.coui.effect.CouiShaderWarmup
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.deviceScreenCornerRadiusPx
import com.xiaomanjun.sleepdownschedule.glass.GlassCoveredShaderWarmup
import com.xiaomanjun.sleepdownschedule.glass.GlassShaderWarmup
import com.xiaomanjun.sleepdownschedule.glass.awaitGlassFrameCommit
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal fun firstLaunchPreparationStamp(context: Context): File =
    File(context.codeCacheDir, "first-launch-shader-v9-${Build.FINGERPRINT.hashCode().toUInt().toString(16)}.stamp")

private const val RevealStepWatchdogMillis = 2_000L
// Covers every draw branch of drawInlineHomeRevealCard: veil+halo+RRect clip, mid-morph, and 1:1 handoff.
private val FirstLaunchHomeRevealSamples = listOf(0.02f, 0.36f, 1.0f)

private enum class FirstLaunchWarmupPhase {
    ModeShaders,
    HomeRevealPipeline,
    Done,
}

/**
 * Resource-driven, on-demand GPU shader precompiler drawn behind the opaque onboarding backdrop
 * at exact 1:1 native pixel scale.
 *
 * Precompiles only the shader resources required by the active visual mode (COUI Glow vs Liquid
 * Glass) plus the non-SharedViewKit inline Home reveal pipeline, then persists a `code_cache/`
 * stamp so warm launches skip this stage completely.
 */
@RequiresApi(33)
@Composable
internal fun FirstLaunchPreparation(
    darkTheme: Boolean,
    usesCouiControls: Boolean,
    prepareHomeReveal: Boolean,
    stamp: File,
    onFinalPhase: () -> Unit,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val reportFinished by rememberUpdatedState(onFinished)
    val reportFinalPhase by rememberUpdatedState(onFinalPhase)

    val needsModeShaders = remember(context, usesCouiControls) {
        if (usesCouiControls) CouiShaderWarmup.needsWindowWarmup(context)
        else GlassShaderWarmup.needsWarmup(context)
    }
    var phase by remember(stamp, needsModeShaders, prepareHomeReveal) {
        mutableStateOf(
            when {
                needsModeShaders -> FirstLaunchWarmupPhase.ModeShaders
                prepareHomeReveal -> FirstLaunchWarmupPhase.HomeRevealPipeline
                else -> FirstLaunchWarmupPhase.Done
            },
        )
    }
    val revealLayer = rememberGraphicsLayer()
    var revealLayerReady by remember { mutableStateOf(false) }
    var revealProgress by remember { mutableStateOf<Float?>(null) }
    val screenCornerPx = deviceScreenCornerRadiusPx()

    LaunchedEffect(phase, view, stamp, prepareHomeReveal) {
        when (phase) {
            FirstLaunchWarmupPhase.ModeShaders -> Unit
            FirstLaunchWarmupPhase.HomeRevealPipeline -> {
                reportFinalPhase()
                if (view.isHardwareAccelerated && prepareHomeReveal) {
                    val cookie = System.identityHashCode(revealLayer)
                    Trace.beginAsyncSection("SleepDown.Onboarding.WarmHomeReveal", cookie)
                    try {
                        val captured = withTimeoutOrNull(RevealStepWatchdogMillis) {
                            snapshotFlow { revealLayerReady }.first { it }
                            view.awaitPreparationFrame()
                        } == true
                        if (captured) {
                            for (sample in FirstLaunchHomeRevealSamples) {
                                revealProgress = sample
                                withTimeoutOrNull(RevealStepWatchdogMillis) {
                                    view.awaitPreparationFrame()
                                }
                            }
                        }
                    } finally {
                        revealProgress = null
                        revealLayer.clip = false
                        revealLayer.setRectOutline()
                        revealLayer.compositingStrategy = CompositingStrategy.Auto
                        Trace.endAsyncSection("SleepDown.Onboarding.WarmHomeReveal", cookie)
                    }
                }
                phase = FirstLaunchWarmupPhase.Done
            }
            FirstLaunchWarmupPhase.Done -> {
                withContext(Dispatchers.IO) {
                    runCatching {
                        stamp.parentFile?.mkdirs()
                        stamp.createNewFile()
                    }
                }
                reportFinished()
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .focusProperties { canFocus = false }
            .clearAndSetSemantics { hideFromAccessibility() },
    ) {
        when (phase) {
            FirstLaunchWarmupPhase.ModeShaders -> {
                val advance: () -> Unit = {
                    phase = if (prepareHomeReveal) FirstLaunchWarmupPhase.HomeRevealPipeline
                    else FirstLaunchWarmupPhase.Done
                }
                if (usesCouiControls) {
                    CouiCoveredWindowShaderWarmup(darkTheme = darkTheme, onFinished = advance)
                } else {
                    GlassCoveredShaderWarmup(darkTheme = darkTheme, onFinished = advance)
                }
            }
            FirstLaunchWarmupPhase.HomeRevealPipeline -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val frameSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                            if (frameSize.width <= 0 || frameSize.height <= 0) {
                                drawContent()
                                return@drawWithContent
                            }
                            if (!revealLayerReady) {
                                revealLayer.clip = false
                                revealLayer.setRectOutline()
                                revealLayer.compositingStrategy = CompositingStrategy.Offscreen
                                revealLayer.record(size = frameSize) {
                                    this@drawWithContent.drawContent()
                                }
                                revealLayerReady = true
                            }
                            drawLayer(revealLayer)
                        }
                        .background(if (darkTheme) Color(0xFF161618) else OnboardingTokens.PageBackground),
                )
                if (revealProgress != null && revealLayerReady) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                val viewport = Rect(Offset.Zero, size)
                                val source = defaultInlineHomeRevealSource(size, density)
                                val auroraBrush = inlineHomeRevealAuroraBrush(size)
                                val borderStroke = Stroke(width = 1.dp.toPx())
                                onDrawBehind {
                                    val p = revealProgress ?: return@onDrawBehind
                                    drawInlineHomeRevealCard(
                                        viewport = viewport,
                                        source = source,
                                        progress = p,
                                        screenCornerPx = screenCornerPx,
                                        auroraBrush = auroraBrush,
                                        borderStroke = borderStroke,
                                        homeLayer = revealLayer,
                                    )
                                }
                            },
                    )
                }
            }
            FirstLaunchWarmupPhase.Done -> Unit
        }
    }
}

@RequiresApi(29)
private suspend fun View.awaitPreparationFrame(): Boolean {
    withFrameNanos { }
    return awaitGlassFrameCommit()
}
