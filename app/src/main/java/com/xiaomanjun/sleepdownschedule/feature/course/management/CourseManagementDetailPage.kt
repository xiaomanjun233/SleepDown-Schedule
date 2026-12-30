package com.xiaomanjun.sleepdownschedule.feature.course.management

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.core.locale.periodsLabel
import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.core.locale.weeksLabel
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SwipeDeleteCardMotion
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SwipeDeleteCorners
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SwipeDeleteRow
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseAnchorPeriodsForTimeRange
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.domain.schedule.captureOriginalPeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveWeekPeriods
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.isHiddenByPeriodAlignment
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.domain.schedule.projectCourseArrangement
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseCardRow
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseColorPicker
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorCard
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorPickerOverlay
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorPickerRequest
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseField
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseTextCard
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseWeekSelectionMode
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseClockOrigin
import com.xiaomanjun.sleepdownschedule.feature.course.editor.inferCourseWeekSelectionMode
import com.xiaomanjun.sleepdownschedule.feature.course.editor.manualCourseClockError
import com.xiaomanjun.sleepdownschedule.feature.course.editor.toWeekParity
import com.xiaomanjun.sleepdownschedule.feature.course.editor.weeksForCourseWeekSelectionMode
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardAllowsCustomOverrides
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardBaseColor
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasCustomTime
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.DetailActivityScaffold
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsToolbarButton
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsArrowPreference
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTextFieldRow
import java.time.LocalTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

internal fun newManagedCourseArrangement(
    template: CourseEntity,
    config: ScheduleConfigEntity,
    periods: List<PeriodEntity>
): CourseEntity = template.copy(
    id = 0,
    externalKey = null,
    weekday = 1,
    periods = listOf(periods.firstOrNull()?.periodIndex ?: 1),
    weeks = (1..config.totalWeeks.coerceAtLeast(1)).toList(),
    weekParity = WeekParity.ALL,
    customStartTime = null,
    customEndTime = null,
    customPeriodTimes = null,
    // The new arrangement owns a new clock; the template's snapshot/projection describes its old periods.
    originalPeriodTimes = null,
    arrangementProjection = null,
    scheduleId = config.id
)

private data class ManagedArrangementDraft(
    val localKey: Long,
    val course: CourseEntity
)

private data class PendingArrangementDelete(
    val localKey: Long,
    val arrangementNumber: Int,
    val answer: CompletableDeferred<Boolean>,
)

private data class DepartingArrangement(val index: Int, val draft: ManagedArrangementDraft)

