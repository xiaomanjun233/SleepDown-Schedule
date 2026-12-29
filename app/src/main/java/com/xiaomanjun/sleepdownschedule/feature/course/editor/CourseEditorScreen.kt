package com.xiaomanjun.sleepdownschedule.feature.course.editor

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.core.locale.daysLabel
import com.xiaomanjun.sleepdownschedule.core.locale.periodsLabel
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalTimeSegments
import com.xiaomanjun.sleepdownschedule.domain.schedule.withCustomTimetableTimes
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardAllowsCustomOverrides
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardBaseColor
import kotlinx.coroutines.flow.map

@Composable
fun NormalizedCourseEditorScreen(
    state: AppState,
    initialCourse: CourseEntity?,
    onCancel: () -> Unit,
    onSave: (CourseEntity) -> Unit,
    onSaveCourses: ((List<CourseEntity>) -> Unit)? = null,
    onDelete: (CourseEntity) -> Unit,
    backdrop: Backdrop?,
    copyDraft: CourseEntity? = null,
    contextMessage: String? = null,
    pageSync: CourseEditorPageSync? = null,
    onDismissHandlerChange: (((() -> Unit)?) -> Unit)? = null
) {
    val formData = rememberCourseEditorFormData(state)
    NormalizedCourseEditorScreen(
        formData = formData,
        initialCourse = initialCourse,
        onCancel = onCancel,
        onSave = onSave,
        onSaveCourses = onSaveCourses,
        onDelete = onDelete,
        backdrop = backdrop,
        copyDraft = copyDraft,
        contextMessage = contextMessage,
        pageSync = pageSync,
        onDismissHandlerChange = onDismissHandlerChange
    )
}

