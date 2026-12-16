package com.xiaomanjun.sleepdownschedule.feature.course.management

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.theme.CouiTheme
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.WeekParity
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SwipeDeleteCardMotion
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SwipeDeleteCorners
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SwipeDeleteRow
import com.xiaomanjun.sleepdownschedule.courseAnchorPeriodsForTimeRange
import com.xiaomanjun.sleepdownschedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.domain.schedule.captureOriginalPeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveWeekPeriods
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.isHiddenByPeriodAlignment
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.domain.schedule.projectCourseArrangement
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseColorPicker
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorPickerOverlay
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorPickerRequest
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseWeekSelectionMode
import com.xiaomanjun.sleepdownschedule.feature.course.editor.compactWeekSelectionLabel
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseClockOrigin
import com.xiaomanjun.sleepdownschedule.feature.course.editor.inferCourseWeekSelectionMode
import com.xiaomanjun.sleepdownschedule.feature.course.editor.manualCourseClockError
import com.xiaomanjun.sleepdownschedule.feature.course.editor.toWeekParity
import com.xiaomanjun.sleepdownschedule.feature.course.editor.weeksForCourseWeekSelectionMode
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardAllowsCustomOverrides
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardBaseColor
import com.xiaomanjun.sleepdownschedule.hasCustomTime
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
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsPickerValueRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTextFieldRow
import com.xiaomanjun.sleepdownschedule.weekdayLabel
import java.time.LocalTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

