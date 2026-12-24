package com.itos.coui.effect

import android.content.Context
import android.graphics.BlendMode as AndroidBlendMode
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.Trace
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposePaint
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toColorLong
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.menu.KawaseDownsampleShader
import com.itos.coui.menu.KawasePassShader
import com.itos.coui.floatingactionbutton.CouiFabDefaults
import com.itos.coui.navigation.CouiDockDefaults
import com.itos.coui.navigation.CouiDockStyle
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.warmCouiTypefaces
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Cold-cache prewarm coordinator for COUI-Kit.
 *
 * - [warmAsync]: pure CPU preparation (typefaces, SkSL strings, Shadow LUT & MeshSpecifications)
 *   plus `code_cache/` sentinel detection (which Android wipes on Clear Cache / OS update / install).
 * - [CouiCriticalShaderWarmup]: cold-cache pre-animation warmup drawn at exact 1:1 native pixel
 *   scale behind the opaque opening backdrop (`alpha = 1f`) so both the opening ripple and the
 *   first "Continue" transition compile exact VkPipelines without CTM blur downscaling.
 * - [CouiIdleWindowShaderWarmup]: fine-grained progressive warmup (1 heavy shader per step, spaced
 *   across idle VSyncs) drawn at exact 1:1 native pixel scale directly onto the window Swapchain
 *   behind the opaque host background (`occludedByHost = true`), prioritizing the active theme's
 *   Dock metaball, TopBar, and Settings gradient-blur pipelines and pausing immediately during
 *   animations, dialogs, or page transitions.
 */
object CouiShaderWarmup {
    private const val WARMUP_SCHEMA_VERSION = 7
    private const val TOTAL_BUCKETS = 21
    private const val ALL_BUCKETS_MASK = (1 shl TOTAL_BUCKETS) - 1

    internal const val BUCKET_SHADOW_MESH = 0
    internal const val BUCKET_SPOTLIGHT = 1
    internal const val BUCKET_CAUSTIC = 2
    internal const val BUCKET_DOCK_FUSION = 3
    internal const val BUCKET_DOCK_CAPSULE = 4
    internal const val BUCKET_ACTIVE_STANDALONE_BLUR = 5
    internal const val BUCKET_ACTIVE_STANDALONE_CRISP = 6
    internal const val BUCKET_GRADIENT_SETTINGS_PASS1 = 7
    internal const val BUCKET_GRADIENT_SETTINGS_PASS2 = 8
    internal const val BUCKET_GRADIENT_HOME_TOP = 9
    internal const val BUCKET_CONTOUR = 10
    internal const val BUCKET_KAWASE_PRIMARY_MATERIAL = 11
    internal const val BUCKET_SECONDARY_MATERIAL = 12
    internal const val BUCKET_EDGE_PRIMARY = 13
    internal const val BUCKET_EDGE_SECONDARY = 14
    internal const val BUCKET_METABALL = 15
    internal const val BUCKET_TWOBALL_VERTICAL_FUSION = 16
    internal const val BUCKET_TWOBALL_DIMMED_AND_SEARCH = 17
    internal const val BUCKET_OPPOSITE_DOCK_TWOBALL = 18
    internal const val BUCKET_OPPOSITE_STANDALONE = 19
    internal const val BUCKET_GRADIENT_REFERENCE = 20

    private val cpuStarted = AtomicBoolean(false)
    private val completedBucketMask = AtomicInteger(0)
    private val sentinelWritten = AtomicBoolean(false)

    @Volatile
    private var criticalWarmed = false

    @Volatile
    private var diskCacheCold = true

    @Volatile
    private var sentinelFile: File? = null

    private fun isRobolectric(): Boolean =
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    private fun resolveSentinelFile(context: Context): File {
        val fingerprintTag = (Build.FINGERPRINT ?: "unknown").hashCode().toUInt().toString(16)
        return File(
            context.codeCacheDir,
            "coui_vk_pipeline_warm_v${WARMUP_SCHEMA_VERSION}_$fingerprintTag.stamp",
        )
    }

    private fun hydrateSentinelState(context: Context?) {
        if (context == null || sentinelFile != null) return
        val file = runCatching { resolveSentinelFile(context.applicationContext) }.getOrNull()
        sentinelFile = file
        val exists = file != null && runCatching { file.exists() }.getOrDefault(false)
        diskCacheCold = !exists
        if (exists) {
            sentinelWritten.set(true)
            completedBucketMask.set(ALL_BUCKETS_MASK)
        }
    }

    fun warmAsync(context: Context? = null, extraCpuWarmup: (() -> Unit)? = null) {
        if (Build.VERSION.SDK_INT < 33 || isRobolectric()) {
            diskCacheCold = false
            criticalWarmed = true
            completedBucketMask.set(ALL_BUCKETS_MASK)
            return
        }
        hydrateSentinelState(context)
        if (!cpuStarted.compareAndSet(false, true)) return

        Thread(
            {
                runCatching {
                    Trace.beginSection("COUI.CpuPrewarm")
                    try {
                        warmCouiTypefaces()
                        couiFloatingStandaloneShader()
                        couiFloatingShader(hasThirdBall = false)
                        couiFloatingContourShader()
                        if (Build.VERSION.SDK_INT >= 34) {
                            SharedFloatingResources.standalone
                            SharedFloatingResources.twoBall
                            SharedFloatingResources.caustic
                            SharedFloatingResources.destinationEffect
                            CouiShadowRenderer.createOrNull(1)
                        }
                        extraCpuWarmup?.invoke()
                    } finally {
                        Trace.endSection()
                    }
                }
            },
            "coui-cpu-prewarm",
        ).apply {
            isDaemon = true
            start()
        }
    }

    fun needsCriticalWarmup(context: Context? = null): Boolean {
        if (Build.VERSION.SDK_INT < 33 || isRobolectric()) return false
        hydrateSentinelState(context)
        return !criticalWarmed && onboardingSentinel()?.let { runCatching(it::exists).getOrDefault(false) } != true
    }

    internal fun markCriticalWarmed() {
        criticalWarmed = true
        onboardingSentinel()?.let(::writeSentinelAsync)
    }

    fun recordDockPreparation(context: Context) {
        markBucketDone(BUCKET_DOCK_FUSION, context)
        markBucketDone(BUCKET_DOCK_CAPSULE, context)
    }

    private fun onboardingSentinel(): File? =
        sentinelFile?.let { File(it.parentFile, "${it.nameWithoutExtension}_onboarding.stamp") }

    fun needsWindowWarmup(context: Context? = null): Boolean = nextPendingBucket(context) >= 0

    internal fun nextPendingBucket(context: Context? = null): Int {
        hydrateSentinelState(context)
        if (!diskCacheCold) return -1
        val mask = completedBucketMask.get()
        for (index in bucketOrder) {
            if ((mask and (1 shl index)) == 0) return index
        }
        return -1
    }

    private val bucketOrder = (0 until TOTAL_BUCKETS).sortedBy { index ->
        when (index) {
            BUCKET_DOCK_FUSION,
            BUCKET_DOCK_CAPSULE,
            BUCKET_TWOBALL_VERTICAL_FUSION,
            BUCKET_METABALL -> 0
            BUCKET_TWOBALL_DIMMED_AND_SEARCH,
            BUCKET_OPPOSITE_DOCK_TWOBALL,
            BUCKET_CAUSTIC,
            BUCKET_SHADOW_MESH,
            BUCKET_SPOTLIGHT -> 1
            BUCKET_ACTIVE_STANDALONE_BLUR,
            BUCKET_ACTIVE_STANDALONE_CRISP,
            BUCKET_GRADIENT_HOME_TOP,
            BUCKET_GRADIENT_SETTINGS_PASS1,
            BUCKET_GRADIENT_SETTINGS_PASS2 -> 2
            else -> 3
        }
    }

    internal fun markBucketDone(index: Int, context: Context?) {
        val updated = completedBucketMask.updateAndGet { it or (1 shl index) }
        if ((updated and ALL_BUCKETS_MASK) == ALL_BUCKETS_MASK) {
            diskCacheCold = false
            persistSentinelAsync(context)
        }
    }