@OptIn(ExperimentalFoundationApi::class)
data class CourseEditorPagerPresentation(
    val pagerState: PagerState,
    val pageCount: Int,
    val visible: Boolean
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NormalizedCourseEditorScreen(
    formData: CourseEditorFormData,
    initialCourse: CourseEntity?,
    onCancel: () -> Unit,
    onSave: (CourseEntity) -> Unit,
    onSaveCourses: ((List<CourseEntity>) -> Unit)? = null,
    onDelete: (CourseEntity) -> Unit,
    backdrop: Backdrop?,
    onSaveWithOriginal: ((CourseEntity, CourseEntity) -> Unit)? = null,
    onSaveGroup: ((List<CourseEntity>, List<CourseEntity>) -> Unit)? = null,
    onDeleteGroup: ((List<CourseEntity>) -> Unit)? = null,
    renderPagerIndicator: Boolean = true,
    onPagerPresentationChange: ((CourseEditorPagerPresentation) -> Unit)? = null,
    rowEntrance: (Int) -> Float = { _ -> 1f },
    copyDraft: CourseEntity? = null,
    newCourseDraft: CourseEntity? = null,
    contextMessage: String? = null,
    pageSync: CourseEditorPageSync? = null,
    onDismissHandlerChange: (((() -> Unit)?) -> Unit)? = null
) {
    val strings = LocalContext.current.resources
    val config = formData.config
    val editorGroups = remember(initialCourse, formData.courses) {
        buildCourseEditorGroups(initialCourse?.originalArrangement(), formData.courses.map { it.originalArrangement() })
    }
    val periodValues = remember(formData.periods, editorGroups) {
        (formData.periods.map { it.periodIndex } + editorGroups.flatMap { group -> group.courses.flatMap(CourseEntity::periods) })
            .distinct()
            .sorted()
    }
    val initialPage = remember(initialCourse, editorGroups) {
        editorGroups.indexOfFirst { group -> group.courses.any { it.id == initialCourse?.id } }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPage) { editorGroups.size }
    val initialDraftsByKey = remember(editorGroups, periodValues, config.totalWeeks, copyDraft, newCourseDraft, formData.timetableCatalog) {
        editorGroups.associate { group ->
            val groupKey = group.representative?.id ?: Long.MIN_VALUE
            groupKey to if (newCourseDraft != null && initialCourse == null) {
                courseEditorDraft(listOf(newCourseDraft), periodValues, config.totalWeeks.coerceAtLeast(1))
            } else if (copyDraft != null && initialCourse == null) {
                // A copy is a new draft, never a member of the source course's edit group.
                // Keep its content and selected weeks, but require a fresh time selection.
                courseEditorCopyDraft(copyDraft, periodValues, config.totalWeeks.coerceAtLeast(1))
            } else courseEditorDraft(group.courses.map { source ->
                val reference = formData.timetableCatalog.times.filter { it.schemeId == source.independentPeriodSchemeId }
                    .map { PeriodEntity(it.periodIndex, it.startTime, it.endTime, alias = it.alias) }
                if (source.independentPeriodSchemeId == null) source
                else runCatching { source.withCustomTimetableTimes(reference) }.getOrElse { source }
            }, periodValues, config.totalWeeks.coerceAtLeast(1))
        }
    }
    val liveOriginalsByKey = remember(editorGroups) {
        editorGroups.associate { group -> (group.representative?.id ?: Long.MIN_VALUE) to group.courses }
    }
    var baselineByKey by remember(initialCourse?.id, copyDraft != null, newCourseDraft != null) {
        mutableStateOf(initialDraftsByKey)
    }
    var draftsByKey by remember(initialCourse?.id, copyDraft != null, newCourseDraft != null) {
        mutableStateOf(initialDraftsByKey)
    }
    var editingOriginalsByKey by remember(initialCourse?.id, copyDraft != null, newCourseDraft != null) {
        mutableStateOf(liveOriginalsByKey)
    }
    var conflictedKeys by remember(initialCourse?.id, copyDraft != null, newCourseDraft != null) {
        mutableStateOf<Set<Long>>(emptySet())
    }
    var pendingCleanKeys by remember(initialCourse?.id, copyDraft != null, newCourseDraft != null) {
        mutableStateOf<Set<Long>>(emptySet())
    }
    LaunchedEffect(initialDraftsByKey, liveOriginalsByKey) {
        val mergeResult = mergeCourseEditorDraftsWithConflicts(
            previousBaseline = baselineByKey,
            previousDrafts = draftsByKey,
            incoming = initialDraftsByKey,
            forceCleanKeys = pendingCleanKeys,
        )
        val nextBaseline = LinkedHashMap<Long, CourseEditorDraft>()
        val nextOriginals = LinkedHashMap<Long, List<CourseEntity>>()
        initialDraftsByKey.forEach { (key, fresh) ->
            val conflicted = key in mergeResult.conflictedKeys
            if (conflicted) {
                // Keep the original baseline and start-of-edit originals pinned until the conflict is resolved.
                nextBaseline[key] = baselineByKey[key] ?: fresh
                nextOriginals[key] = editingOriginalsByKey[key] ?: liveOriginalsByKey[key].orEmpty()
            } else {
                nextBaseline[key] = fresh
                nextOriginals[key] = liveOriginalsByKey[key].orEmpty()
            }
        }
        baselineByKey = nextBaseline
        draftsByKey = mergeResult.drafts
        editingOriginalsByKey = nextOriginals
        conflictedKeys = (conflictedKeys - pendingCleanKeys) + mergeResult.conflictedKeys
        pendingCleanKeys = emptySet()
    }
    val savedNonce = pageSync?.lastSavedPageNonce ?: 0
    LaunchedEffect(savedNonce) {
        if (savedNonce == 0) return@LaunchedEffect
        val savedIds = pageSync?.lastSavedCourseIds.orEmpty()
        if (savedIds.isEmpty()) return@LaunchedEffect
        val savedKeys = editorGroups.mapNotNull { group ->
            val key = group.representative?.id ?: Long.MIN_VALUE
            key.takeIf { group.courses.any { course -> course.id in savedIds } }
        }.toSet()
        if (savedKeys.isNotEmpty()) {
            val nextDrafts = draftsByKey.toMutableMap()
            val nextBaseline = baselineByKey.toMutableMap()
            savedKeys.forEach { key ->
                val fresh = initialDraftsByKey[key]
                if (fresh != null) {
                    nextDrafts[key] = fresh
                    nextBaseline[key] = fresh
                }
            }
            draftsByKey = nextDrafts
            baselineByKey = nextBaseline
            editingOriginalsByKey = editingOriginalsByKey + savedKeys.mapNotNull { key ->
                liveOriginalsByKey[key]?.let { key to it }
            }
            conflictedKeys = conflictedKeys - savedKeys
            pendingCleanKeys = pendingCleanKeys + savedKeys
        }
    }
    val dirtyGroupCourseIds = remember(editorGroups, draftsByKey, baselineByKey, pendingCleanKeys) {
        editorGroups.mapNotNull { group ->
            val key = group.representative?.id ?: Long.MIN_VALUE
            if (key in pendingCleanKeys) return@mapNotNull null
            val current = draftsByKey[key] ?: return@mapNotNull null
            val baseline = baselineByKey[key]
            if (current != baseline) key to group.courses.mapTo(mutableSetOf()) { it.id } else null
        }.toMap()
    }
    SideEffect {
        pageSync?.dirtyGroupCourseIds = dirtyGroupCourseIds
    }
    DisposableEffect(pageSync) {
        onDispose { pageSync?.reset() }
    }
    var showExitConfirm by remember(initialCourse?.id, copyDraft != null, newCourseDraft != null) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pickerRequest by remember { mutableStateOf<CourseEditorPickerRequest?>(null) }
    var pickerVisible by remember { mutableStateOf(false) }
    var colorPickerPage by remember { mutableStateOf<Int?>(null) }
    var colorPickerVisible by remember { mutableStateOf(false) }
    val currentPage = pagerState.currentPage.coerceIn(editorGroups.indices)
    val pagerIndicatorVisible = editorGroups.size > 1 && pickerRequest == null && colorPickerPage == null

    fun pageKey(page: Int): Long = editorGroups[page].representative?.id ?: Long.MIN_VALUE

    fun draftForPage(page: Int): CourseEditorDraft {
        val key = pageKey(page)
        return draftsByKey[key] ?: initialDraftsByKey.getValue(key)
    }

    fun updateDraftForPage(page: Int, next: CourseEditorDraft) {
        val key = pageKey(page)
        draftsByKey = draftsByKey + (key to next)
        if (key in pendingCleanKeys) pendingCleanKeys = pendingCleanKeys - key
    }

    fun savePage(page: Int) {
        val group = editorGroups[page]
        val key = pageKey(page)
        val originals = editingOriginalsByKey[key]?.takeIf { it.isNotEmpty() } ?: group.courses
        val course = originals.firstOrNull() ?: group.representative
        val currentDraft = draftForPage(page)
        if (key in conflictedKeys) {
            error = strings.getString(R.string.course_concurrent_conflict)
            return
        }
        val edited = currentDraft.toCourses(
            originals = originals,
            periodValues = periodValues,
            allowCustomColorOverride = courseCardAllowsCustomOverrides(config)
        )
        val clockError = if (currentDraft.timingSelectionEdited || originals.isEmpty())
            customCourseStartError(currentDraft.customStartTime, currentDraft.customPeriodTimes, courseClockOrigin(formData.periods)) else null
        when {
            clockError != null -> error = clockError
            currentDraft.name.isBlank() -> error = strings.getString(
                when (currentDraft.itemType) {
                    CourseItemType.TODO -> R.string.course_todo_empty
                    CourseItemType.EXAM -> R.string.course_exam_empty
                    CourseItemType.COURSE -> R.string.course_name_empty
                }
            )
            currentDraft.weekdays.isEmpty() -> error = strings.getString(R.string.course_choose_weekday)
            currentDraft.weeks.isEmpty() -> error = strings.getString(R.string.course_choose_week)
            currentDraft.independentPeriodSchemeId != null -> error = strings.getString(R.string.course_old_scheme)
            currentDraft.itemType == CourseItemType.COURSE && !isValidCourseCredit(currentDraft.credit) ->
                error = strings.getString(R.string.course_credit_invalid)
            edited.firstOrNull()?.periods.isNullOrEmpty() && currentDraft.customStartTime == null -> error = strings.getString(R.string.course_time_missing)
            originals.isNotEmpty() && onSaveGroup != null -> onSaveGroup(originals, edited)
            course != null && edited.size == 1 && onSaveWithOriginal != null -> onSaveWithOriginal(course, edited.single())
            onSaveCourses != null -> onSaveCourses(edited)
            edited.size == 1 -> onSave(edited.single())
            else -> edited.forEach(onSave)
        }
    }

    fun requestCancel() {
        when {
            pickerRequest != null -> pickerVisible = false
            colorPickerPage != null -> colorPickerVisible = false
            dirtyGroupCourseIds.isNotEmpty() -> showExitConfirm = true
            else -> onCancel()
        }
    }
    val latestRequestCancel by rememberUpdatedState<() -> Unit>({ requestCancel() })
    DisposableEffect(onDismissHandlerChange) {
        onDismissHandlerChange?.invoke { latestRequestCancel() }
        onDispose { onDismissHandlerChange?.invoke(null) }
    }
    BackHandler(enabled = pickerRequest == null && colorPickerPage == null) { requestCancel() }

    SideEffect {
        onPagerPresentationChange?.invoke(
            CourseEditorPagerPresentation(
                pagerState = pagerState,
                pageCount = editorGroups.size,
                visible = pagerIndicatorVisible
            )
        )
    }

    LaunchedEffect(currentPage) { error = null }

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 0,
            pageSpacing = 10.dp,
            userScrollEnabled = pickerRequest == null && colorPickerPage == null,
            key = { page -> editorGroups[page].representative?.id ?: Long.MIN_VALUE }
        ) { page ->
            val group = editorGroups[page]
            val course = group.representative
            val draft = draftForPage(page)
            val visibleCourse = formData.courses.firstOrNull { it.id == course?.id }
                ?: initialCourse?.takeIf { it.id == course?.id }
            val hidden = visibleCourse?.arrangementProjection?.hiddenPeriods.orEmpty()
            val originalTimes = course?.originalTimeSegments().orEmpty().joinToString("；") { "${it.start}–${it.end}" }
            val pageContext = listOfNotNull(contextMessage?.takeIf { group.courses.any { it.id == initialCourse?.id } },
                if (hidden.isNotEmpty()) buildString {
                            append(strings.getString(R.string.course_original_periods,
                                course?.periods?.joinToString(strings.getString(R.string.list_separator))))
                    if (originalTimes.isNotBlank()) append(" · $originalTimes")
                            appendLine()
                            append(strings.getString(R.string.course_hidden_periods,
                                hidden.joinToString(strings.getString(R.string.list_separator))))
                } else null)
                .takeIf { it.isNotEmpty() }?.joinToString("\n")
            CourseEditorFormPage(
                course = course,
                title = when {
                    copyDraft != null -> strings.getString(R.string.course_copy)
                    course == null && draft.itemType == CourseItemType.EXAM -> strings.getString(R.string.course_add_exam)
                    course == null && draft.itemType == CourseItemType.TODO -> strings.getString(R.string.course_add_todo)
                    course == null -> strings.getString(R.string.course_add)
                    draft.itemType == CourseItemType.TODO -> strings.getString(R.string.course_edit_todo)
                    draft.itemType == CourseItemType.EXAM -> strings.getString(R.string.course_exam_info)
                    pageContext != null -> strings.getString(R.string.course_original)
                    else -> strings.getString(R.string.course_edit)
                },
                groupedCourses = group.courses,
                contextMessage = pageContext,
                draft = draft,
                onDraftChange = { updateDraftForPage(page, it); error = null },
                periodValues = periodValues,
                periods = formData.periods,
                totalWeeks = config.totalWeeks.coerceAtLeast(1),
                config = config,
                backdrop = backdrop,
                error = error.takeIf { page == currentPage },
                onCancel = { requestCancel() },
                onSave = { savePage(page) },
                onDelete = course?.let {
                    {
                        if (onDeleteGroup != null) onDeleteGroup(group.courses) else onDelete(it)
                    }
                },
                onOpenPicker = {
                    pickerRequest = it
                    pickerVisible = true
                },
                onOpenColorPicker = {
                    colorPickerPage = page
                    colorPickerVisible = true
                },
                pageCount = editorGroups.size,
                allowTypeSwitch = course == null && copyDraft == null,
                rowEntrance = rowEntrance
            )
        }
        if (renderPagerIndicator && pagerIndicatorVisible) {
            ProjectPagerIndicator(
                pagerState = pagerState,
                pageCount = editorGroups.size,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(20f)
                    .padding(bottom = 10.dp),
                backdrop = backdrop
            )
        }
        pickerRequest?.let { request ->
            CourseEditorPickerOverlay(
                show = pickerVisible,
                request = request,
                backdrop = backdrop,
                config = config,
                onDismiss = { pickerVisible = false },
                onDismissFinished = {
                    if (!pickerVisible) pickerRequest = null
                }
            )
        }
        colorPickerPage?.let { page ->
            val pageDraft = draftForPage(page)
            val colorTitleRes = when (pageDraft.itemType) {
                CourseItemType.TODO -> R.string.course_todo_color
                CourseItemType.EXAM -> R.string.course_exam_color
                CourseItemType.COURSE -> R.string.course_color
            }
            val paletteLabelRes = if (pageDraft.itemType == CourseItemType.COURSE) {
                R.string.course_palette
            } else {
                R.string.course_palette_generic
            }
            CourseColorPicker(
                show = colorPickerVisible,
                selectedColorArgb = pageDraft.customColorArgb,
                automaticColorArgb = courseCardBaseColor(
                    config,
                    editorGroups[page].representative?.copy(customColorArgb = null)
                ).toArgb().toLong() and 0xFFFFFFFFL,
                backdrop = backdrop,
                config = config,
                titleRes = colorTitleRes,
                paletteLabelRes = paletteLabelRes,
                onDismissRequest = { colorPickerVisible = false },
                onDismissFinished = {
                    if (!colorPickerVisible) colorPickerPage = null
                },
                onColorSelected = { color ->
                    updateDraftForPage(page, draftForPage(page).copy(customColorArgb = color))
                    error = null
                }
            )
        }
    }
    if (showExitConfirm) {
        val currentKey = pageKey(currentPage)
        val currentItemType = draftForPage(currentPage).itemType
        val saveQuestionRes = when (currentItemType) {
            CourseItemType.TODO -> R.string.course_save_todo_question
            CourseItemType.EXAM -> R.string.course_save_exam_question
            CourseItemType.COURSE -> R.string.course_save_question
        }
        val unsavedMessageRes = when (currentItemType) {
            CourseItemType.TODO -> R.string.course_todo_unsaved
            CourseItemType.EXAM -> R.string.course_exam_unsaved
            CourseItemType.COURSE -> R.string.course_unsaved
        }
        val otherDirtyLabels = editorGroups.mapIndexedNotNull { index, group ->
            val key = group.representative?.id ?: Long.MIN_VALUE
            if (key == currentKey || key !in dirtyGroupCourseIds) return@mapIndexedNotNull null
            val rep = group.representative
            if (rep == null) strings.getString(R.string.course_page_index, index + 1)
            else "${strings.daysLabel(group.courses.map(CourseEntity::weekday))} ${strings.periodsLabel(rep.periods)}".trim()
                .ifBlank { strings.getString(R.string.course_page_index, index + 1) }
        }
        LiquidAlertDialog(
            title = strings.getString(saveQuestionRes),
            message = if (otherDirtyLabels.isNotEmpty()) {
                strings.getString(
                    R.string.course_other_changes,
                    otherDirtyLabels.joinToString(strings.getString(R.string.list_separator))
                )
            } else strings.getString(unsavedMessageRes),
            actions = listOf(
                LiquidAlertAction(strings.getString(R.string.course_save_current), LiquidAlertActionStyle.Primary) {
                    showExitConfirm = false
                    savePage(currentPage)
                },
                LiquidAlertAction(strings.getString(R.string.course_discard), LiquidAlertActionStyle.Destructive) {
                    showExitConfirm = false
                    onCancel()
                },
                LiquidAlertAction(strings.getString(R.string.course_keep_editing), LiquidAlertActionStyle.Cancel) { showExitConfirm = false }
            ),
            config = config,
            onDismissRequest = { showExitConfirm = false }
        )
    }
}