internal fun newManagedCourseArrangement(
    template: CourseEntity,
    config: ScheduleConfigEntity,
    periods: List<PeriodEntity>
): CourseEntity = template.copy(
    id = 0,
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
                validationMessage = "保存失败，请重试"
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
            validationMessage = "课程名称不能为空"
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
        title = name.ifBlank { "课程详情" },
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
                Icon(CouiIcons.Add, "添加安排", Modifier.size(24.dp), tint = CouiTheme.colorScheme.onSurface)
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
                    "上课安排 ${index + 1}",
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
                            validationMessage = "无法删除安排，请重试"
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
                                    onClickLabel = "收起删除操作",
                                    onClick = { openOrClose {} },
                                ))
                            }
                        }
                    }
                }
            }
            if (displayedArrangements.isEmpty()) {
                item(key = "empty-arrangements") {
                    CourseManagementSettingsSection("上课安排", state.config, cardBackdrop) {
                        SettingsInfoRow("已移除全部安排", "返回时会删除这门课程。")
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
                renderInRootScaffold = true,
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
            renderInRootScaffold = true,
            onDismissRequest = { colorPickerVisible = false },
            onDismissFinished = {},
            onColorSelected = { selectedColor = it }
        )
        if (showSaveChangesDialog) {
            val canSave = arrangements.isEmpty() || name.trim().isNotBlank()
            LiquidAlertDialog(
                title = "保存修改？",
                message = validationMessage
                    ?: if (hasConfirmedDeletion) "已删除的课程将会移除，是否同时保存其余修改？"
                    else "课程安排已修改，是否保存后退出？",
                actions = listOf(
                    LiquidAlertAction(
                        label = "继续编辑",
                        style = LiquidAlertActionStyle.Cancel,
                        onClick = {
                            validationMessage = null
                            pendingExitAction = null
                            showSaveChangesDialog = false
                        }
                    ),
                    LiquidAlertAction(
                        label = if (hasConfirmedDeletion) "放弃其他修改" else "不保存",
                        style = LiquidAlertActionStyle.Destructive,
                        onClick = ::discardOtherChanges
                    ),
                    LiquidAlertAction(
                        label = "保存并退出",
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
                title = "删除上课安排？",
                message = "确定删除第 ${pending.arrangementNumber} 个上课安排吗？",
                actions = listOf(
                    LiquidAlertAction(
                        label = "取消",
                        style = LiquidAlertActionStyle.Cancel,
                        onClick = { pending.answer.complete(false) }
                    ),
                    LiquidAlertAction(
                        label = "删除",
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
                title = "课程操作未完成",
                message = message,
                actions = listOf(LiquidAlertAction("知道了", LiquidAlertActionStyle.Primary) {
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
    CourseManagementSettingsSection("课程信息", config, backdrop) {
        SettingsTextFieldRow(
            title = "课程名称",
            value = name,
            onValueChange = onNameChange,
            placeholder = "输入课程名称"
        )
        if (courseCardAllowsCustomOverrides(config)) {
            SettingsDivider()
            SettingsArrowPreference(
                modifier = Modifier.fillMaxWidth(),
                title = "课程颜色",
                endActions = {
                    if (selectedColor == null) {
                        Text("自动", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Box(Modifier.size(18.dp).background(Color(selectedColor.toInt()), Capsule())
                            .semantics { contentDescription = "自定义颜色" })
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
    val effective = projectCourseArrangement(captureOriginalPeriodTimes(course, periods), config, periods, catalog)
    val matchingCustomClock = course.hasCustomTime() && course.customPeriodTimes.isNullOrBlank() &&
        !effective.hasCustomTime() && !effective.isHiddenByPeriodAlignment()
    val displayedPeriodIndices = effective.periods.ifEmpty { course.periods }
    SettingsGroup(backdrop, config, surfaceColorOverride = Color.Transparent) {
        SettingsPickerValueRow(
            title = "上课星期",
            value = "周${weekdayLabel(course.weekday)}",
            enabled = enabled,
            onClick = {
                onOpenPicker(
                    CourseEditorPickerRequest.Grid(
                        title = "选择上课星期",
                        labels = (1..7).map { "周${weekdayLabel(it)}" },
                        selectedIndices = buildSet { add((course.weekday - 1).coerceIn(0, 6)) },
                        preferredColumns = 7,
                        onConfirm = { set ->
                            set.minOrNull()?.let { selected ->
                                onCourseChange(course.copy(weekday = selected + 1))
                            }
                        }
                    )
                )
            }
        )
        SettingsDivider()
        SettingsPickerValueRow(
            title = "上课节次",
            value = if (effective.hasCustomTime()) courseTimeLabel(effective, periods)
            else "第${displayedPeriodIndices.minOrNull() ?: 1}-${displayedPeriodIndices.maxOrNull() ?: 1}节",
            enabled = enabled,
            valueBelowTitle = effective.hasCustomTime(),
            onClick = {
                val values = periods.map(PeriodEntity::periodIndex).distinct().sorted().ifEmpty { listOf(1) }
                val displayedPeriods = if (matchingCustomClock) effective.periods else course.periods
                val startIndex = values.indexOf(displayedPeriods.minOrNull()).coerceAtLeast(0)
                val endIndex = values.indexOf(displayedPeriods.maxOrNull()).coerceAtLeast(startIndex)
                onOpenPicker(
                    CourseEditorPickerRequest.Period(
                        title = "选择节次",
                        labels = values.map { "第${it}节" },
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
                )
            }
        )
        SettingsDivider()
        SettingsPickerValueRow(
            title = "上课周次",
            value = compactWeekSelectionLabel(course.weeks),
            enabled = enabled,
            onClick = { onOpenPicker(arrangementWeeksPicker(course, totalWeeks, onCourseChange)) },
        )
        SettingsDivider()
        SettingsTextFieldRow(
            title = "地点",
            value = course.location.orEmpty(),
            onValueChange = { onCourseChange(course.copy(location = it.ifBlank { null })) },
            enabled = enabled,
            placeholder = "未填写"
        )
        SettingsDivider()
        SettingsTextFieldRow(
            title = "教师",
            value = course.teacher.orEmpty(),
            onValueChange = { onCourseChange(course.copy(teacher = it.ifBlank { null })) },
            enabled = enabled,
            placeholder = "未填写"
        )
        SettingsDivider()
        SettingsTextFieldRow(
            title = "备注",
            value = course.note.orEmpty(),
            onValueChange = { onCourseChange(course.copy(note = it.ifBlank { null })) },
            enabled = enabled,
            placeholder = "未填写"
        )
    }
}

private fun arrangementWeeksPicker(
    course: CourseEntity,
    totalWeeks: Int,
    onCourseChange: (CourseEntity) -> Unit,
): CourseEditorPickerRequest.Grid {
    val values = ((1..totalWeeks).toList() + course.weeks).distinct().sorted()
    val current = course.weeks.toSet()
    val presets = listOf(
        "全部" to CourseWeekSelectionMode.EVERY,
        "单周" to CourseWeekSelectionMode.ODD,
        "双周" to CourseWeekSelectionMode.EVEN,
    ).mapNotNull { (label, mode) ->
        val weeks = weeksForCourseWeekSelectionMode(mode, current, totalWeeks)
        val indices = values.indices.filterTo(linkedSetOf()) { values[it] in weeks }
        indices.takeIf { it.isNotEmpty() }?.let { CourseEditorPickerRequest.GridPreset(label, it) }
    }
    return CourseEditorPickerRequest.Grid(
        title = "选择上课周次",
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
