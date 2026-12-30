package com.xiaomanjun.sleepdownschedule.app.ui.home.schedule

import com.xiaomanjun.sleepdownschedule.R
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePickerFrames
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarState
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleSnapshotStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.model.QuickScheduleDraft
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.forSchedule
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.domain.schedule.resolveScheduleCurrentWeek
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class HomePickerViewport(
    val isTabletLandscape: Boolean,
    val size: IntSize,
    val density: Density,
    val sidebar: HomeSidebarState,
    val mode: HomeMode,
    val showingAnotherDate: Boolean,
    val cache: ScheduleSnapshotStore.PreviewCache,
)

/** Composition-scoped. Snapshot selection never activates a schedule until the exit handoff. */
internal class HomeSchedulePicker(
    private val context: Context,
    private val appScope: CoroutineScope,
    private val viewModel: ScheduleViewModel,
    private val pickerState: SchedulePickerState,
    private val frames: HomePickerFrames,
    private val screenGraphicsLayer: GraphicsLayer,
    private val latestVisualState: State<AppState>,
    private val latestWallpaperReady: State<Boolean>,
    private val latestAllSchedulesState: State<AppState>,
    private val latestActiveState: State<AppState>,
    private val viewport: State<HomePickerViewport>,
    private val hideEntry: () -> Unit
) {
    private val state get() = latestActiveState.value
    private val allSchedulesState get() = latestAllSchedulesState.value
    private var snapshotGeneration = 0
    private var snapshotJob: Job? = null
    private var entryPrewarmJob: Job? = null
    private var prewarmedSnapshot: Bitmap? = null
    private var prewarmedSnapshotId: Int? = null
    private var prewarmedSnapshotState: AppState? = null
    private var prewarmedSnapshotMode: HomeMode? = null
    private val diskLoadMutex = Mutex()
    private val captureMutex = Mutex()

    private fun invalidateSnapshots(): Int {
        snapshotJob?.cancel()
        return ++snapshotGeneration
    }

    fun reset() {
        invalidateSnapshots()
        entryPrewarmJob?.cancel()
        frames.previewScheduleId = null
        hideEntry()
        pickerState.reset()
    }

    fun dismissEntry() {
        entryPrewarmJob?.cancel()
        hideEntry()
        if (pickerState.phase is CustomizeUiState.ShowingEntryButton) {
            frames.previewScheduleId = null
            pickerState.reset()
        }
    }

    private fun reportFailure(message: String) {
        reset()
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun runPickerOperation(block: suspend () -> Unit): Job = appScope.launch {
        try {
            block()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (oom: OutOfMemoryError) {
            Log.e("SchedulePicker", "OOM in picker operation", oom)
            trimSnapshotsIfNeeded(pickerState.selectedScheduleId, aggressive = true)
            reportFailure(context.getString(R.string.home_operation_failed))
        } catch (failure: Exception) {
            Log.e("SchedulePicker", "Picker operation failed", failure)
            reportFailure(failure.message ?: context.getString(R.string.home_operation_failed))
        }
    }

    private suspend fun awaitRenderedSchedule(scheduleId: Int): Boolean {
        frames.previewScheduleId = scheduleId
        val resolved = withTimeoutOrNull(2_500L) {
            snapshotFlow {
                val visual = latestVisualState.value
                visual.loaded && visual.config.id == scheduleId && latestWallpaperReady.value
            }.first { it }
        } ?: false
        if (!resolved) return false
        // Only accept a new recording after this schedule's wallpaper has resolved.
        withFrameNanos { }
        val generationBeforeSwitch = frames.recordedHomeGeneration.get()
        frames.captureRenderToken += 1
        val ready = withTimeoutOrNull(900L) {
            while (
                frames.recordedScheduleId.get() != scheduleId ||
                frames.recordedHomeGeneration.get() == generationBeforeSwitch
            ) {
                withFrameNanos { }
            }
            // The marker is written after graphicsLayer.record completes. Cross one more
            // frame boundary so capture never races the frame that produced the marker.
            withFrameNanos { }
            true
        } ?: false
        return ready
    }

    private suspend fun readFrame(scheduleId: Int): Bitmap? = try {
        screenGraphicsLayer.toImageBitmap().asAndroidBitmap()
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (oom: OutOfMemoryError) {
        Log.e("SchedulePicker", "OOM capturing frame for schedule=$scheduleId", oom)
        trimSnapshotsIfNeeded(pickerState.selectedScheduleId, aggressive = true)
        null
    } catch (error: Exception) {
        Log.e("SchedulePicker", "capture failed for schedule=$scheduleId", error)
        null
    }

    private suspend fun captureRenderedSchedule(scheduleId: Int): Bitmap? = captureMutex.withLock {
        val activeState = state
        val snapshotState = if (scheduleId == activeState.config.id) activeState else allSchedulesState
        val window = viewport.value
        if (!awaitRenderedSchedule(scheduleId)) return@withLock null
        val raw = readFrame(scheduleId) ?: return@withLock null
        val preview = compactOwnedBitmap(raw) ?: return@withLock null
        if (activeState != state || window != viewport.value) return@withLock null
        persistSnapshotAsync(scheduleId, preview, snapshotState, window)
        preview
    }

    private fun cacheable(id: Int, window: HomePickerViewport) =
        id != state.config.id || !window.showingAnotherDate

    private suspend fun cachedPreview(id: Int, source: AppState, window: HomePickerViewport): Bitmap? {
        if (!cacheable(id, window)) return null
        return ScheduleSnapshotStore.load(context, id, source, window.mode, cache = window.cache)
    }

    private suspend fun cachedPreviewWithStatus(
        id: Int,
        source: AppState,
        window: HomePickerViewport,
    ): ScheduleSnapshotStore.LoadedSnapshot? {
        if (!cacheable(id, window)) return null
        return ScheduleSnapshotStore.loadWithFallback(context, id, source, window.mode, cache = window.cache)
    }

    /** Published previews are read-only. The writer keeps its reference until compression ends. */
    private fun persistSnapshotAsync(scheduleId: Int, bitmap: Bitmap, state: AppState, window: HomePickerViewport) {
        if (!cacheable(scheduleId, window)) return
        appScope.launch {
            ScheduleSnapshotStore.save(context, scheduleId, bitmap, state, window.mode, window.cache)
        }
    }

    private fun maxRetainedSnapshots(): Int {
        val sampleBytes = pickerState.snapshots.values.firstOrNull()?.allocationByteCount?.toLong()
            ?.takeIf { it > 0L }
            ?: (2L * 1024L * 1024L)
        val budgetBytes = (Runtime.getRuntime().maxMemory() / 6L)
            .coerceIn(24L * 1024L * 1024L, 64L * 1024L * 1024L)
        // Keep enough for the centered card and its immediate neighbors. The hidden Home
        // capture and Compose's pager retain their own GPU buffers, so a dozen previews can
        // still push low-memory devices over the native heap limit.
        return (budgetBytes / sampleBytes.coerceAtLeast(1L)).toInt().coerceIn(3, 6)
    }

    private fun trimSnapshotsIfNeeded(centerId: Int?, aggressive: Boolean = false) {
        val limit = if (aggressive) 3 else maxRetainedSnapshots()
        if (pickerState.snapshots.size <= limit) return
        val activeId = state.config.id
        val order = pickerState.orderIds
        val centerIndex = centerId?.let(order::indexOf)?.takeIf { it >= 0 } ?: 0
        val protectedIds = buildSet {
            add(activeId)
            centerId?.let(::add)
            if (!aggressive) {
                order.getOrNull(centerIndex - 1)?.let(::add)
                order.getOrNull(centerIndex + 1)?.let(::add)
            }
        }
        val evictable = pickerState.snapshots.keys
            .filterNot { it in protectedIds }
            .sortedByDescending { id ->
                val idx = order.indexOf(id)
                if (idx < 0) Int.MAX_VALUE else kotlin.math.abs(idx - centerIndex)
            }
        for (id in evictable) {
            if (pickerState.snapshots.size <= limit) break
            pickerState.removeSnapshot(id)
        }
    }

    /** Pure disk-only preload that never touches the hidden Home scene; safe during enter and scroll. */
    suspend fun preloadDiskSnapshots(ids: List<Int>, sourceOverride: AppState? = null) = diskLoadMutex.withLock {
        val generation = snapshotGeneration
        fun active(): Boolean {
            return generation == snapshotGeneration &&
                (pickerState.entering || pickerState.phase is CustomizeUiState.Picker)
        }
        if (!active()) return
        val source = sourceOverride?.takeIf { it.loaded } ?: allSchedulesState
        if (!source.loaded) return
        val window = ids.take(maxRetainedSnapshots())
        // The entry operation owns the centre, including the initial cache lookup.
        val capturingId = pickerState.selectedScheduleId.takeIf { pickerState.phase is CustomizeUiState.CapturingSnapshots }
        val missing = window.filter {
            it != capturingId && it in pickerState.orderIds &&
                pickerState.snapshots[it] == null && source.forSchedule(it) != null
        }
        for (id in missing) {
            if (!active()) return
            if (pickerState.snapshots[id] != null) continue
            val cached = cachedPreviewWithStatus(id, source, viewport.value)
            if (!active()) return
            if (cached != null) {
                pickerState.putSnapshot(id, cached.bitmap, stale = !cached.isExact)
                pickerState.unavailablePreviews.remove(id)
                trimSnapshotsIfNeeded(window.firstOrNull())
            }
        }
    }

    /** The picker covers Home while the scene recorder renders uncached or stale neighbors.
     * Only the visual projection changes. Room activation remains an explicit exit action. */
    suspend fun preparePreviews(ids: List<Int>) {
        val generation = snapshotGeneration
        fun canStore(): Boolean = generation == snapshotGeneration && pickerState.phase is CustomizeUiState.Picker
        fun current(): Boolean = canStore() && pickerState.selectedScheduleId == ids.firstOrNull()
        if (!current()) return
        val window = ids.take(maxRetainedSnapshots())
        val centerId = window.firstOrNull() ?: return
        trimSnapshotsIfNeeded(centerId)
        // Disk hydration has already run for this visible window. Refresh the centered card if it
        // has no preview yet or is currently displaying a persisted stale fallback from disk.
        val pending = window.filter {
            it in pickerState.orderIds &&
                (pickerState.snapshots[it] == null || it in pickerState.staleSnapshots) &&
                allSchedulesState.forSchedule(it) != null
        }
        if (pending.isEmpty()) return
        pickerState.unavailablePreviews.removeAll(pending.toSet())
        // Only capture a newly selected centre. Capturing hidden neighbours would switch the
        // Home visual state repeatedly and make the fixed picker controls flicker.
        val firstId = pickerState.orderIds.firstOrNull()
        val liveTargets = if (centerId != firstId && centerId in pending) listOf(centerId) else emptyList()
        try {
            for (id in liveTargets) {
                if (!current()) return
                if (pickerState.snapshots[id] != null && id !in pickerState.staleSnapshots) continue
                val frame = captureRenderedSchedule(id)
                if (frame != null && canStore() && id in pickerState.orderIds) {
                    // Retain already-rendered off-center snapshots even if the user started swiping
                    // during the final frame so scrolling back never re-triggers a spinner.
                    pickerState.putSnapshot(id, frame, stale = false)
                    trimSnapshotsIfNeeded(pickerState.selectedScheduleId ?: centerId)
                }
                if (!current()) return
                if (frame == null && pickerState.snapshots[id] == null) pickerState.unavailablePreviews.add(id)
            }
        } finally {
            // Keep the selected capture as the stable hidden-home source until exit.
            if (canStore()) frames.previewScheduleId = centerId
        }
    }

    /** Capture the current Home frame in the background. A disk hit is shown immediately
     * when entering, while this newer frame replaces it when it is ready. */
    fun prewarmCurrentScheduleSnapshot() {
        if (viewport.value.isTabletLandscape) return
        entryPrewarmJob?.cancel()
        val source = state
        val id = source.config.id
        val window = viewport.value
        entryPrewarmJob = appScope.launch {
            val preview = captureRenderedSchedule(id) ?: return@launch
            if (state == source && viewport.value == window) {
                prewarmedSnapshot = preview
                prewarmedSnapshotId = id
                prewarmedSnapshotState = source
                prewarmedSnapshotMode = window.mode
                if (pickerState.phase is CustomizeUiState.ShowingEntryButton ||
                    pickerState.phase is CustomizeUiState.CapturingSnapshots
                ) pickerState.putSnapshot(id, preview)
            }
        }
    }

    private suspend fun compactOwnedBitmap(bitmap: Bitmap): Bitmap? {
        val (landscape, windowContainerSize, density, homeSidebarState) = viewport.value
        val needsCrop = landscape &&
            bitmap.width == windowContainerSize.width &&
            bitmap.height == windowContainerSize.height
        val maxEdge = 960
        if (!needsCrop && bitmap.config == Bitmap.Config.RGB_565 && maxOf(bitmap.width, bitmap.height) <= maxEdge) {
            return bitmap
        }
        // Read Compose geometry on the UI thread. Only the private capture and its pixel
        // bounds cross to the worker, never the live GraphicsLayer or sidebar state.
        val crop = if (needsCrop) {
            val left = with(density) { homeSidebarState.targetContentInset.roundToPx() }
                .coerceIn(0, bitmap.width - 1)
            val top = with(density) { homeSidebarState.targetContentTopInset.roundToPx() }
                .coerceIn(0, bitmap.height - 1)
            val right = (bitmap.width - with(density) { homeSidebarState.endInset.roundToPx() })
                .coerceIn(left + 1, bitmap.width)
            android.graphics.Rect(left, top, right, bitmap.height)
        } else android.graphics.Rect(0, 0, bitmap.width, bitmap.height)
        return try {
            withContext(Dispatchers.Default) { pickerPreviewBitmap(bitmap, crop, maxEdge) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun pickerPreviewBitmap(bitmap: Bitmap, crop: android.graphics.Rect, maxEdge: Int): Bitmap? {
        var copiedSoftware: Bitmap? = null
        return try {
            val source = if (bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)?.also { copiedSoftware = it } ?: return null
            } else {
                bitmap
            }
            // Cards occupy at most ~72% of screen dimensions and are completely opaque. Downscaling
            // into RGB_565 reduces per-card memory by ~6-8x so many schedules stay cached without OOM.
            val longest = maxOf(crop.width(), crop.height())
            val scale = if (longest > maxEdge) maxEdge.toFloat() / longest.toFloat() else 1f
            val targetW = (crop.width() * scale).toInt().coerceAtLeast(1)
            val targetH = (crop.height() * scale).toInt().coerceAtLeast(1)
            val compact = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
            val canvas = android.graphics.Canvas(compact)
            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                source,
                crop,
                android.graphics.Rect(0, 0, targetW, targetH),
                paint
            )
            compact
        } catch (oom: OutOfMemoryError) {
            Log.w("SchedulePicker", "OOM compacting preview bitmap", oom)
            null
        } finally {
            val software = copiedSoftware
            if (software != null && software !== bitmap) {
                software.recycle()
            }
        }
    }

    fun enterCustomizePage() {
        if (pickerState.phase !is CustomizeUiState.Home && pickerState.phase !is CustomizeUiState.ShowingEntryButton) return
        if (entryPrewarmJob == null) prewarmCurrentScheduleSnapshot()
        val generation = invalidateSnapshots()
        snapshotJob = runPickerOperation {
            hideEntry()
            pickerState.phase = CustomizeUiState.CapturingSnapshots
            entryPrewarmJob?.join()
            val entryExitStartedAt = withFrameNanos { it }
            val currentId = state.config.id
            val loadedSchedules = if (allSchedulesState.loaded) {
                allSchedulesState
            } else {
                withTimeoutOrNull(5_000L) { viewModel.allSchedulesState.first { it.loaded } }
                    ?: return@runPickerOperation reportFailure(context.getString(R.string.home_unavailable))
            }
            pickerState.selectedScheduleId = currentId
            pickerState.orderIds.clear()
            pickerState.orderIds += currentId
            pickerState.orderIds += loadedSchedules.schedules.map { it.id }.filter { it != currentId }
            val window = viewport.value
            val active = state
            val prewarmed = prewarmedSnapshot?.takeIf {
                prewarmedSnapshotId == currentId &&
                    prewarmedSnapshotState == active &&
                    prewarmedSnapshotMode == window.mode
            }
            val cached = prewarmed ?: cachedPreview(currentId, active, window)
            val recordedNow = if (cached == null && frames.recordedScheduleId.get() == currentId && latestWallpaperReady.value) {
                readFrame(currentId)?.let { compactOwnedBitmap(it) }
            } else null
            val frame = cached ?: recordedNow ?: captureRenderedSchedule(currentId)
            if (frame != null) pickerState.putSnapshot(currentId, frame)
            if (recordedNow != null) persistSnapshotAsync(currentId, recordedNow, active, window)
            // Hydrate neighbor disk snapshots immediately with the already-loaded full schedule
            // state during the entry settle window so adjacent cards appear without spinners.
            if (pickerState.orderIds.size > 1) {
                preloadDiskSnapshots(pickerState.orderIds.toList(), sourceOverride = loadedSchedules)
            }
            var frameTime: Long
            do {
                frameTime = withFrameNanos { it }
            } while (frameTime - entryExitStartedAt < 120_000_000L)
            pickerState.enterProgress.snapTo(0f)
            pickerState.chromeProgress.snapTo(0f)
            pickerState.pageSpacingProgress.snapTo(0f)
            pickerState.cornerProgress.snapTo(0f)
            pickerState.realHomeRevealProgress.snapTo(0f)
            pickerState.phase = CustomizeUiState.EnteringPicker
            withFrameNanos { }
            coroutineScope {
                launch { pickerState.enterProgress.animateTo(1f, tween(450, easing = CubicBezierEasing(0.3f, 0.72f, 0.2f, 1f))) }
                launch { pickerState.cornerProgress.animateTo(1f, tween(450, easing = CubicBezierEasing(0.3f, 0.72f, 0.2f, 1f))) }
                launch {
                    val titleDelayStart = withFrameNanos { it }
                    var titleFrameTime: Long
                    do {
                        titleFrameTime = withFrameNanos { it }
                    } while (titleFrameTime - titleDelayStart < 100_000_000L)
                    pickerState.chromeProgress.animateTo(1f, tween(350))
                }
                launch { pickerState.pageSpacingProgress.animateTo(1f, tween(500)) }
            }
            if (generation != snapshotGeneration) return@runPickerOperation
            pickerState.phase = CustomizeUiState.Picker
        }
    }

    fun switchPickerSchedule(scheduleId: Int) {
        if (pickerState.phase !is CustomizeUiState.Picker || scheduleId == pickerState.selectedScheduleId) return
        if (scheduleId in pickerState.orderIds) pickerState.selectedScheduleId = scheduleId
    }

    fun quickDraftFor(scheduleId: Int): QuickScheduleDraft? {
        val config = latestAllSchedulesState.value.allConfigs.firstOrNull { it.id == scheduleId }
            ?: latestActiveState.value.config.takeIf { it.id == scheduleId }
            ?: return null
        val totalWeeks = config.totalWeeks.coerceIn(1, 60)
        val resolvedWeek = resolveScheduleCurrentWeek(
            config,
            totalWeeks,
            config.currentWeek,
            config.termStartDate,
            config.autoCurrentWeek
        )
        return QuickScheduleDraft(
            scheduleId = scheduleId,
            totalWeeks = totalWeeks,
            currentWeek = resolvedWeek,
            autoCurrentWeek = config.autoCurrentWeek,
            hideEmptyWeekends = config.hideEmptyWeekends,
            termStartDate = config.termStartDate.orEmpty(),
            showNonCurrentWeekCourses = config.showNonCurrentWeekCourses,
            weekStartsOnSunday = config.weekStartsOnSunday
        )
    }

    fun exitPicker(
        apply: Boolean,
        targetOverride: Int? = null,
        commitTarget: Boolean = apply,
        crossfadeToTarget: Boolean = !apply,
        onFinished: (() -> Unit)? = null
    ) {
        if (pickerState.entering && !apply && !commitTarget) {
            if (pickerState.phase is CustomizeUiState.CapturingSnapshots) {
                reset()
                onFinished?.invoke()
            } else {
                // No neighbour has taken over Home yet. Reverse from the current geometry
                // without preparing a destination or activating a different schedule.
                invalidateSnapshots()
                pickerState.phase = CustomizeUiState.ExitingPicker
                snapshotJob = runPickerOperation { animateExit(onFinished) }
            }
            return
        }
        if (pickerState.interactionsLocked) return
        invalidateSnapshots()
        val targetId = targetOverride
            ?: if (apply) pickerState.selectedScheduleId ?: state.config.id else state.config.id
        snapshotJob = runPickerOperation {
            pickerState.phase = if (commitTarget) CustomizeUiState.Applying else CustomizeUiState.ExitingPicker
            pickerState.preparingExit = true
            val cancelTargetSnapshot = if (crossfadeToTarget) {
                pickerState.snapshots[targetId]
                    ?: cachedPreviewWithStatus(targetId, allSchedulesState, viewport.value)?.bitmap
            } else {
                null
            }
            // Prepare the actual live destination, but do not turn it into the second visual
            // layer. The cached centered card will later fade away to reveal this real home.
            if (!awaitRenderedSchedule(targetId)) {
                if (!commitTarget) {
                    reset()
                    onFinished?.invoke()
                    return@runPickerOperation
                }
                return@runPickerOperation reportFailure(context.getString(R.string.home_preview_pending))
            }
            // Cancel visually dissolves the original/applied schedule's persisted card directly
            // over the currently centered card while it grows. Apply continues to enlarge the
            // selected card and hands it directly to the live destination.
            pickerState.transitionFromSnapshot = cancelTargetSnapshot
            if (commitTarget) {
                viewModel.activateSchedule(targetId)
                withTimeoutOrNull(2_500L) {
                    viewModel.state.first { it.loaded && it.config.id == targetId }
                } ?: return@runPickerOperation reportFailure(context.getString(R.string.home_saved))
            }
            // Force the fully loaded destination through two additional draw/vsync boundaries.
            // The loading indicator remains visible throughout this preparation window.
            frames.captureRenderToken += 1
            withFrameNanos { }
            withFrameNanos { }
            pickerState.preparingExit = false
            animateExit(onFinished)
        }
    }

    private suspend fun animateExit(onFinished: (() -> Unit)?) {
        coroutineScope {
            launch { pickerState.enterProgress.animateTo(0f, tween(420, easing = CubicBezierEasing(0.3f, 0.72f, 0.2f, 1f))) }
            launch { pickerState.chromeProgress.animateTo(0f, tween(220)) }
            launch { pickerState.pageSpacingProgress.animateTo(0f, tween(320)) }
        }
        // Geometry is now fully screen-sized. Only now flatten the corner radius so no
        // square card edge can be exposed while the card is still floating over the home.
        pickerState.cornerProgress.animateTo(0f, tween(90))
        // The cached card is now fully screen-sized and square. Reveal the already-rendered
        // real home underneath instead of crossfading to another bitmap.
        pickerState.realHomeRevealProgress.animateTo(1f, tween(250))
        val handoffHoldStart = withFrameNanos { it }
        var handoffFrame: Long
        do {
            handoffFrame = withFrameNanos { it }
        } while (handoffFrame - handoffHoldStart < 64_000_000L)
        frames.previewScheduleId = null
        pickerState.reset()
        withFrameNanos { }
        onFinished?.invoke()
    }

    fun create(onReady: (Int) -> Unit) {
        if (pickerState.phase !is CustomizeUiState.Picker) return
        val generation = invalidateSnapshots()
        pickerState.phase = CustomizeUiState.CreatingCombination
        snapshotJob = runPickerOperation {
            val newId = viewModel.createSchedule()
            if (generation != snapshotGeneration) return@runPickerOperation
            withTimeoutOrNull(5_000L) {
                snapshotFlow { latestAllSchedulesState.value }
                    .first { latest ->
                        latest.schedules.any { it.id == newId } &&
                            latest.allConfigs.any { it.id == newId } &&
                            latest.allPeriods.any { it.scheduleId == newId }
                    }
            } ?: return@runPickerOperation reportFailure(context.getString(R.string.home_created))
            pickerState.phase = CustomizeUiState.Picker
            exitPicker(apply = true, targetOverride = newId, crossfadeToTarget = true,
                onFinished = { onReady(newId) })
        }
    }
    fun delete(scheduleId: Int) {
        if (pickerState.phase is CustomizeUiState.Picker && pickerState.orderIds.size > 1 &&
            scheduleId in pickerState.orderIds) {
            invalidateSnapshots()
            pickerState.phase = CustomizeUiState.DeletingCombination
            snapshotJob = runPickerOperation {
                val animation = Animatable(0f)
                animation.animateTo(1f, tween(280)) {
                    pickerState.deleteScale = 1f - value * 0.4f
                    pickerState.deleteAlpha = 1f - value
                }
                viewModel.deleteSchedule(scheduleId)
                val deletedIndex = pickerState.orderIds.indexOf(scheduleId)
                pickerState.orderIds.remove(scheduleId)
                pickerState.removeSnapshot(scheduleId)
                val nextId = pickerState.orderIds.getOrNull(deletedIndex.coerceAtMost(pickerState.orderIds.lastIndex))
                    ?: pickerState.orderIds.firstOrNull()
                pickerState.clearDeleteReveal()
                pickerState.deleteScale = 1f
                pickerState.deleteAlpha = 1f
                pickerState.phase = CustomizeUiState.Picker
                nextId?.let(::switchPickerSchedule)
            }
        }
    }
}