@Composable
internal fun CourseManagementDetailPage(
    group: ManagedCourseGroup,
    state: AppState,
    onBack: () -> Unit,
    onSave: (List<CourseEntity>, List<CourseEntity>, (Boolean) -> Unit) -> Unit,
    onExitHandlerChange: (((() -> Unit) -> Unit)?) -> Unit = {}
) {
    val context = LocalContext.current
    val originalGroup = remember(group.key) { group }
    val originalCourses = remember(originalGroup) { originalGroup.courses.map { it.originalArrangement() } }
    var pendingExitAction by remember(group.key) { mutableStateOf<(() -> Unit)?>(null) }
    var saving by remember(group.key) { mutableStateOf(false) }
    var name by remember(group.key) { mutableStateOf(originalGroup.representative.name) }
    var selectedColor by remember(group.key) { mutableStateOf(originalGroup.representative.customColorArgb) }
    var nextLocalKey by remember(group.key) { mutableLongStateOf(-1L) }
    var arrangements by remember(group.key) {
        mutableStateOf(originalCourses.map { ManagedArrangementDraft(it.id, it) })
    }
    var pickerRequest by remember { mutableStateOf<CourseEditorPickerRequest?>(null) }
    var pickerVisible by remember { mutableStateOf(false) }
    var colorPickerVisible by remember { mutableStateOf(false) }
    var showSaveChangesDialog by remember(group.key) { mutableStateOf(false) }
    var validationMessage by remember(group.key) { mutableStateOf<String?>(null) }
    var pendingDelete by remember(group.key) { mutableStateOf<PendingArrangementDelete?>(null) }
    var revealedArrangement by remember(group.key) { mutableStateOf<Long?>(null) }
    var departing by remember(group.key) { mutableStateOf<DepartingArrangement?>(null) }
    val displayedArrangements = remember(arrangements, departing) {
        val outgoing = departing
        if (outgoing == null) arrangements else arrangements.toMutableList().apply {
            add(outgoing.index.coerceAtMost(size), outgoing.draft)
        }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val colorModeEnabled = courseCardAllowsCustomOverrides(state.config)
    val effectivePeriods = remember(state.config, state.periods, state.timetableCatalog) {
        state.effectiveWeekPeriods()
    }

    fun replacementsForSave(): List<CourseEntity> {
        val normalizedName = name.trim()
        return arrangements.map { draft ->
            draft.course.copy(
                name = normalizedName,
                customColorArgb = if (colorModeEnabled) selectedColor else draft.course.customColorArgb
            )
        }
    }

    val remainingOriginals = remember(arrangements, originalCourses) {
        val retainedKeys = arrangements.mapTo(hashSetOf()) { it.localKey }
        originalCourses.filter { it.id in retainedKeys }
    }
    val hasConfirmedDeletion = remainingOriginals.size < originalCourses.size
    val hasOtherChanges = arrangements.isNotEmpty() && (
        name != originalGroup.representative.name ||
            (colorModeEnabled && selectedColor != originalGroup.representative.customColorArgb) ||
            arrangements.map { it.course } != remainingOriginals
        )
    val hasChanges = hasConfirmedDeletion || hasOtherChanges

    fun finishBack() {
        saving = false
        showSaveChangesDialog = false
        val action = pendingExitAction
        pendingExitAction = null
        if (action != null) action() else onBack()
    }
    fun commit(values: List<CourseEntity>) {
        if (saving) return
        val clockError = values.firstNotNullOfOrNull { edited -> manualCourseClockError(edited,
            originalCourses.firstOrNull { it.id == edited.id }, effectivePeriods) }
        if (clockError != null) { validationMessage = clockError; return }
        validationMessage = null
        saving = true
        onSave(originalGroup.courses, values) { success ->
            saving = false
            if (success) finishBack() else {
                pendingExitAction = null
                validationMessage = context.getString(com.xiaomanjun.sleepdownschedule.R.string.course_management_save_failed)
            }
        }
    }

    fun updateArrangement(localKey: Long, transform: (CourseEntity) -> CourseEntity) {
        arrangements = arrangements.map { draft ->
            if (draft.localKey == localKey) draft.copy(course = captureOriginalPeriodTimes(
                transform(draft.course), effectivePeriods, draft.course)) else draft
        }
    }

    fun saveAndReturn() {
        val trimmedName = name.trim()
        if (arrangements.isNotEmpty() && trimmedName.isBlank()) {
            validationMessage = context.getString(com.xiaomanjun.sleepdownschedule.R.string.course_management_name_empty)
            return
        }
        val replacementsToSave = replacementsForSave()
        commit(replacementsToSave)
    }

    fun requestBack() {
        if (saving) return
        when {
            hasOtherChanges -> showSaveChangesDialog = true
            hasConfirmedDeletion -> commit(remainingOriginals)
            else -> finishBack()
        }
    }

    fun discardOtherChanges() {
        if (hasConfirmedDeletion) {
            name = originalGroup.representative.name
            selectedColor = originalGroup.representative.customColorArgb
            arrangements = remainingOriginals.map { ManagedArrangementDraft(it.id, it) }
            showSaveChangesDialog = false
            commit(remainingOriginals)
        } else {
            finishBack()
        }
    }

    suspend fun requestArrangementDeletion(localKey: Long): Boolean {
        if (saving || pendingDelete != null || departing != null) return false
        val index = arrangements.indexOfFirst { it.localKey == localKey }
        if (index == -1) return false
        val pending = PendingArrangementDelete(localKey, index + 1, CompletableDeferred())
        pendingDelete = pending
        return try {
            pending.answer.await()
        } finally {
            if (pendingDelete === pending) pendingDelete = null
        }
    }

    fun confirmArrangementDeletion(pending: PendingArrangementDelete) {
        if (pendingDelete !== pending || pending.answer.isCompleted) return
        val index = arrangements.indexOfFirst { it.localKey == pending.localKey }
        if (index == -1) {
            pending.answer.complete(false)
            return
        }
        departing = DepartingArrangement(index, arrangements[index])
        arrangements = arrangements.filterNot { it.localKey == pending.localKey }
        pending.answer.complete(true)
    }

    fun finishArrangementRemoval(localKey: Long) {
        if (departing?.draft?.localKey == localKey) departing = null
    }

    val latestExitHandler = rememberUpdatedState<(()->Unit)->Unit> { action ->
        if (!saving && !showSaveChangesDialog && pendingDelete == null) {
            pendingExitAction = action
            requestBack()
        }
    }
    DisposableEffect(group.key) {
        onExitHandlerChange { action -> latestExitHandler.value(action) }
        onDispose { onExitHandlerChange(null) }
    }

    BackHandler(enabled = hasChanges || saving) { requestBack() }

    Box(Modifier.fillMaxSize().then(if (saving) Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        } else Modifier)) {
    DetailActivityScaffold(
        title = if (group.isExam) context.getString(R.string.course_management_exam_title, name.ifBlank { originalGroup.representative.name })
            else name.ifBlank { context.getString(R.string.course_management_detail) },
        config = state.config,
        onBack = ::requestBack,
        topBarActions = { topBackdrop ->
            CouiSettingsToolbarButton(
                backdrop = topBackdrop,
                onClick = {
                    revealedArrangement = null
                    val template = arrangements.lastOrNull()?.course ?: group.representative
                    val added = newManagedCourseArrangement(template, state.config, state.periods).copy(
                        name = name.ifBlank { template.name },
                        customColorArgb = selectedColor
                    )
                    arrangements = arrangements + ManagedArrangementDraft(nextLocalKey--, added)
                    scope.launch { listState.animateScrollToItem(arrangements.lastIndex + 1) }
                },
            ) {
                Icon(CouiIcons.Add, context.getString(R.string.course_management_add_arrangement), Modifier.size(24.dp), tint = CouiTheme.colorScheme.onSurface)
            }
        }
    ) { cardBackdrop ->
        // Only the root-hosted pickers sample the completed page.
        val pickerBackdrop = LocalSettingsPopupBackdrop.current ?: cardBackdrop
        SleepDownSecondaryPageList(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentTopPadding = detailContentTopPadding(),
            contentBottomPadding = detailContentBottomPadding(),
        ) {
            item(key = "course-identity") {
                CourseIdentityCard(
                    name = name,
                    onNameChange = { name = it },
                    selectedColor = selectedColor,
                    onOpenColorPicker = {
                        revealedArrangement = null
                        colorPickerVisible = true
                    },
                    backdrop = cardBackdrop,
                    config = state.config
                )
            }
            itemsIndexed(displayedArrangements, key = { _, item -> item.localKey }) { index, draft ->
                val revealed = revealedArrangement == draft.localKey
                var cardHeightPx by remember(draft.localKey) { mutableIntStateOf(0) }
                DisposableEffect(draft.localKey) {
                    onDispose {
                        if (revealedArrangement == draft.localKey) revealedArrangement = null
                        finishArrangementRemoval(draft.localKey)
                    }
                }
                GlassPreferenceSection(
                    context.getString(R.string.course_management_arrangement, index + 1),
                    Modifier.animateItem(fadeInSpec = null, placementSpec = null),
                ) {
                    SwipeDeleteRow(
                        rowKey = draft.localKey,
                        surfaceColor = CouiTheme.colorScheme.container,
                        revealed = revealed,
                        onRevealChange = { open ->
                            if (open) revealedArrangement = draft.localKey
                            else if (revealedArrangement == draft.localKey) revealedArrangement = null
                        },
                        onDelete = { finishArrangementRemoval(draft.localKey) },
                        onDeleteFailed = {
                            departing?.takeIf { it.draft.localKey == draft.localKey }?.let { outgoing ->
                                arrangements = arrangements.toMutableList().apply {
                                    add(outgoing.index.coerceAtMost(size), outgoing.draft)
                                }
                                finishArrangementRemoval(draft.localKey)
                            }
                            validationMessage = context.getString(R.string.course_management_delete_failed)
                        },
                        swipeEnabled = !saving || departing?.draft?.localKey == draft.localKey,
                        cardMotion = SwipeDeleteCardMotion.Slide,
                        actionHeight = with(density) { (cardHeightPx.toDp() / 4f).coerceAtLeast(48.dp) },
                        rowCorners = { SwipeDeleteCorners(24.dp) },
                        confirmDelete = { requestArrangementDeletion(draft.localKey) },
                    ) { slide, blocked, openOrClose ->
                        Box(slide.onSizeChanged { cardHeightPx = it.height }) {
                            CourseArrangementEditorCard(
                                course = draft.course,
                                periods = effectivePeriods,
                                totalWeeks = state.config.totalWeeks.coerceAtLeast(1),
                                config = state.config,
                                catalog = state.timetableCatalog,
                                backdrop = cardBackdrop,
                                enabled = !blocked && !revealed,
                                onCourseChange = { changed -> updateArrangement(draft.localKey) { changed } },
                                onOpenPicker = {
                                    revealedArrangement = null
                                    pickerRequest = it
                                    pickerVisible = true
                                }
                            )
                            if (revealed && !blocked) {
                                Box(Modifier.matchParentSize().clickable(
                                    interactionSource = null,
                                    indication = null,
                                    onClickLabel = context.getString(R.string.course_management_collapse_delete),
                                    onClick = { openOrClose {} },
                                ))
                            }
                        }
                    }
                }
            }
            if (displayedArrangements.isEmpty()) {
                item(key = "empty-arrangements") {
                    CourseManagementSettingsSection(context.getString(R.string.course_management_arrangements), state.config, cardBackdrop) {
                        SettingsInfoRow(context.getString(R.string.course_management_removed_all), context.getString(R.string.course_management_removed_all_summary))
                    }
                }
            }
        }
        pickerRequest?.let { request ->
            CourseEditorPickerOverlay(
                show = pickerVisible,
                request = request,
                backdrop = pickerBackdrop,
                config = state.config,
                onDismiss = { pickerVisible = false },
                onDismissFinished = {
                    if (!pickerVisible) pickerRequest = null
                }
            )
        }
        CourseColorPicker(
            show = colorPickerVisible,
            selectedColorArgb = selectedColor,
            automaticColorArgb = courseCardBaseColor(
                state.config,
                group.representative.copy(customColorArgb = null)
            ).toArgb().toLong() and 0xFFFFFFFFL,
            backdrop = pickerBackdrop,
            config = state.config,
            onDismissRequest = { colorPickerVisible = false },
            onDismissFinished = {},
            onColorSelected = { selectedColor = it }
        )
        if (showSaveChangesDialog) {
            val canSave = arrangements.isEmpty() || name.trim().isNotBlank()
            LiquidAlertDialog(
                title = context.getString(R.string.course_management_save_title),
                message = validationMessage
                    ?: if (hasConfirmedDeletion) context.getString(R.string.course_management_deleted_save)
                    else context.getString(R.string.course_management_changed_save),
                actions = listOf(
                    LiquidAlertAction(
                        label = context.getString(R.string.course_management_continue),
                        style = LiquidAlertActionStyle.Cancel,
                        onClick = {
                            validationMessage = null
                            pendingExitAction = null
                            showSaveChangesDialog = false
                        }
                    ),
                    LiquidAlertAction(
                        label = if (hasConfirmedDeletion) context.getString(R.string.course_management_discard_other) else context.getString(R.string.course_management_dont_save),
                        style = LiquidAlertActionStyle.Destructive,
                        onClick = ::discardOtherChanges
                    ),
                    LiquidAlertAction(
                        label = context.getString(R.string.course_management_save_exit),
                        style = LiquidAlertActionStyle.Primary,
                        dismissOnClick = canSave,
                        onClick = ::saveAndReturn
                    )
                ),
                config = state.config,
                onDismissRequest = {
                    validationMessage = null
                    pendingExitAction = null
                    showSaveChangesDialog = false
                }
            )
        }
        pendingDelete?.let { pending ->
            LiquidAlertDialog(
                title = context.getString(R.string.course_management_delete_arrangement_title),
                message = context.getString(R.string.course_management_delete_arrangement_message, pending.arrangementNumber),
                actions = listOf(
                    LiquidAlertAction(
                        label = context.getString(R.string.action_cancel),
                        style = LiquidAlertActionStyle.Cancel,
                        onClick = { pending.answer.complete(false) }
                    ),
                    LiquidAlertAction(
                        label = context.getString(R.string.settings_detail_delete),
                        style = LiquidAlertActionStyle.Destructive,
                        onClick = { confirmArrangementDeletion(pending) }
                    )
                ),
                config = state.config,
                onDismissRequest = { pending.answer.complete(false) }
            )
        }
        if (!showSaveChangesDialog && !saving) validationMessage?.let { message ->
            LiquidAlertDialog(
                title = context.getString(R.string.course_management_operation_failed),
                message = message,
                actions = listOf(LiquidAlertAction(context.getString(R.string.action_ok), LiquidAlertActionStyle.Primary) {
                    validationMessage = null
                }),
                config = state.config,
                onDismissRequest = { validationMessage = null },
            )
        }
    }
    }
}

