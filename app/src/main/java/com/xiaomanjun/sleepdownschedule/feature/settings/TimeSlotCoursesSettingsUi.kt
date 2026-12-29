package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.os.Build
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.floatingactionbutton.CouiFabDefaults
import com.itos.coui.floatingactionbutton.Fab
import com.itos.coui.icons.CouiIcons
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownFloatingAddButton
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.animateScrollToTop
import com.xiaomanjun.sleepdownschedule.ui.interaction.listViewportInput
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsFloatingActionArea
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.domain.schedule.*
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorPickerOverlay
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorPickerRequest
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.transition.LiveTransitionButton
import com.xiaomanjun.sleepdownschedule.transition.TransitionLaunchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.util.UUID
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardDeleteBottomSpace
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardDeletionSelection
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardSelectionCheck
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardSelectionChrome
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CourseManagementCardCornerRadius
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CourseManagementCardShape
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.designsystem.cardSelectionInteraction
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsPickerValueRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTextFieldRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference

/** The schedule page contains only the same navigation row used by other settings. */
@Composable
internal fun TimeSlotCoursesSettingsRow(config: ScheduleConfigEntity, onOpen: () -> Unit) {
    val decoded = remember(config.timeSlotCoursesJson) { runCatching { decodeTimeSlotCourses(config.timeSlotCoursesJson) } }
    val context = LocalContext.current
    SettingsNavigationRow(context.getString(R.string.time_slot_title),
        decoded.fold(
            onSuccess = { if (it.isEmpty()) context.getString(R.string.time_slot_empty_summary) else context.getString(R.string.time_slot_count_summary, it.size) },
            onFailure = { context.getString(R.string.time_slot_decode_failed) }
        ), onClick = onOpen)
}