    private fun persistSentinelAsync(context: Context?) {
        if (!sentinelWritten.compareAndSet(false, true)) return
        val file = sentinelFile ?: context?.applicationContext?.let {
            runCatching { resolveSentinelFile(it) }.getOrNull()
        } ?: return
        sentinelFile = file
        writeSentinelAsync(file)
    }

    private fun writeSentinelAsync(file: File) {
        Thread(
            {
                runCatching {
                    file.parentFile?.mkdirs()
                    file.writeText("v$WARMUP_SCHEMA_VERSION")
                }
            },
            "coui-warm-sentinel",
        ).apply {
            isDaemon = true
            start()
        }
    }
}

private val warmupTraceIds = AtomicInteger()

@RequiresApi(29)
private class CouiWarmupFrame(private val view: View, private val label: String) {
    private val submitted = CompletableDeferred<Unit>()
    private val traceId = warmupTraceIds.incrementAndGet()
    private var observer: ViewTreeObserver? = null
    private val onCommit = Runnable { submitted.complete(Unit) }

    fun registerForDraw() {
        if (observer != null || !view.isAttachedToWindow || !view.isHardwareAccelerated) return
        val tree = view.viewTreeObserver
        if (!tree.isAlive) return
        tree.registerFrameCommitCallback(onCommit)
        observer = tree
        // Compose can also finish positioning during draw, after this frame captured its callbacks.
        view.postInvalidateOnAnimation()
    }

    suspend fun awaitSubmission(): Boolean {
        Trace.beginAsyncSection(label, traceId)
        return try {
            withTimeoutOrNull(1_500) {
                submitted.await()
                true
            } ?: false
        } finally {
            Trace.endAsyncSection(label, traceId)
        }
    }

    fun dispose() {
        observer?.takeIf { it.isAlive }?.unregisterFrameCommitCallback(onCommit)
    }
}

@RequiresApi(29)
@Composable
private fun CouiWarmupFrameHost(frame: CouiWarmupFrame, content: @Composable () -> Unit) {
    DisposableEffect(frame) {
        onDispose { frame.dispose() }
    }
    Box(Modifier.onGloballyPositioned {
        if (it.size.width > 0 && it.size.height > 0) frame.registerForDraw()
    }) {
        content()
    }
}

/**
 * Cold-cache pre-animation warmup drawn behind the opaque backdrop (`alpha = 1f`) at exact 1:1
 * native pixel scale before the opening animation begins. Covers both the opening ripple AND the
 * first "Continue" transition so neither the opening animation nor the first tap on Continue stalls.
 */
@RequiresApi(33)
@Composable
fun CouiCriticalShaderWarmup(
    extraEffects: List<RenderEffect> = emptyList(),
    occludedByHost: Boolean = true,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val needed = remember(context) { CouiShaderWarmup.needsCriticalWarmup(context) }
    var active by remember(needed) { mutableStateOf(needed) }
    val frame = remember(view) { CouiWarmupFrame(view, "COUI.Warmup.Onboarding") }
    LaunchedEffect(active, frame) {
        if (active) {
            if (frame.awaitSubmission()) CouiShaderWarmup.markCriticalWarmed()
            active = false
        } else {
            onFinished()
        }
    }
    if (!active || Build.VERSION.SDK_INT < 33) return

    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val buttonContour = remember { runCatching { CouiContour(style = CouiContourStyle.Button) }.getOrNull() }
    val capsuleContour = remember { runCatching { CouiContour(style = CouiContourStyle.MaterialCapsule) }.getOrNull() }
    val spotlight = remember { runCatching { RuntimeShader(SpotlightShader) }.getOrNull() }
    val shadowRenderer = remember { if (Build.VERSION.SDK_INT >= 34) CouiShadowRenderer.createOrNull(1) else null }

    val criticalEffects = remember(extraEffects) {
        buildList<Pair<BlendMode, RenderEffect>> {
            extraEffects.forEach { add(BlendMode.SrcOver to it) }
            runCatching { RenderEffect.createBlurEffect(30f, 30f, Shader.TileMode.MIRROR) }.getOrNull()?.let {
                add(BlendMode.SrcOver to it)
            }
            runCatching {
                val down = RuntimeShader(KawaseDownsampleShader).apply {
                    setFloatUniform("inputSize", 64f, 64f)
                    setFloatUniform("inputScale", 2f, 2f)
                    setFloatUniform("outputSize", 32f, 32f)
                }
                val pass = RuntimeShader(KawasePassShader).apply {
                    setFloatUniform("inputSize", 32f, 32f)
                    setFloatUniform("in_blurOffset", 1.5f)
                }
                val mat = createCouiMaterialRenderEffect(
                    mix = Color(0xDC909090), blend = Color(0x509F9F9F),
                    blendMode = CouiMaterialBlendMode.ColorDodge, rgbMix = true, slightDither = true,
                    resolvedTint = Color.Transparent,
                )
                add(BlendMode.SrcOver to RenderEffect.createRuntimeShaderEffect(down, "child"))
                add(BlendMode.SrcOver to RenderEffect.createRuntimeShaderEffect(pass, "child"))
                add(BlendMode.SrcOver to mat)
            }
            if (Build.VERSION.SDK_INT >= 34) {
                runCatching {
                    val topBarLight = CouiFloatingMaterial(
                        firstColor = Color(0x66333333), firstBlendMode = AndroidBlendMode.COLOR_DODGE,
                        secondColor = Color(0x99F5F5F5), secondBlendMode = AndroidBlendMode.LUMINOSITY,
                        edgeAlpha = 0.2f, innerGlowAlpha = 0.15f, blurRadius = 0f, strokeType = 2, index = 1,
                    )
                    add(BlendMode.SrcOver to buildStandaloneWarmupEffect(topBarLight, foregroundComposition = true))
                    add(
                        BlendMode.SrcOver to SharedFloatingResources.caustic.createEffect {
                            setIntUniform("u_foregroundComposition", 1)
                            setFloatUniform("u_offset", 0f, 0f)
                            setFloatUniform("u_invScale", 1f, 1f)
                            setFloatUniform("u_commonArray", floatArrayOf(0f, 0f, 0f, 0f, 64f, 64f, 32f, 0f, 0f, 0f, 0f, 0f))
                            setFloatUniform("u_pyrolysisArray", floatArrayOf(1f, 1f, 1f, 0.22f, 0f, 0f, 0f, 8f, 10f, 0.6f, 0.6f, 18f, 0.45f, 0.6f))
                        },
                    )
                }
            }
        }
    }
    val backdropLayer = rememberGraphicsLayer()
    val directLayer = rememberGraphicsLayer()
    val effectLayers = criticalEffects.map { rememberGraphicsLayer() }

    CouiWarmupFrameHost(frame) {
    WarmupSurfaceBox(widthPx = 128, heightPx = 64, occludedByHost = occludedByHost) {
        recordWarmupBackdrop(backdropLayer, 128, 64)
        runCatching {
            directLayer.clip = true
            directLayer.blendMode = BlendMode.SrcOver
            directLayer.record(size = IntSize(96, 48)) {
                val nativeCanvas = drawContext.canvas.nativeCanvas
                drawRect(Color(0xFF8894A4))
                if (buttonContour != null) {
                    paint.shader = buttonContour.shader(
                        size = Size(64f, 32f), density = density, radiusPx = 16f, cornerWeight = 1f,
                        surfaceColor = Color.Transparent, innerGlowAlpha = 0.1f, lineAlpha = 0.6f,
                        effectAlpha = 1f, lineWidthPx = 2.5f * density,
                    )
                    nativeCanvas.drawRect(0f, 0f, 64f, 32f, paint)
                }
                if (capsuleContour != null) {
                    paint.shader = capsuleContour.shader(
                        size = Size(64f, 32f), density = density, radiusPx = 16f, cornerWeight = 1f,
                        surfaceColor = Color.Transparent, innerGlowAlpha = 0.1f, lineAlpha = 0.5f,
                        effectAlpha = 1f, lineWidthPx = 2.5f * density,
                    )
                    nativeCanvas.drawRect(0f, 0f, 64f, 32f, paint)
                }
                if (spotlight != null) {
                    spotlight.setFloatUniform("resolution", 48f, 48f)
                    spotlight.setFloatUniform("u_lightPosAndHeight", 24f, 24f, 48f, 0.8f)
                    spotlight.setFloatUniform("u_lightColorAndAmbient", 1f, 1f, 1f, 0.4f)
                    spotlight.setFloatUniform("u_lightingParams", 0.4f, 60f, 0.08f, 1f)
                    paint.shader = spotlight
                    for (mode in listOf(BlendMode.Overlay, BlendMode.Plus, BlendMode.SrcOver)) {
                        paint.asComposePaint().blendMode = mode
                        nativeCanvas.drawRect(0f, 0f, 48f, 48f, paint)
                    }
                    paint.asComposePaint().blendMode = BlendMode.SrcOver
                }
                if (Build.VERSION.SDK_INT >= 34 && shadowRenderer != null) {
                    shadowRenderer.draw(
                        canvas = nativeCanvas, slot = 0, width = 36f, height = 36f,
                        sx = 1f, sy = 1f, windowX = 0f, windowY = 0f, alpha = 1f,
                        color = 0x28000000, elevation = 16f, lightY = -160f, lightZ = 1000f,
                        lightRadius = 800f, outline = CouiShadowOutline.Oval, radius = 18f, clipping = true,
                    )
                }
            }
            drawWarmupLayer(directLayer, 96f, 48f, occludedByHost)
        }
        criticalEffects.forEachIndexed { idx, (blendMode, effect) ->
            val layer = effectLayers[idx]
            runCatching {
                layer.compositingStrategy = CompositingStrategy.Offscreen
                layer.clip = true
                layer.blendMode = blendMode
                layer.renderEffect = effect.asComposeRenderEffect()
                layer.record(size = IntSize(128, 64)) {
                    drawLayer(backdropLayer)
                }
                drawWarmupLayer(layer, 128f, 64f, occludedByHost)
            }
        }
    }
    }
}