@Composable
private fun CourseManagementSettingsSection(
    title: String,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassPreferenceSection(title) {
        SettingsGroup(backdrop, config, content = content)
    }
}

@Composable
private fun CourseIdentityCard(
    name: String,
    onNameChange: (String) -> Unit,
    selectedColor: Long?,
    onOpenColorPicker: () -> Unit,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity
) {
    val context = LocalContext.current
    CourseManagementSettingsSection(context.getString(R.string.course_management_info), config, backdrop) {
        SettingsTextFieldRow(
            title = context.getString(R.string.course_management_name),
            value = name,
            onValueChange = onNameChange,
            placeholder = context.getString(R.string.course_management_name_placeholder)
        )
        if (courseCardAllowsCustomOverrides(config)) {
            SettingsDivider()
            SettingsArrowPreference(
                modifier = Modifier.fillMaxWidth(),
                title = context.getString(R.string.course_management_color),
                endActions = {
                    if (selectedColor == null) {
                        Text(context.getString(R.string.course_management_auto), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Box(Modifier.size(18.dp).background(Color(selectedColor.toInt()), Capsule())
                            .semantics { contentDescription = context.getString(R.string.course_management_custom_color) })
                    }
                },
                onClick = onOpenColorPicker,
            )
        }
    }
}

@Composable
private fun CourseArrangementEditorCard(
    course: CourseEntity,
    periods: List<PeriodEntity>,
    totalWeeks: Int,
    config: ScheduleConfigEntity,
    catalog: com.xiaomanjun.sleepdownschedule.model.TimetableCatalog,
    backdrop: Backdrop?,
    enabled: Boolean,
    onCourseChange: (CourseEntity) -> Unit,
    onOpenPicker: (CourseEditorPickerRequest) -> Unit
) {
    val context = LocalContext.current
    val effective = projectCourseArrangement(captureOriginalPeriodTimes(course, periods), config, periods, catalog)
    val matchingCustomClock = course.hasCustomTime() && course.customPeriodTimes.isNullOrBlank() &&
        !effective.hasCustomTime() && !effective.isHiddenByPeriodAlignment()
    val displayedPeriodIndices = effective.periods.ifEmpty { course.periods }
    val strings = context.resources
    // The swipe container supplies the settings card background and animates the whole grid.
    SettingsGroup(backdrop, config, surfaceColorOverride = Color.Transparent) {
        CourseCardRow(first = {
            CourseEditorCard(CourseField.Weekday, strings.weekdayName(course.weekday), enabled = enabled) {
                onOpenPicker(CourseEditorPickerRequest.Grid(
                    title = context.getString(R.string.course_management_choose_weekday),
                    labels = (1..7).map { strings.weekdayName(it) },
                    selectedIndices = setOf((course.weekday - 1).coerceIn(0, 6)),
                    preferredColumns = 7,
                    singleChoice = true,
                    onConfirm = { selected -> onCourseChange(course.copy(weekday = selected.single() + 1)) },
                ))
            }
        }, second = {
            val time = if (effective.hasCustomTime()) courseTimeLabel(effective, periods)
                else strings.periodsLabel(displayedPeriodIndices)
            CourseEditorCard(CourseField.Period, time, enabled = enabled) {
                onOpenPicker(arrangementPeriodPicker(context, course, periods, matchingCustomClock,
                    effective.periods, onCourseChange))
            }
        })
        CourseCardRow(dividerAbove = true, first = {
            CourseEditorCard(CourseField.Weeks, strings.weeksLabel(course.weeks), enabled = enabled) {
                onOpenPicker(arrangementWeeksPicker(context, course, totalWeeks, onCourseChange))
            }
        }, second = {
            CourseTextCard(CourseField.Location, course.location.orEmpty(), onOpenPicker, enabled) {
                onCourseChange(course.copy(location = it.ifBlank { null }))
            }
        })
        CourseCardRow(dividerAbove = true, first = {
            CourseTextCard(CourseField.Teacher, course.teacher.orEmpty(), onOpenPicker, enabled) {
                onCourseChange(course.copy(teacher = it.ifBlank { null }))
            }
        }, second = {
            CourseTextCard(CourseField.Note, course.note.orEmpty(), onOpenPicker, enabled) {
                onCourseChange(course.copy(note = it.ifBlank { null }))
            }
        })
    }
}

private fun arrangementPeriodPicker(
    context: android.content.Context,
    course: CourseEntity,
    periods: List<PeriodEntity>,
    matchingCustomClock: Boolean,
    effectivePeriods: List<Int>,
    onCourseChange: (CourseEntity) -> Unit,
): CourseEditorPickerRequest.Period {
    val values = periods.map(PeriodEntity::periodIndex).distinct().sorted().ifEmpty { listOf(1) }
    val displayedPeriods = if (matchingCustomClock) effectivePeriods else course.periods
    val startIndex = values.indexOf(displayedPeriods.minOrNull()).coerceAtLeast(0)
    val endIndex = values.indexOf(displayedPeriods.maxOrNull()).coerceAtLeast(startIndex)
    return CourseEditorPickerRequest.Period(
        title = context.getString(R.string.course_management_choose_periods),
        labels = values.map { context.getString(R.string.course_period_item, it) },
        startIndex = startIndex,
        endIndex = endIndex,
        endIndexUpperBound = values.lastIndex,
        customStartTime = course.customStartTime,
        customEndTime = course.customEndTime,
        regularStartTime = periods.firstOrNull { it.periodIndex == values[startIndex] }?.startTime,
        regularEndTime = periods.firstOrNull { it.periodIndex == values[endIndex] }?.endTime,
        periodIndices = course.periods.distinct().sorted(),
        availablePeriodIndices = values,
        customPeriodTimes = course.customPeriodTimes,
        customTimeMatchesPeriods = matchingCustomClock,
        minimumStartTime = courseClockOrigin(periods),
        onConfirmPeriods = { start, end ->
            onCourseChange(
                course.copy(
                    periods = values.subList(start, end + 1),
                    originalPeriodTimes = null,
                    customStartTime = null,
                    customEndTime = null,
                    customPeriodTimes = null
                )
            )
        },
        onConfirmLessonTimes = { times ->
            onCourseChange(course.copy(
                periods = times.map { it.index },
                originalPeriodTimes = null,
                customStartTime = times.first().start.toString(),
                customEndTime = times.last().end.toString(),
                customPeriodTimes = encodeCoursePeriodTimes(times)
            ))
        },
        onConfirmCustomTime = { startText, endText ->
            val start = LocalTime.parse(startText)
            val end = LocalTime.parse(endText)
            val anchors = courseAnchorPeriodsForTimeRange(start, end, periods).ifEmpty { course.periods }
            onCourseChange(
                course.copy(
                    periods = anchors,
                    originalPeriodTimes = null,
                    customStartTime = startText,
                    customEndTime = endText,
                    customPeriodTimes = null
                )
            )
        }
    )
}

private fun arrangementWeeksPicker(
    context: android.content.Context,
    course: CourseEntity,
    totalWeeks: Int,
    onCourseChange: (CourseEntity) -> Unit,
): CourseEditorPickerRequest.Grid {
    val values = ((1..totalWeeks).toList() + course.weeks).distinct().sorted()
    val current = course.weeks.toSet()
    val presets = listOf(
        context.getString(R.string.course_every) to CourseWeekSelectionMode.EVERY,
        context.getString(R.string.course_odd) to CourseWeekSelectionMode.ODD,
        context.getString(R.string.course_even) to CourseWeekSelectionMode.EVEN,
    ).mapNotNull { (label, mode) ->
        val weeks = weeksForCourseWeekSelectionMode(mode, current, totalWeeks)
        val indices = values.indices.filterTo(linkedSetOf()) { values[it] in weeks }
        indices.takeIf { it.isNotEmpty() }?.let { CourseEditorPickerRequest.GridPreset(label, it) }
    }
    return CourseEditorPickerRequest.Grid(
        title = context.getString(R.string.course_management_choose_weeks),
        labels = values.map(Int::toString),
        selectedIndices = values.indices.filterTo(linkedSetOf()) { values[it] in current },
        preferredColumns = 6,
        presets = presets,
        requireSelection = true,
        onConfirm = { indices ->
            val weeks = indices.sorted().map { values[it] }
            if (weeks.toSet() != current) {
                onCourseChange(course.copy(
                    weeks = weeks,
                    weekParity = inferCourseWeekSelectionMode(weeks).toWeekParity(),
                ))
            }
        },
    )
}
