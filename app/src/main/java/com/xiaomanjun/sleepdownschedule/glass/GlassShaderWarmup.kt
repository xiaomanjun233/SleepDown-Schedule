package com.xiaomanjun.sleepdownschedule.glass

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.Trace
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePaint
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.backdrops.layerBackdrop
import com.sleepdown.backdrop.backdrops.rememberLayerBackdrop
import com.sleepdown.backdrop.drawBackdrop
import com.sleepdown.backdrop.effects.blur
import com.sleepdown.backdrop.effects.lens
import com.sleepdown.backdrop.effects.runtimeShaderEffect
import com.sleepdown.backdrop.effects.textureLensShaderSource
import com.sleepdown.backdrop.highlight.Highlight
import com.sleepdown.backdrop.highlight.HighlightStyle
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.glass.ui.nexioProgressiveBlur
import com.xiaomanjun.sleepdownschedule.glass.ui.progressiveBlurShaderSource
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * On-demand GPU pipeline precompiler for Liquid Glass AGSL shaders.
 *
 * Unlike Flutter Impeller (which compiles `.frag` shaders offline into SPIR-V), Android's HWUI +
 * Skia compiles `RuntimeShader` / `RenderEffect` pipelines lazily on the first hardware-accelerated
 * GPU draw pass and persists the driver binaries in `code_cache/`. This coordinator draws each
 * Liquid Glass shader bucket once at 1:1 native pixel scale behind an opaque host surface and
 * records a fingerprint-keyed stamp in `code_cache/` so subsequent launches are a zero-cost no-op.
 */
object GlassShaderWarmup {
    private const val WARMUP_SCHEMA_VERSION = 1
    private const val TOTAL_BUCKETS = 3
    private const val ALL_BUCKETS_MASK = (1 shl TOTAL_BUCKETS) - 1

    internal const val BUCKET_GLASS_OPTICS = 0
    internal const val BUCKET_LENS_AND_HIGHLIGHT = 1
    internal const val BUCKET_PROGRESSIVE_AND_TEXTURE = 2

    private val completedBucketMask = AtomicInteger(0)
    private val sentinelWritten = AtomicBoolean(false)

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
            "glass_vk_pipeline_warm_v${WARMUP_SCHEMA_VERSION}_$fingerprintTag.stamp",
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

    fun needsWarmup(context: Context?): Boolean = nextPendingBucket(context) >= 0

    internal fun nextPendingBucket(context: Context? = null): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isRobolectric()) {
            diskCacheCold = false
            completedBucketMask.set(ALL_BUCKETS_MASK)
            return -1
        }
        hydrateSentinelState(context)
        if (!diskCacheCold) return -1
        val mask = completedBucketMask.get()
        for (index in 0 until TOTAL_BUCKETS) {
            if ((mask and (1 shl index)) == 0) return index
        }
        return -1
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
        Thread(
            {
                runCatching {
                    file.parentFile?.mkdirs()
                    file.writeText("v$WARMUP_SCHEMA_VERSION")
                }
            },
            "glass-warm-sentinel",
        ).apply {
            isDaemon = true
            start()
        }
    }
}

private val glassWarmupTraceIds = AtomicInteger()

@RequiresApi(29)
private class GlassWarmupFrame(private val view: View, private val label: String) {
    private val submitted = CompletableDeferred<Unit>()
    private val traceId = glassWarmupTraceIds.incrementAndGet()
    private var observer: ViewTreeObserver? = null
    private val onCommit = Runnable { submitted.complete(Unit) }

    fun registerForDraw() {
        if (observer != null || !view.isAttachedToWindow || !view.isHardwareAccelerated) return
        val tree = view.viewTreeObserver
        if (!tree.isAlive) return
        tree.registerFrameCommitCallback(onCommit)
        observer = tree
        view.postInvalidateOnAnimation()
    }