/**
 * Steps through fine-grained COUI pipeline buckets (1 heavy shader per step, spaced by 6 idle
 * VSyncs) whenever [ready] is true, pausing immediately during animations/dialogs and persisting a
 * `code_cache/` sentinel once done.
 *
 * Callers should place this composable as a sibling behind an opaque full-screen host with
 * [occludedByHost] = true so every `RenderEffect` compiles at exact 1:1 native pixel scale directly
 * against the window Swapchain `VkRenderPass`.
 */
@Composable
fun CouiIdleWindowShaderWarmup(
    ready: Boolean,
    occludedByHost: Boolean,
    darkTheme: Boolean = false,
) {
    CouiWindowShaderWarmup(ready, occludedByHost, darkTheme, settleFrames = 4, gapFrames = 6)
}

/** The caller covers these draws with its startup UI and advances after the submitted frames. */
@Composable
fun CouiCoveredWindowShaderWarmup(darkTheme: Boolean, onFinished: () -> Unit) {
    CouiWindowShaderWarmup(
        ready = true, occludedByHost = true, darkTheme = darkTheme,
        settleFrames = 0, gapFrames = 0, timeLimitMillis = 10_000L, onFinished = onFinished,
    )
}

@Composable
private fun CouiWindowShaderWarmup(
    ready: Boolean,
    occludedByHost: Boolean,
    darkTheme: Boolean,
    settleFrames: Int,
    gapFrames: Int,
    timeLimitMillis: Long? = null,
    onFinished: (() -> Unit)? = null,
) {
    if (Build.VERSION.SDK_INT < 33) {
        val focused = LocalWindowInfo.current.isWindowFocused
        val latestFinished by rememberUpdatedState(onFinished)
        LaunchedEffect(ready, focused) {
            if (ready && focused) latestFinished?.invoke()
        }
        return
    }
    CouiWindowShaderWarmupApi33(
        ready = ready,
        occludedByHost = occludedByHost,
        darkTheme = darkTheme,
        settleFrames = settleFrames,
        gapFrames = gapFrames,
        timeLimitMillis = timeLimitMillis,
        onFinished = onFinished,
    )
}

@RequiresApi(33)
@Composable
private fun CouiWindowShaderWarmupApi33(
    ready: Boolean,
    occludedByHost: Boolean,
    darkTheme: Boolean,
    settleFrames: Int,
    gapFrames: Int,
    timeLimitMillis: Long? = null,
    onFinished: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val focused = LocalWindowInfo.current.isWindowFocused
    val supported = Build.VERSION.SDK_INT >= 33 && !Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    val canDraw = ready && focused && supported && view.isHardwareAccelerated
    var currentFrame by remember { mutableStateOf<Pair<Int, CouiWarmupFrame>?>(null) }
    val latestFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(ready, focused, canDraw, view, darkTheme) {
        currentFrame = null
        if (!ready || !focused) return@LaunchedEffect
        if (!canDraw) {
            latestFinished?.invoke()
            return@LaunchedEffect
        }
        suspend fun submitBuckets() {
            repeat(settleFrames) { withFrameNanos { } }
            while (true) {
                val next = CouiShaderWarmup.nextPendingBucket(context)
                if (next < 0) return
                if (Build.VERSION.SDK_INT >= 34 || next !in Api34WarmupBuckets) {
                    val frame = CouiWarmupFrame(view, "COUI.Warmup.Bucket.$next")
                    currentFrame = next to frame
                    if (!frame.awaitSubmission()) return
                    currentFrame = null
                }
                CouiShaderWarmup.markBucketDone(next, context)
                repeat(gapFrames) { withFrameNanos { } }
            }
        }
        try {
            if (timeLimitMillis == null) submitBuckets()
            else withTimeoutOrNull(timeLimitMillis) { submitBuckets() }
        } finally {
            currentFrame = null
        }
        latestFinished?.invoke()
    }

    val (bucket, frame) = currentFrame ?: return
    if (!canDraw) return
    key(frame) {
        CouiWarmupFrameHost(frame) {
            CouiWarmupBucket(bucket, occludedByHost, darkTheme)
        }
    }
}

private val Api34WarmupBuckets = setOf(
    CouiShaderWarmup.BUCKET_SHADOW_MESH,
    CouiShaderWarmup.BUCKET_CAUSTIC,
    CouiShaderWarmup.BUCKET_DOCK_FUSION,
    CouiShaderWarmup.BUCKET_DOCK_CAPSULE,
    CouiShaderWarmup.BUCKET_ACTIVE_STANDALONE_BLUR,
    CouiShaderWarmup.BUCKET_ACTIVE_STANDALONE_CRISP,
    CouiShaderWarmup.BUCKET_TWOBALL_VERTICAL_FUSION,
    CouiShaderWarmup.BUCKET_TWOBALL_DIMMED_AND_SEARCH,
    CouiShaderWarmup.BUCKET_OPPOSITE_DOCK_TWOBALL,
    CouiShaderWarmup.BUCKET_OPPOSITE_STANDALONE,
)