internal data class CourseEditorDraftMergeResult(
    val drafts: Map<Long, CourseEditorDraft>,
    val conflictedKeys: Set<Long>,
)

/**
 * Field-level 3-way merge for concurrent course updates while the editor is open:
 * - Unedited fields adopt the latest external value so saving never reverts concurrent edits.
 * - Edited fields keep the user's change when untouched externally.
 * - Fields changed both locally and externally to different values keep the user's draft and
 *   flag the key as conflicted so the original baseline stays pinned for review.
 */
internal fun mergeCourseEditorDraftsWithConflicts(
    previousBaseline: Map<Long, CourseEditorDraft>,
    previousDrafts: Map<Long, CourseEditorDraft>,
    incoming: Map<Long, CourseEditorDraft>,
    forceCleanKeys: Set<Long> = emptySet(),
): CourseEditorDraftMergeResult {
    val conflicted = LinkedHashSet<Long>()
    val drafts = incoming.mapValues { (key, fresh) ->
        if (key in forceCleanKeys) return@mapValues fresh
        val oldBase = previousBaseline[key] ?: return@mapValues fresh
        val oldDraft = previousDrafts[key] ?: return@mapValues fresh
        if (oldDraft == oldBase) return@mapValues fresh
        if (fresh == oldBase) return@mapValues oldDraft

        var hasConflict = false
        fun <T> mergeField(base: T, local: T, remote: T): T = when {
            local == base -> remote
            remote == base -> local
            local == remote -> local
            else -> {
                hasConflict = true
                local
            }
        }
        val merged = oldDraft.copy(
            name = mergeField(oldBase.name, oldDraft.name, fresh.name),
            teacher = mergeField(oldBase.teacher, oldDraft.teacher, fresh.teacher),
            location = mergeField(oldBase.location, oldDraft.location, fresh.location),
            weekdays = mergeField(oldBase.weekdays, oldDraft.weekdays, fresh.weekdays),
            periodStart = mergeField(oldBase.periodStart, oldDraft.periodStart, fresh.periodStart),
            periodEnd = mergeField(oldBase.periodEnd, oldDraft.periodEnd, fresh.periodEnd),
            customStartTime = mergeField(oldBase.customStartTime, oldDraft.customStartTime, fresh.customStartTime),
            customEndTime = mergeField(oldBase.customEndTime, oldDraft.customEndTime, fresh.customEndTime),
            customPeriodTimes = mergeField(oldBase.customPeriodTimes, oldDraft.customPeriodTimes, fresh.customPeriodTimes),
            customColorArgb = mergeField(oldBase.customColorArgb, oldDraft.customColorArgb, fresh.customColorArgb),
            weeks = mergeField(oldBase.weeks, oldDraft.weeks, fresh.weeks),
            parity = mergeField(oldBase.parity, oldDraft.parity, fresh.parity),
            note = mergeField(oldBase.note, oldDraft.note, fresh.note),
            independentPeriodSchemeId = mergeField(
                oldBase.independentPeriodSchemeId, oldDraft.independentPeriodSchemeId, fresh.independentPeriodSchemeId
            ),
            credit = mergeField(oldBase.credit, oldDraft.credit, fresh.credit),
            itemType = mergeField(oldBase.itemType, oldDraft.itemType, fresh.itemType),
            externalKey = mergeField(oldBase.externalKey, oldDraft.externalKey, fresh.externalKey),
            reminderEnabled = mergeField(oldBase.reminderEnabled, oldDraft.reminderEnabled, fresh.reminderEnabled),
            reminderLeadMinutes = mergeField(oldBase.reminderLeadMinutes, oldDraft.reminderLeadMinutes, fresh.reminderLeadMinutes),
        )
        if (hasConflict) conflicted += key
        merged
    }
    return CourseEditorDraftMergeResult(drafts, conflicted)
}

internal fun mergeCourseEditorDrafts(
    previousBaseline: Map<Long, CourseEditorDraft>,
    previousDrafts: Map<Long, CourseEditorDraft>,
    incoming: Map<Long, CourseEditorDraft>,
    forceCleanKeys: Set<Long> = emptySet(),
): Map<Long, CourseEditorDraft> =
    mergeCourseEditorDraftsWithConflicts(previousBaseline, previousDrafts, incoming, forceCleanKeys).drafts

@Composable
fun MissingCourseScreen(onBack: () -> Unit) {
    val strings = LocalContext.current.resources
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(strings.getString(R.string.course_setup))
        Button(onClick = onBack) { Text(strings.getString(R.string.action_back)) }
    }
}
