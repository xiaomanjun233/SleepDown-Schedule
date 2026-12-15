package com.xiaomanjun.sleepdownschedule.app.ui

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
import com.xiaomanjun.sleepdownschedule.core.performance.HomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import com.xiaomanjun.sleepdownschedule.defaultConfig
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarState
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleSnapshotStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.QuickScheduleDraft
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerState
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.resolveScheduleCurrentWeek
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Shared between the home drawing pass and the picker. Publish a frame only after record succeeds. */
internal class HomePickerFrames {
    var previewScheduleId by mutableStateOf<Int?>(null)
    var captureRenderToken by mutableIntStateOf(0)
    val recordedScheduleId = AtomicInteger(-1)
    val recordedHomeGeneration = AtomicLong(0L)
}

internal data class HomePickerViewport(
    val isTabletLandscape: Boolean,
    val size: IntSize,
    val density: Density,
    val sidebar: HomeSidebarState,
    val systemDark: Boolean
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
    private val latestWallpaperImages: State<HomeWallpaperImages>,
    private val latestAllSchedulesState: State<AppState>,
    private val latestActiveState: State<AppState>,
    private val viewport: State<HomePickerViewport>,
    private val hideEntry: () -> Unit
) {
    private val state get() = latestActiveState.value
    private val allSchedulesState get() = latestAllSchedulesState.value
    private var snapshotGeneration = 0
    private var snapshotJob: Job? = null
    private var cacheHydrationJob: Job? = null
    private var entryPrewarmJob: Job? = null

    private fun invalidateSnapshots(): Int {
        snapshotJob?.cancel()
        cacheHydrationJob?.cancel()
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
            pickerState.phase = CustomizeUiState.Home
        }
    }

    private suspend fun awaitRenderedSchedule(scheduleId: Int): Boolean {
        val generationBeforeSwitch = frames.recordedHomeGeneration.get()
        frames.previewScheduleId = scheduleId
        frames.captureRenderToken += 1
        snapshotFlow { latestVisualState.value.config.id }.first { it == scheduleId }
        val target = latestAllSchedulesState.value.allConfigs.firstOrNull { it.id == scheduleId }
            ?: defaultConfig(scheduleId)
        if (target.hasAnyWallpaper()) {
            // The wallpaper loader currently exposes no terminal error state. Bound this wait
            // so an unreadable URI degrades to the same loading/fallback layer as the real home.
            withTimeoutOrNull(2_500L) {
                snapshotFlow {
                    latestVisualState.value.config.id to (latestWallpaperImages.value.source != null)
                }.first { (renderedId, wallpaperReady) -> renderedId == scheduleId && wallpaperReady }
            }
        }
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
    } catch (error: Exception) {
        Log.e("SchedulePicker", "capture failed for schedule=$scheduleId", error)
        null
    }

    private suspend fun captureRenderedSchedule(scheduleId: Int): Bitmap? {
        if (!awaitRenderedSchedule(scheduleId)) return null
        val bitmap = readFrame(scheduleId)
        if (bitmap != null) {
            appScope.launch { ScheduleSnapshotStore.save(context, scheduleId, bitmap) }
        }
        return bitmap
    }

    private fun hydratePersistedSnapshots(generation: Int) {
        cacheHydrationJob?.cancel()
        cacheHydrationJob = appScope.launch {
            val selectedId = pickerState.selectedScheduleId ?: return@launch
            val selectedIndex = pickerState.orderIds.indexOf(selectedId)
            val neighborIds = listOf(selectedIndex - 1, selectedIndex + 1)
                .mapNotNull(pickerState.orderIds::getOrNull)
            val orderedTargets = (neighborIds + pickerState.orderIds)
                .distinct()
                .filter { it != selectedId && pickerState.snapshots[it] == null }
            for (targetId in orderedTargets) {
                if (generation != snapshotGeneration || !pickerState.overlayVisible) break
                ScheduleSnapshotStore.load(context, targetId)?.let { persisted ->
                    if (generation == snapshotGeneration && pickerState.overlayVisible &&
                        targetId in pickerState.orderIds && pickerState.snapshots[targetId] == null) {
                        pickerState.snapshots[targetId] = persisted
                    }
                }
            }
        }
    }

    fun prewarmCurrentScheduleSnapshot() {
        if (viewport.value.isTabletLandscape) return
        entryPrewarmJob?.cancel()
        val requestedId = state.config.id
        entryPrewarmJob = appScope.launch {
            val snapshot = captureRenderedSchedule(requestedId) ?: return@launch
            if (
                pickerState.phase is CustomizeUiState.ShowingEntryButton &&
                state.config.id == requestedId
            ) {
                pickerState.currentSnapshot = snapshot
                pickerState.currentSnapshotScheduleId = requestedId
                pickerState.snapshots[requestedId] = snapshot
            }
        }
    }

    private fun pickerPreviewBitmap(bitmap: Bitmap): Bitmap {
        val (_, windowContainerSize, density, homeSidebarState) = viewport.value
        if (!viewport.value.isTabletLandscape || bitmap.width != windowContainerSize.width ||
            bitmap.height != windowContainerSize.height) return bitmap
        val left = with(density) { homeSidebarState.targetContentInset.roundToPx() }
            .coerceIn(0, bitmap.width - 1)
        val top = with(density) { homeSidebarState.targetContentTopInset.roundToPx() }
            .coerceIn(0, bitmap.height - 1)
        val right = (bitmap.width - with(density) { homeSidebarState.endInset.roundToPx() })
            .coerceIn(left + 1, bitmap.width)
        return Bitmap.createBitmap(bitmap, left, top, right - left, bitmap.height - top)
    }

    fun enterCustomizePage() {
        if (pickerState.phase !is CustomizeUiState.Home && pickerState.phase !is CustomizeUiState.ShowingEntryButton) return
        val generation = invalidateSnapshots()
        snapshotJob = appScope.launch {
            hideEntry()
            pickerState.phase = CustomizeUiState.CapturingSnapshots
            val entryExitStartedAt = withFrameNanos { it }
            var frameTime: Long
            do {
                frameTime = withFrameNanos { it }
            } while (frameTime - entryExitStartedAt < 120_000_000L)
            val currentId = state.config.id
            pickerState.selectedScheduleId = currentId
            pickerState.orderIds.clear()
            pickerState.orderIds += currentId
            pickerState.orderIds += allSchedulesState.schedules.map { it.id }.filter { it != currentId }
            val prewarmed = pickerState.currentSnapshot
                ?.takeIf { pickerState.currentSnapshotScheduleId == currentId && !viewport.value.isTabletLandscape }
            val recordedNow = if (prewarmed == null && frames.recordedScheduleId.get() == currentId) {
                readFrame(currentId)
            } else null
            val currentSnapshot = pickerPreviewBitmap(prewarmed
                ?: recordedNow
                ?: ScheduleSnapshotStore.load(context, currentId)
                ?: ScheduleSnapshotStore.createEmptySchedulePlaceholder(
                    context,
                    viewport.value.size.width,
                    viewport.value.size.height,
                    if (state.config.followSystemDarkMode) viewport.value.systemDark else state.config.darkMode
                ))
            pickerState.currentSnapshot = currentSnapshot
            pickerState.snapshots[currentId] = currentSnapshot
            pickerState.currentSnapshotScheduleId = currentId
            if (recordedNow != null) {
                appScope.launch { ScheduleSnapshotStore.save(context, currentId, recordedNow) }
            }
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
            if (generation != snapshotGeneration) return@launch
            pickerState.phase = CustomizeUiState.Picker
            hydratePersistedSnapshots(generation)
        }
    }

    fun switchPickerSchedule(scheduleId: Int) {
        if (pickerState.phase !is CustomizeUiState.Picker || scheduleId == pickerState.selectedScheduleId) return
        val generation = invalidateSnapshots()
        pickerState.selectedScheduleId = scheduleId
        pickerState.snapshots[scheduleId]?.let {
            pickerState.currentSnapshot = it
            pickerState.currentSnapshotScheduleId = scheduleId
        }
        snapshotJob = appScope.launch {
            val requestedId = scheduleId
            val cached = pickerState.snapshots[requestedId]
                ?: ScheduleSnapshotStore.load(context, requestedId)
            if (cached != null && generation == snapshotGeneration && pickerState.selectedScheduleId == requestedId) {
                pickerState.snapshots[requestedId] = cached
                pickerState.currentSnapshot = cached
                pickerState.currentSnapshotScheduleId = requestedId
            }
            // Pager navigation is visual-only. Do not switch or recapture the hidden real
            // homepage here; doing so rebuilt the entire schedule on every settled swipe and
            // competed with the Pager animation for both main-thread and GPU time.
            if (generation == snapshotGeneration && pickerState.selectedScheduleId == requestedId) {
                hydratePersistedSnapshots(generation)
            }
        }
    }

    fun quickDraftFor(scheduleId: Int): QuickScheduleDraft {
        val config = latestAllSchedulesState.value.allConfigs.firstOrNull { it.id == scheduleId }
            ?: defaultConfig(scheduleId)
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
        if (pickerState.interactionsLocked) return
        invalidateSnapshots()
        val targetId = targetOverride
            ?: if (apply) pickerState.selectedScheduleId ?: state.config.id else state.config.id
        snapshotJob = appScope.launch {
            // Always start from exactly what the centered card is currently showing, even when
            // Cancel is returning to a different, previously-applied schedule.
            val centeredId = pickerState.selectedScheduleId
            val cachedCardSnapshot = centeredId?.let { id ->
                pickerState.currentSnapshot
                    ?.takeIf { pickerState.currentSnapshotScheduleId == id }
                    ?: pickerState.snapshots[id]
            }
            pickerState.phase = if (commitTarget) CustomizeUiState.Applying else CustomizeUiState.ExitingPicker
            pickerState.preparingExit = true
            val cancelTargetSnapshot = if (crossfadeToTarget) {
                pickerState.snapshots[targetId] ?: ScheduleSnapshotStore.load(context, targetId)
            } else {
                null
            }
            // Prepare the actual live destination, but do not turn it into the second visual
            // layer. The cached centered card will later fade away to reveal this real home.
            awaitRenderedSchedule(targetId)
            pickerState.currentSnapshot = cachedCardSnapshot ?: pickerState.currentSnapshot
            // Cancel visually dissolves the original/applied schedule's persisted card directly
            // over the currently centered card while it grows. Apply continues to enlarge the
            // selected card and hands it directly to the live destination.
            pickerState.transitionFromSnapshot = cancelTargetSnapshot?.let(::pickerPreviewBitmap)
            if (commitTarget) {
                val activationFinished = kotlinx.coroutines.CompletableDeferred<Unit>()
                viewModel.activateSchedule(targetId) { activationFinished.complete(Unit) }
                activationFinished.await()
                withTimeoutOrNull(1_200L) {
                    snapshotFlow { latestVisualState.value.config.id }.first { it == targetId }
                }
            }
            // Force the fully loaded destination through two additional draw/vsync boundaries.
            // The loading indicator remains visible throughout this preparation window.
            frames.captureRenderToken += 1
            withFrameNanos { }
            withFrameNanos { }
            pickerState.preparingExit = false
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
    }

    fun refreshAfterEdit(scheduleId: Int) {
        val generation = invalidateSnapshots()
        snapshotJob = appScope.launch {
            pickerState.phase = CustomizeUiState.ExitingEditor
            val snap = captureRenderedSchedule(scheduleId)
            if (generation == snapshotGeneration && pickerState.selectedScheduleId == scheduleId) {
                if (snap != null) {
                    pickerState.snapshots[scheduleId] = snap
                    pickerState.currentSnapshot = snap
                    pickerState.currentSnapshotScheduleId = scheduleId
                }
                pickerState.phase = CustomizeUiState.Picker
                hydratePersistedSnapshots(generation)
            }
        }
    }

    fun create(onReady: (Int) -> Unit) {
        if (pickerState.phase is CustomizeUiState.Picker) {
            val generation = invalidateSnapshots()
            pickerState.phase = CustomizeUiState.CreatingCombination
            viewModel.createSchedule(activate = false) { newId ->
                if (generation != snapshotGeneration || pickerState.phase !is CustomizeUiState.CreatingCombination) return@createSchedule
                snapshotJob = appScope.launch {
                    snapshotFlow {
                        val latest = latestAllSchedulesState.value
                        latest.schedules.any { it.id == newId } &&
                            latest.allConfigs.any { it.id == newId } &&
                            latest.allPeriods.any { it.scheduleId == newId }
                    }.first { it }
                    // Keep the currently centered card as the transition source. The new
                    // schedule is rendered underneath and revealed by the same crossfade
                    // hand-off used by Cancel, so no fake card or Pager insertion is needed.
                    pickerState.phase = CustomizeUiState.Picker
                    exitPicker(
                        apply = true,
                        targetOverride = newId,
                        commitTarget = true,
                        crossfadeToTarget = true,
                        onFinished = { onReady(newId) }
                    )
                }
            }
        }
    }

    fun delete(scheduleId: Int) {
        if (pickerState.phase is CustomizeUiState.Picker && pickerState.orderIds.size > 1 &&
            scheduleId in pickerState.orderIds) {
            invalidateSnapshots()
            pickerState.phase = CustomizeUiState.DeletingCombination
            snapshotJob = appScope.launch {
                val animation = Animatable(0f)
                animation.animateTo(1f, tween(280)) {
                    pickerState.deleteScale = 1f - value * 0.4f
                    pickerState.deleteAlpha = 1f - value
                }
                val deletedIndex = pickerState.orderIds.indexOf(scheduleId)
                pickerState.orderIds.remove(scheduleId)
                pickerState.snapshots.remove(scheduleId)
                appScope.launch { ScheduleSnapshotStore.delete(context, scheduleId) }
                viewModel.deleteSchedule(scheduleId)
                val nextId = pickerState.orderIds.getOrNull(deletedIndex.coerceAtMost(pickerState.orderIds.lastIndex))
                    ?: pickerState.orderIds.firstOrNull()
                pickerState.deletingScheduleId = null
                pickerState.deleteReveal = 0f
                pickerState.deleteScale = 1f
                pickerState.deleteAlpha = 1f
                pickerState.phase = CustomizeUiState.Picker
                nextId?.let(::switchPickerSchedule)
            }
        }
    }
}
