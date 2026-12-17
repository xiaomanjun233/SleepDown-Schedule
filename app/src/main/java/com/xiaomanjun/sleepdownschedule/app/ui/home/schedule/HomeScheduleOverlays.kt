package com.xiaomanjun.sleepdownschedule.app.ui.home.schedule

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeDetailCapture
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import com.xiaomanjun.sleepdownschedule.defaultConfig
import com.xiaomanjun.sleepdownschedule.defaultPeriods
import com.xiaomanjun.sleepdownschedule.feature.agent.homeCountdownShockwave
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarState
import com.xiaomanjun.sleepdownschedule.feature.home.ScheduleManagerEntryPill
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleShareSource
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.QuickScheduleDraft
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.QuickScheduleSettingsSheets
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerOverlay
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerState
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassMiuixSettingsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.MiuixPopupHost

internal class HomeQuickSettings {
    var draft by mutableStateOf<QuickScheduleDraft?>(null)
    var returnToManager by mutableStateOf(false)

    fun show(next: QuickScheduleDraft?, returnToManager: Boolean = false) {
        this.returnToManager = returnToManager
        draft = next
    }
}

@Composable
internal fun HomeQuickSettingsHost(
    settings: HomeQuickSettings,
    config: ScheduleConfigEntity,
    picker: HomeSchedulePicker,
    pickerState: SchedulePickerState,
    pickerSceneBackdrop: LayerBackdrop,
    chromeBackdrop: Backdrop,
    capture: HomeDetailCapture,
    latestAllSchedulesState: State<AppState>,
    viewModel: ScheduleViewModel,
    appScope: CoroutineScope
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    // Overlay content is subcomposed by the host, not at its call site. Preserve the
    // same Miuix/Glass CompositionLocals that wrapped the 1.1.5 host; otherwise sheet
    // rows fall back to the taller non-Miuix implementation and their dividers become
    // visible. The host remains a sibling of the backdrop producer, so this does not
    // reintroduce the former producer/consumer recursion.
    Box(Modifier.fillMaxSize().then(capture.popupRecorder())) {
        GlassMiuixSettingsTheme(settingsVisualConfig(config)) {
            MiuixPopupHost()
            // A fresh, local sheet host is a sibling of every page producer.
            QuickScheduleSettingsSheets(
                draft = settings.draft,
                savedDraft = settings.draft?.let { picker.quickDraftFor(it.scheduleId) },
                config = config,
                // The home/chrome producers are siblings below the sheet, so this remains a real
                // liquid backdrop without ever recording the dialog that consumes it. In particular,
                // do not restore the former root-level quickSheetBackdrop: it caused the native
                // RenderThread recursion when the new-schedule sheet opened after Picker exit.
                backdrop = if (pickerState.overlayVisible) pickerSceneBackdrop else chromeBackdrop,
                managerScene = pickerSceneBackdrop.takeIf { pickerState.overlayVisible },
                onDraftChange = { settings.draft = it },
                onDismiss = { settings.draft = null },
                onDismissFinished = {
                    // Direct customization leaves the manager below the sheet. New-schedule setup
                    // still returns through the existing home-to-picker Morph after its sheet closes.
                    if (settings.returnToManager && !pickerState.overlayVisible) {
                        settings.returnToManager = false
                        pickerState.phase = CustomizeUiState.Home
                        picker.enterCustomizePage()
                    }
                },
                onSave = { draft, onSaved ->
                    val latest = latestAllSchedulesState.value
                    val active = viewModel.state.value
                    val baseConfig = latest.allConfigs.firstOrNull { it.id == draft.scheduleId }
                        ?: active.config.takeIf { it.id == draft.scheduleId }
                        ?: return@QuickScheduleSettingsSheets
                    val totalWeeks = draft.totalWeeks.coerceIn(1, 60)
                    val manualWeek = draft.currentWeek.coerceIn(1, totalWeeks)
                    val datedConfig = baseConfig.copy(
                        totalWeeks = totalWeeks,
                        currentWeek = manualWeek,
                        termStartDate = draft.termStartDate.ifBlank { null },
                        autoCurrentWeek = draft.autoCurrentWeek,
                        hideEmptyWeekends = draft.hideEmptyWeekends,
                        showNonCurrentWeekCourses = draft.showNonCurrentWeekCourses,
                        weekStartsOnSunday = draft.weekStartsOnSunday
                    )
                    val periods = latest.allPeriods.filter { it.scheduleId == draft.scheduleId }
                        .ifEmpty { active.periods.takeIf { active.config.id == draft.scheduleId }.orEmpty() }
                        .ifEmpty { defaultPeriods(draft.scheduleId) }
                    viewModel.saveConfigForSchedule(
                        draft.scheduleId,
                        // The automatic display week is derived at runtime. Persist the
                        // selected fallback instead of writing a clamped pre-term week 1.
                        datedConfig.copy(currentWeek = manualWeek),
                        periods,
                        onSaved
                    )
                },
                onDetailedSettings = { scheduleId, resolveSourceBounds, sourceWindow, sourceView, saveBeforeOpening ->
                    val activity = context.findActivity() ?: return@QuickScheduleSettingsSheets
                    capture.openSettings(
                        activity, appScope, density, scheduleId, resolveSourceBounds,
                        sourceWindow, sourceView, saveBeforeOpening
                    )
                }
            )
        }
    }
}