@RequiresApi(33)
@Composable
private fun CouiWarmupBucket(bucket: Int, occludedByHost: Boolean, darkTheme: Boolean) {
    when (bucket) {
        CouiShaderWarmup.BUCKET_SHADOW_MESH -> if (Build.VERSION.SDK_INT >= 34) WarmShadowMeshBucket(occludedByHost)
        CouiShaderWarmup.BUCKET_SPOTLIGHT -> WarmSpotlightBucket(occludedByHost)
        CouiShaderWarmup.BUCKET_CAUSTIC -> if (Build.VERSION.SDK_INT >= 34) WarmFloatingCausticBucket(occludedByHost)
        CouiShaderWarmup.BUCKET_DOCK_FUSION ->
            if (Build.VERSION.SDK_INT >= 34 && occludedByHost) WarmDockStep(darkTheme, plusAttached = true)
        CouiShaderWarmup.BUCKET_DOCK_CAPSULE ->
            if (Build.VERSION.SDK_INT >= 34 && occludedByHost) WarmDockStep(darkTheme, plusAttached = false)
        CouiShaderWarmup.BUCKET_ACTIVE_STANDALONE_BLUR -> if (Build.VERSION.SDK_INT >= 34) WarmStandaloneStep(
            occludedByHost = occludedByHost,
            material = standaloneMaterial(dark = darkTheme, blurRadius = 20f, strokeType = 2),
            foregroundComposition = true,
            includeViewportClip = true,
        )
        CouiShaderWarmup.BUCKET_ACTIVE_STANDALONE_CRISP -> if (Build.VERSION.SDK_INT >= 34) WarmStandaloneStep(
            occludedByHost = occludedByHost,
            material = standaloneMaterial(dark = darkTheme, blurRadius = 0f, strokeType = 2),
            foregroundComposition = true,
            includeViewportClip = false,
        )
        CouiShaderWarmup.BUCKET_GRADIENT_SETTINGS_PASS1 -> WarmSingleGradientBlurStep(
            occludedByHost = occludedByHost,
            radiusPx = CouiTopAppBarDefaults.systemBlurRadiusPx,
            speed = CouiTopAppBarDefaults.systemGradientSpeed,
            tint = false,
            dark = darkTheme,
        )
        CouiShaderWarmup.BUCKET_GRADIENT_SETTINGS_PASS2 -> WarmSingleGradientBlurStep(
            occludedByHost = occludedByHost,
            radiusPx = CouiTopAppBarDefaults.systemBlurRadiusPx,
            speed = CouiTopAppBarDefaults.systemGradientSpeed,
            tint = true,
            dark = darkTheme,
        )
        CouiShaderWarmup.BUCKET_GRADIENT_HOME_TOP -> {
            val density = LocalDensity.current.density
            WarmSingleGradientBlurStep(
                occludedByHost = occludedByHost,
                radiusPx = 7f * density,
                speed = 3f,
                tint = false,
                dark = darkTheme,
            )
        }
        CouiShaderWarmup.BUCKET_CONTOUR -> WarmContourBucket(occludedByHost)
        CouiShaderWarmup.BUCKET_KAWASE_PRIMARY_MATERIAL -> WarmKawaseAndMaterialStep(occludedByHost, primary = true)
        CouiShaderWarmup.BUCKET_SECONDARY_MATERIAL -> WarmKawaseAndMaterialStep(occludedByHost, primary = false)
        CouiShaderWarmup.BUCKET_EDGE_PRIMARY -> WarmSingleEdgeStep(occludedByHost, dark = darkTheme)
        CouiShaderWarmup.BUCKET_EDGE_SECONDARY -> WarmSingleEdgeStep(occludedByHost, dark = !darkTheme)
        CouiShaderWarmup.BUCKET_METABALL -> WarmMetaballStep(occludedByHost)
        CouiShaderWarmup.BUCKET_TWOBALL_VERTICAL_FUSION -> if (Build.VERSION.SDK_INT >= 34) WarmTwoBallPairEffectStep(
            occludedByHost = occludedByHost,
            materials = listOf(
                1 to CouiFabDefaults.translucentMaterial(Color(0xFF3399FF), dark = darkTheme).copy(index = 1),
                2 to dockMaterial(dark = darkTheme).copy(index = 2),
            ),
            foregroundComposition = true,
            verticalFusion = true,
        )
        CouiShaderWarmup.BUCKET_TWOBALL_DIMMED_AND_SEARCH -> if (Build.VERSION.SDK_INT >= 34) WarmTwoBallDimmedAndSearchStep(
            occludedByHost = occludedByHost,
            dark = darkTheme,
        )
        CouiShaderWarmup.BUCKET_OPPOSITE_DOCK_TWOBALL -> if (Build.VERSION.SDK_INT >= 34) WarmTwoBallPairEffectStep(
            occludedByHost = occludedByHost,
            materials = listOf(
                1 to dockMaterial(dark = !darkTheme).copy(index = 1),
                2 to CouiFabDefaults.translucentMaterial(Color(0xFF3399FF), dark = !darkTheme)
                    .copy(index = 2, blurRadius = dockMaterial(dark = !darkTheme).blurRadius),
            ),
            foregroundComposition = false,
            verticalFusion = false,
        )
        CouiShaderWarmup.BUCKET_OPPOSITE_STANDALONE -> if (Build.VERSION.SDK_INT >= 34) WarmStandaloneStep(
            occludedByHost = occludedByHost,
            material = standaloneMaterial(dark = !darkTheme, blurRadius = 25f, strokeType = 1),
            foregroundComposition = false,
            includeViewportClip = false,
        )
        CouiShaderWarmup.BUCKET_GRADIENT_REFERENCE -> {
            val density = LocalDensity.current.density
            WarmSingleGradientBlurStep(
                occludedByHost = occludedByHost,
                radiusPx = CouiTopAppBarDefaults.referenceBlurRadius.value * density,
                speed = null,
                tint = true,
                dark = darkTheme,
            )
        }
    }
}

@Composable
private fun WarmupSurfaceBox(
    widthPx: Int,
    heightPx: Int,
    occludedByHost: Boolean,
    onDraw: DrawScope.() -> Unit,
) {
    val density = LocalDensity.current
    val canvasModifier = if (occludedByHost) {
        // Exact 1:1 device-pixel dimensions behind the opaque host background: no CTM scaling
        // distortion (SkBlurImageFilter computes exact sigma) and direct Swapchain VkRenderPass!
        Modifier.size(
            width = with(density) { widthPx.toDp() },
            height = with(density) { heightPx.toDp() },
        )
    } else {
        Modifier.size(4.dp)
    }
    val containerModifier = if (occludedByHost) {
        canvasModifier.clipToBounds()
    } else {
        Modifier
            .size(4.dp)
            .clipToBounds()
            .graphicsLayer {
                alpha = 0.012f
                clip = true
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
            }
    }
    Box(modifier = containerModifier) {
        Canvas(modifier = canvasModifier, onDraw = onDraw)
    }
}

private val WarmupBackdropBrush = Brush.linearGradient(
    colors = listOf(Color(0xFFD6E4F7), Color(0xFFF3E2F7), Color(0xFFFDE6D2)),
    start = Offset.Zero,
    end = Offset(192f, 96f),
)

private fun DrawScope.recordWarmupBackdrop(layer: GraphicsLayer, width: Int, height: Int) {
    layer.compositingStrategy = CompositingStrategy.Offscreen
    layer.clip = true
    layer.record(size = IntSize(width, height)) {
        drawRect(WarmupBackdropBrush)
        drawCircle(Color(0xFF4A90E2), radius = height * 0.35f, center = Offset(width * 0.35f, height * 0.5f))
        drawCircle(Color(0xFFE07A5F), radius = height * 0.28f, center = Offset(width * 0.72f, height * 0.45f))
    }
}

/**
 * Draws the warmup layer at exact 1:1 native pixel scale when [occludedByHost] is true; only
 * downscales into the tiny fallback box when a caller cannot occlude the warmup surface.
 */
private fun DrawScope.drawWarmupLayer(
    layer: GraphicsLayer,
    width: Float,
    height: Float,
    occludedByHost: Boolean,
) {
    if (occludedByHost) {
        drawLayer(layer)
    } else {
        val sx = (size.width / width).coerceIn(0.01f, 1f)
        val sy = (size.height / height).coerceIn(0.01f, 1f)
        withTransform({ scale(sx, sy, Offset.Zero) }) {
            drawLayer(layer)
        }
    }
}

@RequiresApi(29)
private fun dockMaterial(dark: Boolean): CouiFloatingMaterial = if (dark) {
    CouiFloatingMaterial(
        firstColor = Color(0x80666666), firstBlendMode = AndroidBlendMode.OVERLAY,
        secondColor = Color(0xB3262626), secondBlendMode = AndroidBlendMode.LUMINOSITY,
        edgeAlpha = 0.8f, innerGlowAlpha = 0.03f, blurRadius = 25f, index = 1,
    )
} else {
    CouiFloatingMaterial(
        firstColor = Color(0xB3666666), firstBlendMode = AndroidBlendMode.COLOR_DODGE,
        secondColor = Color(0x99F5F5F5), secondBlendMode = AndroidBlendMode.LUMINOSITY,
        edgeAlpha = 0.25f, innerGlowAlpha = 0.1f, blurRadius = 25f, index = 1,
    )
}

