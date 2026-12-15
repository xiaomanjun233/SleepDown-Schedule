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
import com.xiaomanjun.sleepdownschedule.defaultConfig
import com.xiaomanjun.sleepdownschedule.defaultPeriods
import com.xiaomanjun.sleepdownschedule.model.AppState

sealed interface CustomizeUiState {
    data object Home : CustomizeUiState
    data object ShowingEntryButton : CustomizeUiState
    data object CapturingSnapshots : CustomizeUiState
    data object EnteringPicker : CustomizeUiState
    data object Picker : CustomizeUiState
    data object CreatingCombination : CustomizeUiState
    data object DeletingCombination : CustomizeUiState
    data object ExitingEditor : CustomizeUiState
    data object Applying : CustomizeUiState
    data object ExitingPicker : CustomizeUiState
}

@Stable
class SchedulePickerState {
    var phase by mutableStateOf<CustomizeUiState>(CustomizeUiState.Home)
    var selectedScheduleId by mutableStateOf<Int?>(null)
    var currentSnapshot by mutableStateOf<Bitmap?>(null)
    var currentSnapshotScheduleId by mutableStateOf<Int?>(null)
    var transitionFromSnapshot by mutableStateOf<Bitmap?>(null)
    val snapshots = mutableStateMapOf<Int, Bitmap>()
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
    var animatedTargetScheduleId by mutableStateOf<Int?>(null)
    var preparingExit by mutableStateOf(false)
    var renamingScheduleId by mutableStateOf<Int?>(null)
    var renameDraft by mutableStateOf("")

    val overlayVisible: Boolean
        get() = phase !is CustomizeUiState.Home && phase !is CustomizeUiState.ShowingEntryButton

    val interactionsLocked: Boolean
        get() = phase !is CustomizeUiState.Picker

    fun reset() {
        phase = CustomizeUiState.Home
        selectedScheduleId = null
        currentSnapshot = null
        currentSnapshotScheduleId = null
        transitionFromSnapshot = null
        deletingScheduleId = null
        deleteReveal = 0f
        deleteScale = 1f
        deleteAlpha = 1f
        animatedTargetScheduleId = null
        preparingExit = false
        renamingScheduleId = null
        renameDraft = ""
        orderIds.clear()
    }
}

@Composable
fun rememberSchedulePickerState(): SchedulePickerState = remember { SchedulePickerState() }

fun AppState.forSchedule(scheduleId: Int): AppState {
    val targetConfig = allConfigs.firstOrNull { it.id == scheduleId } ?: defaultConfig(scheduleId)
    val targetPeriods = allPeriods.filter { it.scheduleId == scheduleId }.ifEmpty { defaultPeriods(scheduleId) }
    return copy(
        courses = allCourses.filter { it.scheduleId == scheduleId },
        config = targetConfig,
        periods = targetPeriods,
        loaded = true
    )
}