/** Only a confirmed entry is persisted; the parent schedule's other settings stay independent. */
@Composable
fun TimeSlotCourseManagementScreen(
    state: AppState,
    exitCommitRequest: Int = 0,
    onExitCommitFinished: (Boolean) -> Unit = {},
    onExitInterceptionChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val repository = remember(context) { context.scheduleData.repository }
    val scope = rememberCoroutineScope()
    val config = settingsVisualConfig(state.config)
    val activity = context.timeSlotTransitionActivity()
    val pageColor = settingsPageBackground(config)
    val dark = appUsesDarkTheme(config)
    val bodyBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "special-course-list") {
        drawRect(pageColor)
        drawContent()
    }
    var launching by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val decoded = remember(state.config.timeSlotCoursesJson) {
        runCatching { decodeTimeSlotCourses(state.config.timeSlotCoursesJson) }
    }
    val courses = decoded.getOrDefault(emptyList())
    val currentCourses by rememberUpdatedState(courses)
    val currentState by rememberUpdatedState(state)
    val selection = remember(state.config.id) { CardDeletionSelection() }
    SideEffect { onExitInterceptionChange(launching != null || selection.active) }
    DisposableEffect(Unit) { onDispose { onExitInterceptionChange(false) } }
    LaunchedEffect(exitCommitRequest) {
        if (exitCommitRequest > 0) {
            val canLeave = launching == null && !selection.active
            if (launching == null && selection.active) selection.cancel()
            onExitCommitFinished(canLeave)
        }
    }
    fun open(original: TimeSlotCourse?, sourceView: View?) {
        val owner = activity ?: return
        if (launching != null) return
        val key = original?.id?.let { "slot:$it" } ?: "add"
        launching = key
        error = null
        scope.launch {
            try {
                val result = openTimeSlotCourseEditor(owner, currentState, original, pageColor.toArgb(),
                    canReturn = {
                        if (original == null) currentCourses.size < MaxTimeSlotCourses
                            else currentCourses.any { it.id == original.id }
                    }, sourceView = sourceView, onSourceReleased = { launching = null })
                if (result is TransitionLaunchResult.Failed) error = context.getString(R.string.time_slot_open_failed)
            } catch (failure: Exception) {
                launching = null
                if (failure is CancellationException) throw failure
                error = failure.message ?: context.getString(R.string.time_slot_page_failed)
            }
        }
    }
    val canAdd = decoded.isSuccess && courses.size < MaxTimeSlotCourses
    val grid = rememberLazyStaggeredGridState()
    val edge = rememberCouiOverscrollEffect()
    Box(Modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            state = grid,
            modifier = Modifier.fillMaxSize().glassBackdropProducer(bodyBackdrop)
                .animateScrollToTop { if (grid.canScrollBackward) grid.animateScrollToItem(0) }
                .listViewportInput(grid, edge, itemCount = { grid.layoutInfo.totalItemsCount },
                    scrollTo = { grid.scrollToItem(it) }),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = detailContentTopPadding() + 12.dp,
                bottom = detailContentBottomPadding() + CardDeleteBottomSpace,
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalItemSpacing = 8.dp,
            userScrollEnabled = false,
            overscrollEffect = null,
        ) {
            item(key = "description", span = StaggeredGridItemSpan.FullLine) {
                Text(context.getString(R.string.time_slot_hint),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(courses, key = { "slot:${it.id}" }) { slot ->
                val resolved = remember(slot, state.periods) { resolvedTimeSlotCourse(slot, state.periods) }
                LiveTransitionButton(Modifier.fillMaxWidth(), cornerRadius = CourseManagementCardCornerRadius) { sourceView ->
                    TimeSlotCourseCard(resolved, selection, launching == null, dark) { open(slot, sourceView) }
                }
            }
            val problem = decoded.exceptionOrNull()?.let { context.getString(R.string.time_slot_decode_error, it.message.orEmpty()) } ?: error
            if (problem != null) item(key = "error", span = StaggeredGridItemSpan.FullLine) {
                Text(problem, color = MaterialTheme.colorScheme.error)
            }
            if (courses.size >= MaxTimeSlotCourses) item(key = "limit", span = StaggeredGridItemSpan.FullLine) {
                Text(context.getString(R.string.time_slot_limit, MaxTimeSlotCourses), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        if (!selection.active) Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = 16.dp)) {
            LiveTransitionButton { sourceView ->
                val onAdd = { open(null, sourceView) }
                val primary = MaterialTheme.colorScheme.primary
                if (Build.VERSION.SDK_INT >= 34 && LocalVisualEffects.current.usesCouiControls && canAdd) {
                    Fab(backdrop = rememberCouiGlassBackdrop(bodyBackdrop), onClick = onAdd, dark = dark,
                        material = CouiFabDefaults.translucentMaterial(primary, dark)) {
                        Icon(Icons.Rounded.Add, context.getString(R.string.time_slot_add_description), Modifier.size(24.dp), tint = Color.White)
                    }
                } else {
                    SleepDownFloatingAddButton(bodyBackdrop, context.getString(R.string.time_slot_add_description), onAdd,
                        primary.copy(alpha = .76f), blurRadius = 8.dp, enabled = canAdd, buttonSize = 56.dp)
                }
            }
        }
        CardSelectionChrome(
            selection = selection,
            cards = remember(courses) { courses.associateBy(TimeSlotCourse::id) },
            config = config,
            backdrop = bodyBackdrop,
            confirmationTitle = context.getString(R.string.time_slot_delete_title),
            confirmationMessage = { count -> context.getString(R.string.time_slot_delete_message, count) },
            onDelete = { repository.deleteTimeSlotCourses(state.config.id, it) }
        )
    }
}

@Composable
private fun TimeSlotCourseCard(
    slot: TimeSlotCourse,
    selection: CardDeletionSelection,
    enabled: Boolean,
    dark: Boolean,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val foreground = colors.onSurface
    Column(
        Modifier.fillMaxWidth().clip(CourseManagementCardShape)
            .background(colors.surfaceContainerHigh)
            .cardSelectionInteraction(selection, slot.id, enabled, dark, onClick = onOpen)
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(slot.name, Modifier.weight(1f), color = foreground,
                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (selection.active) CardSelectionCheck(
                checked = slot.id in selection.selectedKeys, enabled = enabled && !selection.deleting, dark = dark
            )
        }
        TimeSlotCourseCardInfo(Icons.Outlined.Schedule, "${slot.startTime}–${slot.endTime}", foreground)
        TimeSlotCourseCardInfo(Icons.Outlined.CalendarToday, timeSlotWeekdaySummary(slot.weekdays), foreground)
        val placement = if (slot.displayMode == TimeSlotDisplayMode.INDEPENDENT)
            timeSlotAnchorLabel(slot.afterPeriod) else context.getString(R.string.time_slot_smart)
        TimeSlotCourseCardInfo(Icons.Outlined.ViewAgenda, placement, foreground)
        if (slot.location.isNotBlank()) TimeSlotCourseCardInfo(CouiIcons.Filled.Location, slot.location, foreground)
    }
}

@Composable
private fun TimeSlotCourseCardInfo(icon: ImageVector, label: String, foreground: Color) {
    Row(
        Modifier.fillMaxWidth().clip(Capsule()).background(foreground.copy(alpha = 0.06f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = foreground.copy(alpha = 0.66f))
        Text(label, Modifier.weight(1f), color = foreground.copy(alpha = 0.82f),
            style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun TimeSlotCourseEditorScreen(
    state: AppState, backdrop: Backdrop?, originalJson: String, handoffToken: Long,
    exitCommitRequest: Int, deleteRequest: Int, saveRequest: Int, onExitCommitFinished: (Boolean) -> Unit,
    onExitInterceptionChange: (Boolean) -> Unit, onSaveEnabledChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val repository = remember(context) { context.scheduleData.repository }
    val scope = rememberCoroutineScope()
    val original = remember(originalJson) { originalJson.takeIf(String::isNotEmpty)?.let { decodeTimeSlotCourses(it).single() } }
    val config = settingsVisualConfig(state.config)
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    SideEffect { onExitInterceptionChange(true) }
    DisposableEffect(Unit) { onDispose { onExitInterceptionChange(false) } }
    TimeSlotCourseEditor(original, state.periods, config, backdrop, LocalSettingsPopupBackdrop.current ?: backdrop,
        saving, error, exitCommitRequest, deleteRequest, saveRequest, onSaveEnabledChange,
        onClose = { if (!saving) onExitCommitFinished(true) },
        onSave = { updated ->
            if (!saving) {
                saving = true; error = null
                scope.launch {
                    try {
                        repository.saveTimeSlotCourse(state.config.id, original, updated)
                        if (updated == null) TimeSlotCourseStateHandoff.get(handoffToken)?.sourceRemoved = true
                        onExitCommitFinished(true)
                    } catch (failure: Exception) {
                        if (failure is CancellationException) throw failure
                        error = failure.message ?: context.getString(R.string.time_slot_save_failed)
                    } finally { saving = false }
                }
            }
        })
}

@Composable
private fun TimeSlotCourseEditor(
    original: TimeSlotCourse?, periods: List<PeriodEntity>, config: ScheduleConfigEntity,
    backdrop: Backdrop?, popupBackdrop: Backdrop?,
    saving: Boolean, saveError: String?, exitRequest: Int, deleteRequest: Int, saveRequest: Int,
    onSaveEnabledChange: (Boolean) -> Unit,
    onClose: () -> Unit, onSave: (TimeSlotCourse?) -> Unit
) {
    val context = LocalContext.current
    val defaultEnd = remember(periods) {
        ((periods.minByOrNull { it.periodIndex }?.startTime?.let(::parseTimeSlotTime)
            ?: LocalTime.of(8, 0)).toSecondOfDay() / 60 - 10).coerceAtLeast(1)
    }
    val resolvedOriginal = remember(original, periods) { original?.let { resolvedTimeSlotCourse(it, periods) } }
    val initialStart = resolvedOriginal?.startTime ?: formatTimeSlotTime(LocalTime.ofSecondOfDay(((defaultEnd - 20).coerceAtLeast(0) * 60).toLong()))
    val initialEnd = resolvedOriginal?.endTime ?: formatTimeSlotTime(LocalTime.ofSecondOfDay((defaultEnd * 60).toLong()))
    val initialIndices = original?.periodIndices.orEmpty().sorted().joinToString(",")
    val initialLessonTimes = original?.customPeriodTimes.orEmpty()
    val initialPositions = remember(initialStart, initialEnd, periods) { allowedTimeSlotAnchors(initialStart, initialEnd, periods) }
    val initialDays = (original?.weekdays ?: DefaultTimeSlotWeekdays).fold(0) { mask, day -> mask or (1 shl (day - 1)) }
    val id = rememberSaveable { original?.id ?: UUID.randomUUID().toString() }
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var location by rememberSaveable { mutableStateOf(original?.location.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var modeName by rememberSaveable { mutableStateOf((original?.displayMode ?: TimeSlotDisplayMode.INDEPENDENT).name) }
    val displayMode = TimeSlotDisplayMode.valueOf(modeName)
    var startWeek by rememberSaveable { mutableIntStateOf(original?.startWeek ?: 1) }
    val initialEndWeek = original?.endWeek ?: config.totalWeeks
    var endWeek by rememberSaveable { mutableIntStateOf(initialEndWeek) }
    var start by rememberSaveable { mutableStateOf(initialStart) }
    var end by rememberSaveable { mutableStateOf(initialEnd) }
    var indicesText by rememberSaveable { mutableStateOf(initialIndices) }
    var lessonTimes by rememberSaveable { mutableStateOf(initialLessonTimes) }
    var anchor by rememberSaveable {
        mutableIntStateOf(original?.afterPeriod?.takeIf { it in initialPositions } ?: initialPositions.firstOrNull() ?: 0)
    }
    var daysMask by rememberSaveable { mutableIntStateOf(initialDays) }
    var error by remember { mutableStateOf<String?>(null) }
    var showExit by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<CourseEditorPickerRequest?>(null) }
    var pickerVisible by remember { mutableStateOf(false) }
    val weekdays = (1..7).filter { daysMask and (1 shl (it - 1)) != 0 }
    val selectedPeriods = remember(indicesText) { indicesText.split(',').filter(String::isNotBlank).map(String::toInt) }
    val availablePeriods = remember(periods) { periods.map { it.periodIndex }.distinct().sorted() }
    val positions = remember(start, end, periods) { allowedTimeSlotAnchors(start, end, periods) }
    val positionError = if (positions.isEmpty()) context.getString(R.string.time_slot_adjust_period) else null
    val canSaveFromToolbar = original == null && !saving && name.isNotBlank() && anchor in positions
    SideEffect { onSaveEnabledChange(canSaveFromToolbar) }
    LaunchedEffect(positions) {
        if (positions.isNotEmpty() && anchor !in positions) anchor = positions.first()
    }
    val dirty = name != original?.name.orEmpty() || start != initialStart || end != initialEnd ||
        anchor != (original?.afterPeriod ?: 0) || daysMask != initialDays ||
        indicesText != initialIndices || lessonTimes != initialLessonTimes ||
        location != original?.location.orEmpty() || note != original?.note.orEmpty() ||
        displayMode != (original?.displayMode ?: TimeSlotDisplayMode.INDEPENDENT) ||
        startWeek != (original?.startWeek ?: 1) || endWeek != initialEndWeek
    fun requestClose() { if (!saving) { if (dirty) showExit = true else onClose() } }
    // Do not replay an exit request that belonged to the list or previous editor.
    var handledExit by remember { mutableIntStateOf(exitRequest) }
    LaunchedEffect(exitRequest) {
        if (handledExit != exitRequest) { handledExit = exitRequest; requestClose() }
    }
    var handledDelete by remember { mutableIntStateOf(deleteRequest) }
    LaunchedEffect(deleteRequest) {
        if (handledDelete != deleteRequest) {
            handledDelete = deleteRequest
            if (original != null && !saving) showDelete = true
        }
    }
    fun submit() {
        if (anchor !in positions) { error = positionError ?: context.getString(R.string.time_slot_choose_position); return }
        val updated = TimeSlotCourse(id, name.trim(), start, end, anchor, weekdays, selectedPeriods,
            lessonTimes.takeIf(String::isNotBlank), displayMode, location.trim(), note.trim(), startWeek,
            endWeek.takeUnless { original?.endWeek == null && it == config.totalWeeks })
        val failure = runCatching { validateTimeSlotCourses(listOf(updated)) }.exceptionOrNull()
        if (failure != null) error = failure.message else { error = null; showExit = false; onSave(updated) }
    }
    var handledSave by remember { mutableIntStateOf(saveRequest) }
    LaunchedEffect(saveRequest) {
        if (handledSave != saveRequest) {
            handledSave = saveRequest
            if (canSaveFromToolbar) submit()
        }
    }
    fun updateClock(newStart: String, newEnd: String) {
        start = newStart; end = newEnd
        val nextPositions = allowedTimeSlotAnchors(newStart, newEnd, periods)
        anchor = anchor.takeIf { it in nextPositions } ?: nextPositions.firstOrNull() ?: 0
        error = null
    }
    val timeLabel = when {
        lessonTimes.isNotBlank() -> context.getString(R.string.time_slot_hours, selectedPeriods.size, start, end)
        selectedPeriods.size == 1 -> context.getString(R.string.time_slot_single_period, selectedPeriods.first(), start, end)
        selectedPeriods.isNotEmpty() -> context.getString(R.string.time_slot_period_range, selectedPeriods.first(), selectedPeriods.last(), start, end)
        else -> "$start–$end"
    }
    val pageColor = settingsPageBackground(config)
    val bodyBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "special-course-editor") {
        drawRect(pageColor)
        drawContent()
    }
    var actionHeight by remember { mutableIntStateOf(0) }
    val actionClearance = if (original != null) {
        with(LocalDensity.current) { actionHeight.toDp().coerceAtLeast(42.dp) } + 18.dp
    } else 0.dp
    val formList = rememberLazyListState()
    val formError = error ?: saveError ?: positionError
    LaunchedEffect(formError) {
        if (original == null && formError != null && formList.canScrollBackward) formList.animateScrollToItem(0)
    }
    Box(Modifier.fillMaxSize()) {
        SleepDownSecondaryPageList(
            modifier = Modifier.fillMaxSize().glassBackdropProducer(bodyBackdrop).imePadding(),
            state = formList,
            contentTopPadding = detailContentTopPadding(),
            contentBottomPadding = detailContentBottomPadding() + actionClearance
        ) {
            if (original == null && formError != null) item(key = "save-error") {
                Text(formError, Modifier.padding(horizontal = 8.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.error)
            }
            item(key = "identity") {
                GlassPreferenceSection(context.getString(R.string.time_slot_basic)) {
                    SettingsGroup(backdrop, config, Modifier.fillMaxWidth()) {
                        SettingsTextFieldRow(context.getString(R.string.time_slot_name), name, { name = it.take(MaxTimeSlotNameLength); error = null },
                            enabled = !saving, placeholder = context.getString(R.string.time_slot_name_placeholder))
                        SettingsDivider()
                        SettingsTextFieldRow(context.getString(R.string.time_slot_location), location, { location = it.take(200) }, enabled = !saving, placeholder = context.getString(R.string.time_slot_optional))
                        SettingsDivider()
                        SettingsTextFieldRow(context.getString(R.string.time_slot_note), note, { note = it.take(2000) }, enabled = !saving, placeholder = context.getString(R.string.time_slot_optional))
                    }
                }
            }
            item(key = "timing") {
                GlassPreferenceSection(context.getString(R.string.time_slot_schedule)) {
                    SettingsGroup(backdrop, config, Modifier.fillMaxWidth()) {
                        SettingsPickerValueRow(context.getString(R.string.time_slot_period), timeLabel, enabled = !saving && availablePeriods.isNotEmpty(),
                            valueBelowTitle = true, onClick = {
                            val suggested = selectedPeriods.ifEmpty {
                                courseAnchorPeriodsForTimeRange(LocalTime.parse(start), LocalTime.parse(end), periods)
                            }
                            val first = suggested.firstOrNull()?.let(availablePeriods::indexOf)?.takeIf { it >= 0 } ?: 0
                            val last = (suggested.lastOrNull()?.let(availablePeriods::indexOf) ?: first).coerceAtLeast(first)
                            val usesPeriods = selectedPeriods.isNotEmpty() && lessonTimes.isBlank()
                            picker = CourseEditorPickerRequest.Period(
                                title = context.getString(R.string.time_slot_choose_period), labels = availablePeriods.map { context.getString(R.string.course_period_item, it) },
                                startIndex = first, endIndex = last, endIndexUpperBound = availablePeriods.lastIndex,
                                customStartTime = start.takeUnless { usesPeriods }, customEndTime = end.takeUnless { usesPeriods },
                                regularStartTime = start, regularEndTime = end,
                                periodIndices = selectedPeriods.ifEmpty { availablePeriods.subList(first, last + 1) },
                                availablePeriodIndices = availablePeriods,
                                customPeriodTimes = lessonTimes.takeIf(String::isNotBlank),
                                customTimeMatchesPeriods = usesPeriods && availablePeriods.containsAll(selectedPeriods),
                                onConfirmPeriods = { from, to ->
                                    val selected = availablePeriods.subList(from, to + 1)
                                    val firstPeriod = periods.first { it.periodIndex == selected.first() }
                                    val lastPeriod = periods.first { it.periodIndex == selected.last() }
                                    indicesText = selected.joinToString(","); lessonTimes = ""
                                    updateClock(firstPeriod.startTime, lastPeriod.endTime)
                                },
                                onConfirmCustomTime = { newStart, newEnd ->
                                    indicesText = ""; lessonTimes = ""; updateClock(newStart, newEnd)
                                },
                                onConfirmLessonTimes = { times ->
                                    indicesText = times.joinToString(",") { it.index.toString() }
                                    lessonTimes = encodeCoursePeriodTimes(times).orEmpty()
                                    updateClock(formatTimeSlotTime(times.first().start), formatTimeSlotTime(times.last().end))
                                })
                            pickerVisible = true
                        })
                        SettingsDivider()
                        SettingsPickerValueRow(context.getString(R.string.time_slot_weekday), timeSlotWeekdaySummary(weekdays), valueBelowTitle = true,
                            enabled = !saving, onClick = {
                            val days = if (config.weekStartsOnSunday) listOf(7, 1, 2, 3, 4, 5, 6) else (1..7).toList()
                            picker = CourseEditorPickerRequest.Grid(context.getString(R.string.time_slot_choose_weekday), days.map { context.getString(R.string.calendar_weekday, it) },
                                days.indices.filterTo(linkedSetOf()) { days[it] in weekdays }, 7) { selected ->
                                daysMask = selected.fold(0) { mask, index -> mask or (1 shl (days[index] - 1)) }; error = null
                            }
                            pickerVisible = true
                        })
                        SettingsDivider()
                        SettingsPickerValueRow(context.getString(R.string.time_slot_weeks), "${startWeek}–${endWeek}", enabled = !saving, onClick = {
                            val lastWeek = maxOf(config.totalWeeks, startWeek, endWeek)
                            picker = CourseEditorPickerRequest.Wheel(context.getString(R.string.time_slot_choose_weeks), (1..lastWeek).map { context.getString(R.string.course_week_item, it) },
                                startIndex = startWeek - 1, endIndex = endWeek - 1) { from, to ->
                                startWeek = from + 1
                                endWeek = (to ?: from) + 1
                            }
                            pickerVisible = true
                        })
                    }
                }
            }
            item(key = "appearance") {
                GlassPreferenceSection(context.getString(R.string.time_slot_schedule_display)) {
                    SettingsGroup(backdrop, config, Modifier.fillMaxWidth()) {
                        val description = if (displayMode == TimeSlotDisplayMode.INDEPENDENT)
                            context.getString(R.string.time_slot_independent_summary)
                        else context.getString(R.string.time_slot_smart_summary)
                        SleepDownLiquidDropdownPreference(items = listOf(context.getString(R.string.time_slot_independent), context.getString(R.string.time_slot_smart)),
                            selectedIndex = SelectableTimeSlotDisplayModes.indexOf(displayMode).takeIf { it >= 0 } ?: 1,
                            title = context.getString(R.string.time_slot_display_mode), summary = description,
                            backdrop = popupBackdrop, config = config, enabled = !saving,
                            onSelectedIndexChange = { modeName = SelectableTimeSlotDisplayModes[it].name })
                        if (displayMode == TimeSlotDisplayMode.INDEPENDENT) {
                            SettingsDivider()
                            SettingsPickerValueRow(context.getString(R.string.time_slot_display_position), if (positions.isEmpty()) context.getString(R.string.time_slot_adjust_period) else timeSlotAnchorLabel(anchor),
                                enabled = !saving && positions.isNotEmpty(), onClick = {
                                picker = CourseEditorPickerRequest.Wheel(context.getString(R.string.time_slot_choose_position), positions.map(::timeSlotAnchorLabel),
                                    positions.indexOf(anchor).coerceAtLeast(0)) { index, _ -> anchor = positions[index] }
                                pickerVisible = true
                            })
                        }
                    }
                }
            }
        }
        if (original != null) SettingsFloatingActionArea(pageColor, appUsesDarkTheme(config), followIme = false) { modifier ->
            Column(modifier.onSizeChanged { actionHeight = it.height },
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                formError?.let { message ->
                    Text(message, Modifier.padding(horizontal = 6.dp), color = MaterialTheme.colorScheme.error)
                }
                SettingsActionButton(if (saving) context.getString(R.string.time_slot_saving) else context.getString(R.string.time_slot_save), bodyBackdrop, ::submit,
                    modifier = Modifier.fillMaxWidth(), glowing = true, enabled = !saving && positions.isNotEmpty())
            }
        }
    }
    picker?.let { request ->
        CourseEditorPickerOverlay(pickerVisible, request, popupBackdrop, config,
            onDismiss = { pickerVisible = false }, onDismissFinished = { picker = null })
    }
    if (showExit) LiquidAlertDialog(context.getString(R.string.time_slot_save_title), context.getString(R.string.time_slot_save_message),
        listOf(
            LiquidAlertAction(context.getString(R.string.time_slot_save), LiquidAlertActionStyle.Primary, enabled = !saving && positions.isNotEmpty()) { submit() },
            LiquidAlertAction(context.getString(R.string.time_slot_discard), LiquidAlertActionStyle.Destructive, enabled = !saving) { onClose() },
            LiquidAlertAction(context.getString(R.string.time_slot_continue_editing), LiquidAlertActionStyle.Cancel) { showExit = false }
        ), config, onDismissRequest = { showExit = false })
    if (showDelete) LiquidAlertDialog(context.getString(R.string.time_slot_delete_title), context.getString(R.string.time_slot_delete_placeholder, original?.name.orEmpty()),
        listOf(
            LiquidAlertAction(context.getString(R.string.time_slot_cancel), LiquidAlertActionStyle.Cancel) { showDelete = false },
            LiquidAlertAction(context.getString(R.string.settings_detail_delete), LiquidAlertActionStyle.Destructive, enabled = !saving) { showDelete = false; onSave(null) }
        ), config, onDismissRequest = { showDelete = false })
}