@RequiresApi(29)
private fun standaloneMaterial(dark: Boolean, blurRadius: Float, strokeType: Int): CouiFloatingMaterial =
    if (dark) {
        CouiFloatingMaterial(
            firstColor = Color(0xCC262626), firstBlendMode = AndroidBlendMode.SRC_OVER,
            secondColor = Color(0xB37F7F7F), secondBlendMode = AndroidBlendMode.OVERLAY,
            edgeAlpha = 0.6f, innerGlowAlpha = 0.1f, blurRadius = blurRadius, strokeType = strokeType, index = 1,
        )
    } else {
        CouiFloatingMaterial(
            firstColor = Color(0x66333333), firstBlendMode = AndroidBlendMode.COLOR_DODGE,
            secondColor = Color(0x99F5F5F5), secondBlendMode = AndroidBlendMode.LUMINOSITY,
            edgeAlpha = 0.2f, innerGlowAlpha = 0.15f, blurRadius = blurRadius, strokeType = strokeType, index = 1,
        )
    }

/**
 * Bucket 0: CouiShadowRenderer MeshSpecifications (fast & non-fast Oval / SmoothCapsule + clipShader
 * + RoundRect), drawn both directly to Swapchain and via ModulateAlpha GraphicsLayer at 1:1 scale.
 */
@RequiresApi(34)
@Composable
private fun WarmShadowMeshBucket(occludedByHost: Boolean) {
    val shadowRenderer = remember { CouiShadowRenderer.createOrNull(1) }
    val layer = rememberGraphicsLayer()
    if (shadowRenderer == null) return
    WarmupSurfaceBox(widthPx = 128, heightPx = 64, occludedByHost = occludedByHost) {
        runCatching {
            layer.clip = false
            layer.blendMode = BlendMode.SrcOver
            layer.compositingStrategy = CompositingStrategy.ModulateAlpha
            layer.alpha = 0.65f
            layer.record(size = IntSize(128, 64)) {
                val nativeCanvas = drawContext.canvas.nativeCanvas
                shadowRenderer.draw(
                    canvas = nativeCanvas, slot = 0, width = 40f, height = 40f,
                    sx = 1f, sy = 1f, windowX = 0f, windowY = 0f, alpha = 1f,
                    color = 0x28000000, elevation = 24f, lightY = -160f, lightZ = 1000f,
                    lightRadius = 800f, outline = CouiShadowOutline.Oval, radius = 20f, clipping = true,
                )
                shadowRenderer.draw(
                    canvas = nativeCanvas, slot = 0, width = 88f, height = 32f,
                    sx = 1f, sy = 1f, windowX = 0f, windowY = 0f, alpha = 1f,
                    color = 0x28000000, elevation = 24f, lightY = -160f, lightZ = 1000f,
                    lightRadius = 800f, outline = CouiShadowOutline.SmoothCapsule, radius = 16f, clipping = true,
                )
                shadowRenderer.draw(
                    canvas = nativeCanvas, slot = 0, width = 40f, height = 40f,
                    sx = 0.72f, sy = 0.72f, windowX = 48f, windowY = 48f, alpha = 1f,
                    color = 0x28000000, elevation = 24f, lightY = -160f, lightZ = 1000f,
                    lightRadius = 800f, outline = CouiShadowOutline.Oval, radius = 20f, clipping = true,
                )
                shadowRenderer.draw(
                    canvas = nativeCanvas, slot = 0, width = 88f, height = 32f,
                    sx = 1.08f, sy = 0.94f, windowX = 32f, windowY = 32f, alpha = 1f,
                    color = 0x28000000, elevation = 24f, lightY = -160f, lightZ = 1000f,
                    lightRadius = 800f, outline = CouiShadowOutline.SmoothCapsule, radius = 16f, clipping = true,
                )
                shadowRenderer.draw(
                    canvas = nativeCanvas, slot = 0, width = 64f, height = 40f,
                    sx = 1f, sy = 1f, windowX = 0f, windowY = 0f, alpha = 1f,
                    color = 0x28000000, elevation = 16f, lightY = -160f, lightZ = 1000f,
                    lightRadius = 600f, outline = CouiShadowOutline.RoundRect, radius = 10f, clipping = false,
                )
            }
            drawWarmupLayer(layer, 128f, 64f, occludedByHost)
        }
    }
}

/**
 * Bucket 1: SpotlightShader with ALL three real BlendModes (`Overlay`, `Plus`, `SrcOver`).
 */
@RequiresApi(33)
@Composable
private fun WarmSpotlightBucket(occludedByHost: Boolean) {
    val shader = remember { runCatching { RuntimeShader(SpotlightShader) }.getOrNull() }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val layer = rememberGraphicsLayer()
    if (shader == null) return
    WarmupSurfaceBox(widthPx = 48, heightPx = 48, occludedByHost = occludedByHost) {
        runCatching {
            layer.clip = true
            layer.blendMode = BlendMode.SrcOver
            layer.record(size = IntSize(48, 48)) {
                val dim = 48f
                drawRect(Color(0xFF808080))
                val nativeCanvas = drawContext.canvas.nativeCanvas
                shader.setFloatUniform("resolution", dim, dim)
                shader.setFloatUniform("u_lightPosAndHeight", dim * 0.5f, dim * 0.5f, dim, 0.8f)
                shader.setFloatUniform("u_lightColorAndAmbient", 1f, 1f, 1f, 0.4f)
                shader.setFloatUniform("u_lightingParams", 0.4f, 60f, 0.08f, 1f)
                paint.shader = shader
                for (mode in listOf(BlendMode.Overlay, BlendMode.Plus, BlendMode.SrcOver)) {
                    paint.asComposePaint().blendMode = mode
                    nativeCanvas.drawRect(0f, 0f, dim, dim, paint)
                }
            }
            drawWarmupLayer(layer, 48f, 48f, occludedByHost)
        }
    }
}

/**
 * Bucket 2: SharedFloatingResources.caustic (`CouiCausticShader`) for both destination-fill (`Src`)
 * and foreground composition (`SrcOver`) at exact 1:1 scale.
 */
@RequiresApi(34)
@Composable
private fun WarmFloatingCausticBucket(occludedByHost: Boolean) {
    val effects = remember {
        runCatching {
            listOf(
                Pair(
                    BlendMode.Src,
                    SharedFloatingResources.caustic.createEffect {
                        setIntUniform("u_foregroundComposition", 0)
                        setFloatUniform("u_offset", 0f, 0f)
                        setFloatUniform("u_invScale", 1f, 1f)
                        setFloatUniform("u_commonArray", floatArrayOf(0f, 0f, 0f, 0f, 128f, 64f, 32f, 0f, 0f, 0f, 0f, 0f))
                        setFloatUniform("u_pyrolysisArray", floatArrayOf(1f, 1f, 1f, 0.3f, 0f, 0f, 0f, 12f, 16f, 0.6f, 0.6f, 18f, 0.45f, 0.6f))
                    },
                ),
                Pair(
                    BlendMode.SrcOver,
                    SharedFloatingResources.caustic.createEffect {
                        setIntUniform("u_foregroundComposition", 1)
                        setFloatUniform("u_offset", 0f, 0f)
                        setFloatUniform("u_invScale", 1f, 1f)
                        setFloatUniform("u_commonArray", floatArrayOf(0f, 0f, 0f, 0f, 128f, 64f, 32f, 0f, 0f, 0f, 0f, 0f))
                        setFloatUniform("u_pyrolysisArray", floatArrayOf(1f, 1f, 1f, 0.3f, 0f, 0f, 0f, 12f, 16f, 0.6f, 0.6f, 18f, 0.45f, 0.6f))
                    },
                ),
            )
        }.getOrDefault(emptyList())
    }
    val backdropLayer = rememberGraphicsLayer()
    val layers = effects.map { rememberGraphicsLayer() }
    WarmupSurfaceBox(widthPx = 128, heightPx = 64, occludedByHost = occludedByHost) {
        recordWarmupBackdrop(backdropLayer, 128, 64)
        effects.forEachIndexed { idx, (blendMode, effect) ->
            runCatching {
                val layer = layers[idx]
                layer.clip = true
                layer.blendMode = blendMode
                layer.renderEffect = effect.asComposeRenderEffect()
                layer.record(size = IntSize(128, 64)) {
                    drawLayer(backdropLayer)
                }
                drawWarmupLayer(layer, 128f, 64f, occludedByHost)
            }
        }
    }
}

