package com.xiaomanjun.sleepdownschedule.app.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.core.os.trace
import com.xiaomanjun.sleepdownschedule.app.ui.HomePickerFrames
import com.xiaomanjun.sleepdownschedule.core.ui.text.LocalHomeBackgroundFrozen
import com.xiaomanjun.sleepdownschedule.core.ui.text.LocalHomeTextContrastFrozen
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarState
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchMotion
import com.xiaomanjun.sleepdownschedule.glass.LocalGlassCoordinatesFrozen
import com.xiaomanjun.sleepdownschedule.glass.LocalGlassSampleRecordKey
import com.xiaomanjun.sleepdownschedule.feature.home.shouldReuseHomeSurface
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

internal class HomePageMotion(
    val root: HomeSwitchMotion,
    val mode: HomeSwitchMotion,
    val sidebar: HomeSidebarState
) {
    val moving: Boolean get() = root.moving || mode.moving || sidebar.moving
}

/** The picker and the glass consumers share this exact display list and generation. */
internal class HomeSceneRecorder(
    val layer: GraphicsLayer,
    private val pickerFrames: HomePickerFrames
) {
    private val recordedKey = AtomicReference<String?>(null)
    private val replaying = AtomicBoolean(false)

    fun matches(key: String): Boolean = recordedKey.get() == key

    suspend fun awaitFrame(
        frozen: Boolean,
        scheduleId: Int,
        key: String,
        overlayActive: Boolean,
        homeActive: () -> Boolean,
        previewActive: () -> Boolean,
        sidebar: HomeSidebarState
    ) {
        if (!frozen) return
        // Waiting is bounded even when drawing pauses during window or page transitions.
        repeat(3) {
            val cached = !sidebar.moving && shouldReuseHomeSurface(
                screenIsHome = homeActive(),
                previewActive = previewActive(),
                overlayActive = overlayActive,
                cachedScheduleId = pickerFrames.recordedScheduleId.get(),
                currentScheduleId = scheduleId,
                cachedFrameKey = recordedKey.get(),
                currentFrameKey = key
            )
            if (cached && replaying.get()) return
            withFrameNanos { }
        }
    }

    fun prepare(
        scope: ContentDrawScope,
        freeze: Boolean,
        promptsReady: Boolean,
        motion: HomePageMotion,
        scheduleId: Int,
        key: String
    ): Boolean = with(scope) {
        val frameSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
        val validSize = frameSize.width > 0 && frameSize.height > 0
        val ready = validSize && layer.size == frameSize && matches(key)
        val action = homeSceneAction(freeze, ready, validSize, promptsReady) { motion.moving }
        layer.alpha = 1f
        if (action.record) {
            trace("SleepDown Home.recordScene") {
                layer.record { scope.drawContent() }
            }
            pickerFrames.recordedScheduleId.set(scheduleId)
            pickerFrames.recordedHomeGeneration.incrementAndGet()
            recordedKey.set(key)
        }
        // Only a frozen scene is flattened. Live frames retain the normal compositing path.
        layer.compositingStrategy = if (action.replay)
            androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        else androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
        replaying.set(action.replay)
        action.record || action.replay
    }
}

internal enum class HomeSceneAction(val record: Boolean, val replay: Boolean) {
    Live(false, false), Record(true, false), Freeze(true, true), Replay(false, true)
}

internal inline fun homeSceneAction(
    freeze: Boolean,
    ready: Boolean,
    validSize: Boolean,
    promptsReady: Boolean,
    moving: () -> Boolean
): HomeSceneAction = when {
    !validSize -> HomeSceneAction.Live
    ready -> if (freeze) HomeSceneAction.Replay else HomeSceneAction.Live
    !promptsReady || moving() -> HomeSceneAction.Live
    freeze -> HomeSceneAction.Freeze
    else -> HomeSceneAction.Record
}

/** Track motion samples at draw time even if the same layout coordinates are reused. */
@Composable
internal fun HomeGlassCoordinates(
    recorder: HomeSceneRecorder,
    motion: HomePageMotion,
    frozen: Boolean,
    frameKey: String,
    content: @Composable () -> Unit
) {
    val freeze = rememberUpdatedState(frozen && !motion.sidebar.moving)
    val key = rememberUpdatedState(frameKey)
    val sample = remember(motion) {
        derivedStateOf { Triple(key.value, motion.root.sampleKey, motion.mode.sampleKey) }
    }
    val sampleKey = remember(sample) { { sample.value } }
    val freezeCoordinates = remember(recorder) {
        { freeze.value && recorder.matches(key.value) }
    }
    CompositionLocalProvider(
        LocalHomeBackgroundFrozen provides rememberUpdatedState(frozen),
        LocalHomeTextContrastFrozen provides rememberUpdatedState(motion.moving),
        LocalGlassCoordinatesFrozen provides freezeCoordinates,
        LocalGlassSampleRecordKey provides sampleKey,
        content = content
    )
}