    suspend fun awaitSubmission(): Boolean {
        Trace.beginAsyncSection(label, traceId)
        return try {
            withTimeoutOrNull(1_500L) {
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

/** Runs all pending Liquid Glass shader buckets behind an opaque host surface (onboarding). */
@Composable
fun GlassCoveredShaderWarmup(darkTheme: Boolean, onFinished: () -> Unit) {
    GlassWindowShaderWarmup(
        ready = true,
        darkTheme = darkTheme,
        settleFrames = 0,
        gapFrames = 0,
        timeLimitMillis = 6_000L,
        onFinished = onFinished,
    )
}

/** Steps through pending Liquid Glass shader buckets on idle frames behind an opaque host. */
@Composable
fun GlassIdleShaderWarmup(ready: Boolean, darkTheme: Boolean) {
    GlassWindowShaderWarmup(
        ready = ready,
        darkTheme = darkTheme,
        settleFrames = 4,
        gapFrames = 6,
    )
}

@Composable
private fun GlassWindowShaderWarmup(
    ready: Boolean,
    darkTheme: Boolean,
    settleFrames: Int,
    gapFrames: Int,
    timeLimitMillis: Long? = null,
    onFinished: (() -> Unit)? = null,
) {
    val latestFinished by rememberUpdatedState(onFinished)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        val focused = LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(ready, focused) {
            if (ready && focused) latestFinished?.invoke()
        }
        return
    }
    GlassWindowShaderWarmupApi33(
        ready = ready,
        darkTheme = darkTheme,
        settleFrames = settleFrames,
        gapFrames = gapFrames,
        timeLimitMillis = timeLimitMillis,
        onFinished = onFinished,
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun GlassWindowShaderWarmupApi33(
    ready: Boolean,
    darkTheme: Boolean,
    settleFrames: Int,
    gapFrames: Int,
    timeLimitMillis: Long? = null,
    onFinished: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val focused = LocalWindowInfo.current.isWindowFocused
    val supported = !Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    val canDraw = ready && focused && supported && view.isHardwareAccelerated
    var currentFrame by remember { mutableStateOf<Pair<Int, GlassWarmupFrame>?>(null) }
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
                val next = GlassShaderWarmup.nextPendingBucket(context)
                if (next < 0) return
                val frame = GlassWarmupFrame(view, "Glass.Warmup.Bucket.$next")
                currentFrame = next to frame
                if (!frame.awaitSubmission()) return
                currentFrame = null
                GlassShaderWarmup.markBucketDone(next, context)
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
        DisposableEffect(frame) {
            onDispose { frame.dispose() }
        }
        Box(
            Modifier.onGloballyPositioned {
                if (it.size.width > 0 && it.size.height > 0) frame.registerForDraw()
            },
        ) {
            when (bucket) {
                GlassShaderWarmup.BUCKET_GLASS_OPTICS -> WarmGlassOpticsBucket(darkTheme)
                GlassShaderWarmup.BUCKET_LENS_AND_HIGHLIGHT -> WarmGlassLensAndHighlightBucket()
                GlassShaderWarmup.BUCKET_PROGRESSIVE_AND_TEXTURE -> WarmGlassProgressiveAndTextureBucket(darkTheme)
            }
        }
    }
}

private val GlassWarmupBackdropBrush = Brush.linearGradient(
    colors = listOf(Color(0xFFD6E4F7), Color(0xFFF3E2F7), Color(0xFFFDE6D2)),
    start = Offset.Zero,
    end = Offset(128f, 64f),
)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun WarmGlassOpticsBucket(darkTheme: Boolean) {
    val density = LocalDensity.current
    val backdrop = rememberLayerBackdrop()
    val pillShape = remember { RoundedCornerShape(24.dp) }
    val rim = remember(darkTheme) { GlassRimSpec.control(dark = darkTheme) }
    val controlMaterial = remember(darkTheme, rim) {
        GlassMaterialSpec.pill().copy(materialTier = GlassMaterialTier.Control, rim = rim)
    }
    val boxSize = Modifier.size(with(density) { 128.toDp() }, with(density) { 64.toDp() })

    Box(boxSize.clipToBounds()) {
        Canvas(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            drawRect(GlassWarmupBackdropBrush)
            drawCircle(Color(0xFF4A90E2), radius = size.height * 0.35f, center = Offset(size.width * 0.35f, size.height * 0.5f))
        }
        // Quality path: blur + SleepDownGlassOptics with lens refraction.
        Box(
            Modifier.matchParentSize().drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                effects = {
                    blur(10.dp.toPx())
                    glassOptics(
                        material = controlMaterial,
                        rim = rim,
                        dark = darkTheme,
                        lensHeight = 12.dp.toPx(),
                        lensAmount = 20.dp.toPx(),
                    )
                },
            ),
        )
        // Clear Frosted path: blur + SleepDownGlassOptics without lens refraction.
        Box(
            Modifier.matchParentSize().drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                effects = {
                    blur(12.dp.toPx())
                    glassOptics(
                        material = controlMaterial,
                        rim = rim,
                        dark = !darkTheme,
                        lensHeight = 0f,
                        lensAmount = 0f,
                    )
                },
            ),
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun WarmGlassLensAndHighlightBucket() {
    val density = LocalDensity.current
    val backdrop = rememberLayerBackdrop()
    val pillShape = remember { RoundedCornerShape(24.dp) }
    val boxSize = Modifier.size(with(density) { 128.toDp() }, with(density) { 64.toDp() })
    val envelope = remember {
        GlassTransitionEnvelope(Rect(0f, 0f, 128f, 64f))
    }
    val insetGeometry = remember {
        GlassTransitionGeometry(Rect(8f, 8f, 120f, 56f), 24f)
    }

    Box(boxSize.clipToBounds()) {
        Canvas(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            drawRect(GlassWarmupBackdropBrush)
        }
        // Kyant RoundedRectRefraction + HighlightStyle.Ambient.
        Box(
            Modifier.matchParentSize().drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                highlight = { Highlight(style = HighlightStyle.Ambient) },
                effects = {
                    lens(12.dp.toPx(), 20.dp.toPx(), depthEffect = true, chromaticAberration = false)
                },
            ),
        )
        // Kyant RoundedRectDispersion + HighlightStyle.Default.
        Box(
            Modifier.matchParentSize().drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                highlight = { Highlight(style = HighlightStyle.Default()) },
                effects = {
                    lens(12.dp.toPx(), 20.dp.toPx(), depthEffect = true, chromaticAberration = true)
                },
            ),
        )
        // SleepDown GlassInsetLens (non-dispersion & dispersion).
        Box(
            Modifier.matchParentSize().drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                effects = {
                    insetRoundedRectLens(
                        envelope = envelope,
                        geometry = { insetGeometry },
                        refractionHeight = 10.dp.toPx(),
                        refractionAmount = 16.dp.toPx(),
                        chromaticAberration = false,
                    )
                },
            ),
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun WarmGlassProgressiveAndTextureBucket(darkTheme: Boolean) {
    val density = LocalDensity.current
    val backdrop = rememberLayerBackdrop()
    val boxSize = Modifier.size(with(density) { 96.toDp() }, with(density) { 96.toDp() })
    val tintColor = if (darkTheme) Color(0xFF141416) else Color(0xFFF2F3F5)
    val textureShaders = remember {
        runCatching {
            val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
                eraseColor(0xFF5A8DEE.toInt())
            }
            val bmpShader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            listOf(false, true).map { dispersion ->
                RuntimeShader(textureLensShaderSource(dispersion)).apply {
                    setInputShader("content", bmpShader)
                    setFloatUniform("size", 64f, 64f)
                    setFloatUniform("offset", 0f, 0f)
                    setFloatUniform("cornerRadii", floatArrayOf(16f, 16f, 16f, 16f))
                    setFloatUniform("refractionHeight", 10f)
                    setFloatUniform("refractionAmount", -16f)
                    setFloatUniform("depthEffect", 0f)
                    if (dispersion) setFloatUniform("chromaticAberration", 1f)
                }
            }
        }.getOrDefault(emptyList())
    }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }

    Box(boxSize.clipToBounds()) {
        Canvas(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            drawRect(GlassWarmupBackdropBrush)
        }
        // Nexio variable-radius progressive blur (Radial + Denoise).
        Box(
            Modifier.matchParentSize().drawBackdrop(
                backdrop = backdrop,
                shape = { androidx.compose.ui.graphics.RectangleShape },
                effects = {
                    nexioProgressiveBlur(12.dp.toPx(), tintColor, 0.18f, 0.2f)
                },
            ),
        )
        // Legacy / simplified progressive blur mask (TopToBottom & BottomToTop).
        Box(
            Modifier.matchParentSize().drawBackdrop(
                backdrop = backdrop,
                shape = { androidx.compose.ui.graphics.RectangleShape },
                effects = {
                    blur(12.dp.toPx())
                    runtimeShaderEffect(
                        "ProgressiveBackdropBlur_TopToBottom",
                        progressiveBlurShaderSource(ProgressiveBlurDirection.TopToBottom),
                        "content",
                    ) {
                        setFloatUniform("size", size.width, size.height)
                        setFloatUniform("contentOrigin", padding, padding)
                        // `tint` is declared with `layout(color)`. RuntimeShader keeps
                        // color uniforms in a separate type domain on recent Android
                        // releases, so use the matching color setter here as in the
                        // production ProgressiveBlur path.
                        setColorUniform("tint", tintColor)
                        setFloatUniform("tintIntensity", 0.18f)
                        setFloatUniform("maskFadeStart", 0.45f)
                        setFloatUniform("maskFadeEnd", 1f)
                        setFloatUniform("tintFadeStart", 0.35f)
                        setFloatUniform("tintFadeEnd", 1f)
                    }
                },
            ),
        )
        Canvas(Modifier.matchParentSize()) {
            val nativeCanvas = drawContext.canvas.nativeCanvas
            textureShaders.forEach { shader ->
                paint.shader = shader
                paint.asComposePaint().alpha = 1f
                nativeCanvas.drawRect(0f, 0f, 64f, 64f, paint)
            }
        }
    }
}