/**
 * Draw the same patch graph as the live Dock, including the attachment's samples of the
 * capsule and caustics. The closing poses cover the two-material and capsule-only branches.
 */
@RequiresApi(34)
@Composable
private fun WarmDockStep(dark: Boolean, plusAttached: Boolean) {
    val density = LocalDensity.current
    val contour = LocalCouiContourGlowEnabled.current
    val backdrop = rememberCouiBackdrop(diagnosticName = "warmup-dock")
    val renderer = remember { runCatching { CouiFloatingRenderer.pair() }.getOrNull() } ?: return
    val menuContent = rememberGraphicsLayer()
    val plusContent = rememberGraphicsLayer()
    val accent = Color(0xFF3399FF)
    val style = remember(dark, density, contour) {
        CouiDockStyle.reference(
            dark = dark, selectedColor = accent, unselectedColor = Color.Black,
            density = density.density, contourGlowEnabled = contour,
        )
    }
    val extension = with(density) { 4.dp.roundToPx() }
    val materials = remember(style, dark, extension) {
        listOf(
            style.material.copy(index = 1, extension = extension),
            CouiFabDefaults.translucentMaterial(accent, dark, extension).copy(blurRadius = style.material.blurRadius),
        )
    }
    val shadows = remember(style, density, contour) {
        listOf(style.shadow, CouiFabDefaults.shadow(accent, density.density, contour))
    }
    val height = CouiDockDefaults.barHeight
    val plusSize = CouiDockDefaults.plusSize
    val surfaces = remember(density, plusAttached) {
        with(density) {
            listOf(
                CouiFloatingSurface(bounds = Rect(Offset.Zero, Size(115.dp.toPx(), height.toPx()))),
                CouiFloatingSurface(
                    bounds = Rect(Offset(74.dp.toPx(), 0f), Size(plusSize.toPx(), height.toPx())),
                    scaleX = 0.8f, scaleY = 0.8f, cornerWeight = 2f,
                    alpha = 0.7f, visible = plusAttached,
                ),
            )
        }
    }
    Box(Modifier.size(154.dp, 100.dp).clipToBounds()) {
        Canvas(Modifier.matchParentSize().couiBackdrop(backdrop)) {
            drawRect(WarmupBackdropBrush)
        }
        val shapes = remember(style.shape) { listOf(style.shape, CouiTopAppBarButtonDefaults.circleShape) }
        val content = remember(menuContent, plusContent) { listOf(menuContent, plusContent) }
        Box(
            Modifier.offset(12.dp, 20.dp).size(130.dp, height)
                .couiFloatingPair(
                    backdrop = backdrop, renderer = renderer, materials = materials,
                    shadows = shadows, shapes = shapes, contentLayers = content,
                    contourGlowEnabled = contour,
                ) { surfaces },
        )
    }
}

/**
 * Warms both surfaces of a `twoBall` fusion pair (`index = 1` anchor + `index = 2` attachment)
 * at exact 1:1 native pixel scale so neither horizontal Dock fusion nor vertical Return-Date
 * fusion misses its Vulkan pipeline on the first split/merge animation.
 */
@RequiresApi(34)
@Composable
private fun WarmTwoBallPairEffectStep(
    occludedByHost: Boolean,
    materials: List<Pair<Int, CouiFloatingMaterial>>,
    foregroundComposition: Boolean,
    verticalFusion: Boolean,
) {
    val density = LocalDensity.current.density
    val effects = remember(density, materials, foregroundComposition, verticalFusion) {
        materials.mapNotNull { (materialIndex, material) ->
            runCatching {
                buildTwoBallWarmupEffect(material, density, materialIndex, foregroundComposition, verticalFusion)
            }.getOrNull()
        }
    }
    val backdropLayer = rememberGraphicsLayer()
    val layers = effects.map { rememberGraphicsLayer() }
    if (effects.isEmpty()) return

    WarmupSurfaceBox(widthPx = 192, heightPx = 96, occludedByHost = occludedByHost) {
        recordWarmupBackdrop(backdropLayer, 192, 96)
        effects.forEachIndexed { idx, effect ->
            runCatching {
                val layer = layers[idx]
                layer.clip = true
                layer.blendMode = if (foregroundComposition) BlendMode.SrcOver else BlendMode.Src
                layer.renderEffect = effect.asComposeRenderEffect()
                layer.record(size = IntSize(192, 96)) {
                    drawLayer(backdropLayer)
                }
                drawWarmupLayer(layer, 192f, 96f, occludedByHost)
            }
        }
    }
}

@RequiresApi(34)
@Composable
private fun WarmTwoBallDimmedAndSearchStep(occludedByHost: Boolean, dark: Boolean) {
    val density = LocalDensity.current.density
    val effects = remember(density, dark) {
        runCatching {
            val dimmedDock = dockMaterial(dark).copy(sampleBrightness = 0.94f, index = 1)
            val searchPair = CouiFloatingMaterial(
                firstColor = Color(0x66333333), firstBlendMode = AndroidBlendMode.COLOR_DODGE,
                secondColor = Color(0x99F5F5F5), secondBlendMode = AndroidBlendMode.LUMINOSITY,
                edgeAlpha = 0.2f, innerGlowAlpha = 0.1f, blurRadius = 0f, index = 1,
            )
            listOf(
                BlendMode.Src to buildTwoBallWarmupEffect(dimmedDock, density, materialIndex = 1, foregroundComposition = false),
                BlendMode.Src to buildTwoBallWarmupEffect(searchPair, density, materialIndex = 1, foregroundComposition = false),
            )
        }.getOrDefault(emptyList())
    }
    val backdropLayer = rememberGraphicsLayer()
    val layers = effects.map { rememberGraphicsLayer() }
    WarmupSurfaceBox(widthPx = 192, heightPx = 96, occludedByHost = occludedByHost) {
        recordWarmupBackdrop(backdropLayer, 192, 96)
        effects.forEachIndexed { idx, (blendMode, effect) ->
            runCatching {
                val layer = layers[idx]
                layer.clip = true
                layer.blendMode = blendMode
                layer.renderEffect = effect.asComposeRenderEffect()
                layer.record(size = IntSize(192, 96)) {
                    drawLayer(backdropLayer)
                }
                drawWarmupLayer(layer, 192f, 96f, occludedByHost)
            }
        }
    }
}

/**
 * Single `standalone` warmup step at exact 1:1 native pixel scale. When [includeViewportClip] is
 * true, also draws a viewport-edge-clipped pass matching a TopBar button sliding off screen.
 */
@RequiresApi(34)
@Composable
private fun WarmStandaloneStep(
    occludedByHost: Boolean,
    material: CouiFloatingMaterial,
    foregroundComposition: Boolean,
    includeViewportClip: Boolean,
) {
    val effect = remember(material, foregroundComposition) {
        runCatching { buildStandaloneWarmupEffect(material, foregroundComposition) }.getOrNull()
    }
    val backdropLayer = rememberGraphicsLayer()
    val layer = rememberGraphicsLayer()
    if (effect == null) return

    WarmupSurfaceBox(widthPx = 128, heightPx = 64, occludedByHost = occludedByHost) {
        recordWarmupBackdrop(backdropLayer, 128, 64)
        runCatching {
            layer.clip = true
            layer.blendMode = if (foregroundComposition) BlendMode.SrcOver else BlendMode.Src
            layer.renderEffect = effect.asComposeRenderEffect()
            layer.record(size = IntSize(128, 64)) {
                drawLayer(backdropLayer)
            }
            drawWarmupLayer(layer, 128f, 64f, occludedByHost)
            if (includeViewportClip && occludedByHost) {
                translate(left = -28f) {
                    drawLayer(layer)
                }
            }
        }
    }
}

