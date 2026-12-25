package com.xiaomanjun.sleepdownschedule.feature.schedule.picker

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.model.AppState

sealed interface CustomizeUiState {
    data object Home : CustomizeUiState
    data object ShowingEntryButton : CustomizeUiState
    data object CapturingSnapshots : CustomizeUiState
    data object EnteringPicker : CustomizeUiState
    data object Picker : CustomizeUiState
    data object CreatingCombination : CustomizeUiState
    data object DeletingCombination : CustomizeUiState
    data object Applying : CustomizeUiState
    data object ExitingPicker : CustomizeUiState
}

@Stable
class SchedulePickerState {
    var phase by mutableStateOf<CustomizeUiState>(CustomizeUiState.Home)
    var selectedScheduleId by mutableStateOf<Int?>(null)
    val currentSnapshot: Bitmap? get() = selectedScheduleId?.let(snapshots::get)
    var transitionFromSnapshot by mutableStateOf<Bitmap?>(null)
    val snapshots = mutableStateMapOf<Int, Bitmap>()
    val staleSnapshots = mutableStateListOf<Int>()
    val unavailablePreviews = mutableStateListOf<Int>()
    val orderIds = mutableStateListOf<Int>()
    val enterProgress = Animatable(0f)
    val chromeProgress = Animatable(0f)
    val pageSpacingProgress = Animatable(0f)
    val cornerProgress = Animatable(0f)
    val realHomeRevealProgress = Animatable(0f)
    var deletingScheduleId by mutableStateOf<Int?>(null)
    var deleteReveal by mutableFloatStateOf(0f)
    var deleteScale by mutableFloatStateOf(1f)
    var deleteAlpha by mutableFloatStateOf(1f)
    var preparingExit by mutableStateOf(false)

    val overlayVisible: Boolean
        get() = phase !is CustomizeUiState.Home && phase !is CustomizeUiState.ShowingEntryButton

    val interactionsLocked: Boolean
        get() = phase !is CustomizeUiState.Picker

    val entering: Boolean
        get() = phase is CustomizeUiState.CapturingSnapshots || phase is CustomizeUiState.EnteringPicker

    fun startDeleteReveal(scheduleId: Int) {
        deletingScheduleId = scheduleId
        deleteReveal = 1f
    }

    fun clearDeleteReveal(): Boolean {
        if (deletingScheduleId == null) return false
        deletingScheduleId = null
        deleteReveal = 0f
        return true
    }

    /** Replace a preview without invalidating a bitmap that Compose may still be drawing. */
    fun putSnapshot(scheduleId: Int, bitmap: Bitmap, stale: Boolean = false) {
        // `Bitmap.asImageBitmap()` wraps the same native allocation. The old card can remain
        // in the render tree for one or more frames after this map entry changes, so recycling
        // here causes an immediate native crash on the next draw. The bounded map drops the
        // reference and lets the platform reclaim the old allocation after Compose releases it.
        snapshots[scheduleId] = bitmap
        if (stale) {
            if (scheduleId !in staleSnapshots) staleSnapshots.add(scheduleId)
        } else {
            staleSnapshots.remove(scheduleId)
        }
    }

    /** Remove a preview while allowing the current Compose frame to finish using it. */
    fun removeSnapshot(scheduleId: Int) {
        snapshots.remove(scheduleId)
        staleSnapshots.remove(scheduleId)
    }

    /** Clear picker references. Compose owns the draw lifecycle of the wrapped bitmaps. */
    private fun releaseSnapshots() {
        snapshots.clear()
        staleSnapshots.clear()
        transitionFromSnapshot = null
    }

    fun reset() {
        phase = CustomizeUiState.Home
        selectedScheduleId = null
        releaseSnapshots()
        deletingScheduleId = null
        deleteReveal = 0f
        deleteScale = 1f
        deleteAlpha = 1f
        preparingExit = false
        orderIds.clear()
        unavailablePreviews.clear()
    }

}

@Composable
fun rememberSchedulePickerState(): SchedulePickerState = remember { SchedulePickerState() }

fun AppState.forSchedule(scheduleId: Int): AppState? {
    if (!loaded) return null
    val targetConfig = allConfigs.firstOrNull { it.id == scheduleId } ?: return null
    val targetPeriods = allPeriods.filter { it.scheduleId == scheduleId }
    if (targetPeriods.isEmpty()) return null
    return copy(
        courses = allCourses.filter { it.scheduleId == scheduleId },
        config = targetConfig,
        periods = targetPeriods,
    )
}