@Composable
internal fun BoxScope.HomeScheduleManager(
    showEntry: Boolean,
    showScheduleEntryPill: Boolean,
    config: ScheduleConfigEntity,
    picker: HomeSchedulePicker,
    pickerState: SchedulePickerState,
    settings: HomeQuickSettings,
    homeSidebarState: HomeSidebarState,
    pickerSceneBackdrop: LayerBackdrop,
    chromeBackdrop: Backdrop,
    schedules: State<AppState>,
    viewModel: ScheduleViewModel,
    appScope: CoroutineScope
) {
    val context = LocalContext.current
    val allSchedulesState by schedules
    // This control intentionally lives outside the recorded home layer. It can be visible
    // while the real home is pre-captured without becoming part of its own preview bitmap.
    if (showEntry) {
        ScheduleManagerEntryPill(
            visible = showScheduleEntryPill,
            backdrop = chromeBackdrop,
            config = config,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .zIndex(89f)
                .homeCountdownShockwave(0.85f),
            onClick = picker::enterCustomizePage,
            onDismiss = picker::dismissEntry
        )
    }

    SchedulePickerOverlay(
        pickerState = pickerState,
        allState = allSchedulesState,
        backdrop = chromeBackdrop,
        dialogBackdrop = pickerSceneBackdrop,
        contentStartInset = homeSidebarState.targetContentInset,
        contentEndInset = homeSidebarState.endInset,
        contentTopInset = homeSidebarState.targetContentTopInset,
        onPageSelected = picker::switchPickerSchedule,
        onApply = { picker.exitPicker(apply = true) },
        onClose = { picker.exitPicker(apply = false) },
        onBack = { _ ->
            picker.exitPicker(apply = false)
        },
        onCreate = {
            picker.create { newId ->
                settings.show(picker.quickDraftFor(newId), returnToManager = true)
            }
        },
        onShare = { scheduleId, shareType ->
            val snapshot = allSchedulesState
            val source = ScheduleShareSource(
                snapshot.schedules.firstOrNull { it.id == scheduleId }?.name ?: "课表",
                snapshot.allConfigs.firstOrNull { it.id == scheduleId } ?: defaultConfig(scheduleId),
                snapshot.allPeriods.filter { it.scheduleId == scheduleId }.ifEmpty { defaultPeriods(scheduleId) },
                snapshot.allCourses.filter { it.scheduleId == scheduleId },
                snapshot.timetableCatalog
            )
            appScope.launch { source.share(context, shareType) }
        },
        onCustomize = { scheduleId ->
            if (pickerState.phase is CustomizeUiState.Picker) {
                settings.show(picker.quickDraftFor(scheduleId))
            }
        },
        onRename = viewModel::renameSchedule,
        onDeleteRequest = picker::delete,
        // Capture the complete manager (cards, title, indicators and actions) in a producer
        // that does not contain the later quick-settings sheet consumer.
        modifier = Modifier.glassBackdropProducer(pickerSceneBackdrop)
    )
}