/**
 * Single `CouiGradientBlur` (`gradientGaussianShader`) pass at exact 1:1 scale so each heavy loop
 * shader gets its own frame budget instead of compiling 5 loop shaders back-to-back.
 */
@RequiresApi(33)
@Composable
private fun WarmSingleGradientBlurStep(
    occludedByHost: Boolean,
    radiusPx: Float,
    speed: Float?,
    tint: Boolean,
    dark: Boolean,
) {
    val effect = remember(radiusPx, speed, tint, dark) {
        runCatching {
            val kernel = gradientKernelRadius(radiusPx)
            val shader = RuntimeShader(gradientGaussianShader(kernel, speed, tint)).apply {
                setFloatUniform("in_blurOffset", if (tint) 0f else 2f, if (tint) 2f else 0f)
                setFloatUniform("inputSize", 96f, 96f)
                setFloatUniform("gradientAxis", 0f, 1f)
                setFloatUniform("gradientTop", 0f)
                setFloatUniform("gradientHeight", 96f)
                setFloatUniform("in_random", 0.5f)
                if (tint) {
                    val tintColor = if (dark) Color(0xFF141416) else Color(0xFFF2F3F5)
                    setColorUniform("tintColor", tintColor.toColorLong())
                    setFloatUniform("tintBounds", 0f, 96f)
                    setFloatUniform("backgroundOpacity", 1f)
                    setIntUniform("darkTint", if (dark) 1 else 0)
                }
            }
            RenderEffect.createRuntimeShaderEffect(shader, "child")
        }.getOrNull()
    }
    val backdropLayer = rememberGraphicsLayer()
    val layer = rememberGraphicsLayer()
    if (effect == null) return

    WarmupSurfaceBox(widthPx = 96, heightPx = 96, occludedByHost = occludedByHost) {
        recordWarmupBackdrop(backdropLayer, 96, 96)
        runCatching {
            layer.compositingStrategy = CompositingStrategy.Offscreen
            layer.clip = true
            layer.blendMode = BlendMode.SrcOver
            layer.renderEffect = effect.asComposeRenderEffect()
            layer.record(size = IntSize(96, 96)) {
                drawLayer(backdropLayer)
            }
            drawWarmupLayer(layer, 96f, 96f, occludedByHost)
        }
    }
}

/**
 * Bucket 10: CouiContour across BOTH SkSL programs (`CouiContourShader` Button/Menu &
 * `couiFloatingContourShader` MaterialCapsule) at 1:1 scale.
 */
@RequiresApi(33)
@Composable
private fun WarmContourBucket(occludedByHost: Boolean) {
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val buttonContour = remember { runCatching { CouiContour(style = CouiContourStyle.Button) }.getOrNull() }
    val menuContour = remember { runCatching { CouiContour(style = CouiContourStyle.Menu) }.getOrNull() }
    val capsuleContour = remember { runCatching { CouiContour(style = CouiContourStyle.MaterialCapsule) }.getOrNull() }
    val layer = rememberGraphicsLayer()
    WarmupSurfaceBox(widthPx = 64, heightPx = 32, occludedByHost = occludedByHost) {
        runCatching {
            layer.clip = true
            layer.blendMode = BlendMode.SrcOver
            layer.record(size = IntSize(64, 32)) {
                val nativeCanvas = drawContext.canvas.nativeCanvas
                if (buttonContour != null) {
                    paint.shader = buttonContour.shader(
                        size = Size(64f, 32f), density = density, radiusPx = 16f, cornerWeight = 1f,
                        surfaceColor = Color.Transparent, innerGlowAlpha = 0.1f, lineAlpha = 0.5f,
                        effectAlpha = 1f, lineWidthPx = 2.5f * density,
                    )
                    nativeCanvas.drawRect(0f, 0f, 64f, 32f, paint)
                }
                if (menuContour != null) {
                    paint.shader = menuContour.shader(
                        size = Size(64f, 32f), density = density, radiusPx = 12f, cornerWeight = 2f,
                        surfaceColor = Color.Transparent, innerGlowAlpha = 0.05f, lineAlpha = 0.5f,
                        effectAlpha = 1f, lineWidthPx = 2.5f * density,
                    )
                    nativeCanvas.drawRect(0f, 0f, 64f, 32f, paint)
                }
                if (capsuleContour != null) {
                    paint.shader = capsuleContour.shader(
                        size = Size(64f, 32f), density = density, radiusPx = 16f, cornerWeight = 1f,
                        surfaceColor = Color.Transparent, innerGlowAlpha = 0.1f, lineAlpha = 0.5f,
                        effectAlpha = 1f, lineWidthPx = 2.5f * density,
                    )
                    nativeCanvas.drawRect(0f, 0f, 64f, 32f, paint)
                }
            }
            drawWarmupLayer(layer, 64f, 32f, occludedByHost)
        }
    }
}

/**
 * Buckets 11 & 12: Split Kawase + primary `CouiMaterial` (`ColorDodge`) and secondary `CouiMaterial`
 * (`Overlay`) into two light steps at 1:1 scale.
 */
@RequiresApi(33)
@Composable
private fun WarmKawaseAndMaterialStep(occludedByHost: Boolean, primary: Boolean) {
    val effects = remember(primary) {
        runCatching {
            if (primary) {
                val down = RuntimeShader(KawaseDownsampleShader).apply {
                    setFloatUniform("inputSize", 64f, 64f)
                    setFloatUniform("inputScale", 2f, 2f)
                    setFloatUniform("outputSize", 32f, 32f)
                }
                val pass = RuntimeShader(KawasePassShader).apply {
                    setFloatUniform("inputSize", 32f, 32f)
                    setFloatUniform("in_blurOffset", 1.5f)
                }
                listOf(
                    RenderEffect.createRuntimeShaderEffect(down, "child"),
                    RenderEffect.createRuntimeShaderEffect(pass, "child"),
                    createCouiMaterialRenderEffect(
                        mix = Color(0xDC909090), blend = Color(0x509F9F9F),
                        blendMode = CouiMaterialBlendMode.ColorDodge, rgbMix = true, slightDither = true,
                        resolvedTint = Color.Transparent,
                    ),
                    createCouiMaterialRenderEffect(
                        mix = Color(0xDC909090), blend = Color(0x509F9F9F),
                        blendMode = CouiMaterialBlendMode.ColorDodge, rgbMix = true, slightDither = true,
                        resolvedTint = resolveCouiThemeTint(Color(0xFF3399FF)),
                    ),
                )
            } else {
                listOf(
                    createCouiMaterialRenderEffect(
                        mix = Color(0x99CDCDCD), blend = Color(0xBFEEEEEE),
                        blendMode = CouiMaterialBlendMode.Overlay, rgbMix = false, slightDither = false,
                        resolvedTint = Color.Transparent,
                    ),
                    createCouiMaterialRenderEffect(
                        mix = Color(0x99CDCDCD), blend = Color(0xBFEEEEEE),
                        blendMode = CouiMaterialBlendMode.Overlay, rgbMix = false, slightDither = false,
                        resolvedTint = resolveCouiThemeTint(Color(0xFF3399FF)),
                    ),
                )
            }
        }.getOrDefault(emptyList())
    }
    val backdropLayer = rememberGraphicsLayer()
    val layers = effects.map { rememberGraphicsLayer() }
    WarmupSurfaceBox(widthPx = 64, heightPx = 64, occludedByHost = occludedByHost) {
        recordWarmupBackdrop(backdropLayer, 64, 64)
        effects.forEachIndexed { idx, effect ->
            runCatching {
                val layer = layers[idx]
                layer.compositingStrategy = CompositingStrategy.Offscreen
                layer.clip = true
                layer.blendMode = BlendMode.SrcOver
                layer.renderEffect = effect.asComposeRenderEffect()
                layer.record(size = IntSize(64, 64)) {
                    drawLayer(backdropLayer)
                }
                drawWarmupLayer(layer, 64f, 64f, occludedByHost)
            }
        }
    }
}

