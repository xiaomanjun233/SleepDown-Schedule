package com.xiaomanjun.sleepdownschedule.app.ui.home

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePickerFrames
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomePickerViewport
import com.xiaomanjun.sleepdownschedule.app.ui.home.schedule.HomeSchedulePicker
import com.xiaomanjun.sleepdownschedule.data.festive.FestiveThemeRepository
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog
import com.xiaomanjun.sleepdownschedule.feature.home.personalization.PersonalizationSession
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Keeps the live personalization preview session synchronized with persisted schedule changes. */
@Composable
internal fun HomePersonalizationSessionEffects(
    session: PersonalizationSession,
    baseConfig: ScheduleConfigEntity,
    activeScheduleId: Int,
) {
    LaunchedEffect(baseConfig, session.pendingCommit) {
        session.acknowledge(baseConfig)
    }
    LaunchedEffect(activeScheduleId) {
        session.selectSchedule(activeScheduleId)
    }
}

/** Restores or syncs festive theme metadata when allowed by user preferences, or clears active state. */
@Composable
internal fun HomeFestiveThemeSyncEffect(
    context: Context,
    networkAllowed: Boolean,
    today: LocalDate,
) {
    LaunchedEffect(networkAllowed, today) {
        if (networkAllowed) {
            FestiveThemeRepository.shared.restoreCachedIfAllowed(context, today = today)
            FestiveThemeRepository.shared.syncIfAllowed(context, today = today)
        } else {
            FestiveThemeRepository.shared.clearActiveState()
        }
    }
}

/** Prewarms the current schedule snapshot once the home surface is settled and idle. */
@Composable
internal fun HomeSchedulePrewarmEffect(
    picker: HomeSchedulePicker,
    warmPreview: Boolean,
    state: AppState,
    viewport: HomePickerViewport,
    today: LocalDate,
) {
    LaunchedEffect(picker, warmPreview, state, viewport, today) {
        if (!warmPreview) return@LaunchedEffect
        delay(700)
        picker.prewarmCurrentScheduleSnapshot()
    }
}

/** Returns an action that launches the system photo picker and captures a wallpaper-editor entry frame. */
@Composable
internal fun rememberHomeWallpaperPickerAction(
    appScope: CoroutineScope,
    pickerFrames: HomePickerFrames,
    sceneLayer: GraphicsLayer,
    onEditWallpaper: (HomeDialog.EditWallpaper) -> Unit,
): () -> Unit {
    val currentOnEdit = rememberUpdatedState(onEditWallpaper)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            appScope.launch {
                val entrySnapshot = runCatching {
                    pickerFrames.captureRenderToken += 1
                    withFrameNanos { }
                    sceneLayer.toImageBitmap().asAndroidBitmap()
                }.getOrNull()
                currentOnEdit.value(HomeDialog.EditWallpaper(uri, entrySnapshot))
            }
        }
    }
    return {
        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}