/**
 * Buckets 13 & 14: Single `CouiEdge` shader per step (previously packed 2 heavy `CouiEdge` +
 * `CouiMetaball` shaders into one 218ms frame).
 */
@RequiresApi(33)
@Composable
private fun WarmSingleEdgeStep(occludedByHost: Boolean, dark: Boolean) {
    val density = LocalDensity.current.density
    val effect = remember(density, dark) {
        runCatching {
            if (dark) {
                CouiEdge(
                    style = CouiEdgeStyle.Dark, radiusPx = 12f * density, cornerWeight = 2f,
                    mix = Color(0x99262626), blend = Color(0x99262626), innerGlowAlpha = 0.08f,
                    themeTint = Color(0xFF3399FF),
                ).renderEffect(Size(64f, 64f), density)
            } else {
                CouiEdge(
                    style = CouiEdgeStyle.Light, radiusPx = 12f * density, cornerWeight = 2f,
                    mix = Color(0x99CDCDCD), blend = Color(0xBFEEEEEE), innerGlowAlpha = 0.08f,
                    themeTint = Color.Transparent,
                ).renderEffect(Size(64f, 64f), density)
            }
        }.getOrNull()
    }
    val backdropLayer = rememberGraphicsLayer()
    val layer = rememberGraphicsLayer()
    if (effect == null) return

    WarmupSurfaceBox(widthPx = 64, heightPx = 64, occludedByHost = occludedByHost) {
        recordWarmupBackdrop(backdropLayer, 64, 64)
        runCatching {
            layer.clip = true
            layer.blendMode = BlendMode.SrcOver
            layer.renderEffect = effect.asComposeRenderEffect()
            layer.record(size = IntSize(64, 64)) {
                drawLayer(backdropLayer)
            }
            drawWarmupLayer(layer, 64f, 64f, occludedByHost)
        }
    }
}

/**
 * Bucket 15: CouiMetaballRenderer (`SrcOver` & `DstIn`) isolated into its own light step at 1:1 scale.
 */
@RequiresApi(33)
@Composable
private fun WarmMetaballStep(occludedByHost: Boolean) {
    val metaball = remember { runCatching { CouiMetaballRenderer() }.getOrNull() }
    val metaballLayer = rememberGraphicsLayer()
    if (metaball == null) return

    WarmupSurfaceBox(widthPx = 96, heightPx = 48, occludedByHost = occludedByHost) {
        runCatching {
            metaballLayer.compositingStrategy = CompositingStrategy.Offscreen
            metaballLayer.clip = true
            metaballLayer.record(size = IntSize(96, 48)) {
                val first = CouiMetaballBody(Offset(28f, 24f), Size(40f, 32f), 12f)
                val second = CouiMetaballBody(Offset(68f, 24f), Size(32f, 32f), 16f)
                metaball.draw(this, first, second, Color.White, blendRangePx = 18f, blendMode = BlendMode.SrcOver, size = Size(96f, 48f))
                metaball.draw(this, first, second, Color.White, blendRangePx = 18f, blendMode = BlendMode.DstIn, size = Size(96f, 48f))
            }
            drawWarmupLayer(metaballLayer, 96f, 48f, occludedByHost)
        }
    }
}

@RequiresApi(34)
private fun buildStandaloneWarmupEffect(
    material: CouiFloatingMaterial,
    foregroundComposition: Boolean,
): RenderEffect {
    val w = 128f
    val h = 64f
    val ball = floatArrayOf(w * 0.5f, h * 0.5f, 44f, 24f, 24f, 1f, 1f, 1f)
    val common = floatArrayOf(w * 0.5f, h * 0.5f, ball[0], ball[1], ball[2], ball[3], ball[4], ball[5], ball[6], ball[7], h, 0f)
    val shapeCtx = floatingShapeContext(ball[2], ball[3], ball[5], ball[4])
    val edge = floatingEdge(ball, 4f, material.edgeAlpha, material.strokeType)
    val glow = floatingInnerGlow(ball, material.innerGlowAlpha, material.strokeType, 1f)
    val shadowCtx = floatingShadowShapeContext(ball, glow)
    val input = couiControlMaterialEffect(material)
    val standalone = SharedFloatingResources.standalone.createEffect {
        setFloatUniform("u_size", w, h)
        setFloatUniform("u_alpha", 1f)
        setFloatUniform("uUseMenuLightEdge", 0f)
        setFloatUniform("u_commonArray", common)
        setFloatUniform("u_baseShapeCtxArray", shapeCtx)
        setFloatUniform("u_edgeArray", edge)
        setFloatUniform("u_shadowArray", glow)
        setFloatUniform("u_shadowShapeCtxArray", shadowCtx)
        setColorUniform("u_color", AndroidColor.TRANSPARENT)
        setColorUniform("u_themeTint", AndroidColor.TRANSPARENT)
    }
    val chained = RenderEffect.createChainEffect(standalone, input)
    return if (foregroundComposition) chained else
        RenderEffect.createBlendModeEffect(SharedFloatingResources.destinationEffect, chained, AndroidBlendMode.SRC_OVER)
}

@RequiresApi(34)
private fun buildTwoBallWarmupEffect(
    material: CouiFloatingMaterial,
    density: Float,
    materialIndex: Int,
    foregroundComposition: Boolean,
    verticalFusion: Boolean = false,
    alpha: Float = 1f,
    ball2Scale: Float = 1f,
): RenderEffect {
    val w = 192f
    val h = 96f
    val ball1 = floatArrayOf(68f, h * 0.5f, 48f, 32f, 32f, 1f, 1f, 1f)
    val ball2 = floatArrayOf(136f, h * 0.5f, 32f, 32f, 32f, 2f, ball2Scale, ball2Scale)
    val activeBall = if (materialIndex == 1) ball1 else ball2
    val common = floatArrayOf(
        w * 0.5f, h * 0.5f,
        activeBall[0], activeBall[1], activeBall[2], activeBall[3], activeBall[4], activeBall[5], activeBall[6], activeBall[7],
        h, 0f,
    )
    val shape1 = floatingShapeContext(ball1[2], ball1[3], ball1[5], ball1[4])
    val shape2 = floatingShapeContext(ball2[2], ball2[3], ball2[5], ball2[4])
    val edge = floatingEdge(activeBall, material.edgeWidthDp * density, material.edgeAlpha, material.strokeType)
    val glow = floatingInnerGlow(activeBall, material.innerGlowAlpha, material.strokeType, 1f)
    val shadowCtx = floatingShadowShapeContext(activeBall, glow)
    val pairCmp = floatingPair(ball1, ball2, 4f * density, verticalFusion)
    val input = couiControlMaterialEffect(material)
    val twoBall = SharedFloatingResources.twoBall.createEffect {
        setFloatUniform("u_size", w, h)
        setFloatUniform("u_alpha", alpha)
        setFloatUniform("uUseMenuLightEdge", 0f)
        setFloatUniform("u_commonArray", common)
        setIntUniform("MATERIAL_INDEX", materialIndex)
        setFloatUniform("u_ball1Array", ball1)
        setFloatUniform("u_ball1ShapeCtxArray", shape1)
        setFloatUniform("u_ball2Array", ball2)
        setFloatUniform("u_ball2ShapeCtxArray", shape2)
        setFloatUniform("u_preCmpArray12", pairCmp)
        setFloatUniform("u_edgeArray", edge)
        setFloatUniform("u_shadowArray", glow)
        setFloatUniform("u_shadowShapeCtxArray", shadowCtx)
        setColorUniform("u_color", AndroidColor.TRANSPARENT)
        setColorUniform("u_themeTint", AndroidColor.TRANSPARENT)
    }
    val chained = RenderEffect.createChainEffect(twoBall, input)
    return if (foregroundComposition) chained else
        RenderEffect.createBlendModeEffect(SharedFloatingResources.destinationEffect, chained, AndroidBlendMode.SRC_OVER)
}
