package com.xiaomanjun.sleepdownschedule.feature.importing
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ImportDraftSource
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

import com.xiaomanjun.sleepdownschedule.domain.schedule.resolvedCoursesForPreview

import android.content.res.Resources
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.xiaomanjun.sleepdownschedule.ui.interaction.SleepDownLazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidPanel
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.domain.schedule.withCompatiblePeriodGrid
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentRunTrace
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ControlNameDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogButtonRole
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogLiquidButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActions
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore

private fun importDraftConfigurationSummary(draft: ImportDraft, resources: Resources): String = buildList {
    add(resources.getString(R.string.import_summary_weeks, draft.config.totalWeeks))
    add(resources.getString(R.string.import_summary_periods, draft.periods.size))
    draft.config.termStartDate?.takeIf(String::isNotBlank)?.let {
        add(resources.getString(R.string.import_summary_term_start, it))
    }
    add(resources.getString(R.string.import_summary_class_min, draft.config.classDurationMinutes))
    add(resources.getString(R.string.import_summary_break_min, draft.config.breakDurationMinutes))
}.joinToString(" · ")

data class ImportOverwriteTarget(
    val scheduleId: Int,
    val scheduleName: String,
    val existingCourseCount: Int,
    val existingPeriodCount: Int,
    val hasCustomTimetable: Boolean = false,
    val currentScheduleId: Int = scheduleId,
    val existingExamCount: Int = 0,
    val existingTodoCount: Int = 0,
    val capturedVersion: String? = null,
    val currentVersion: String? = capturedVersion,
) {
    val targetChanged: Boolean get() = currentScheduleId != scheduleId
    val contentChanged: Boolean get() = !targetChanged &&
        capturedVersion != null &&
        currentVersion != null &&
        currentVersion != capturedVersion
    val stale: Boolean get() = targetChanged || contentChanged
    val nonCourseCount: Int get() = existingExamCount + existingTodoCount
}

internal fun captureImportOverwriteTarget(
    state: com.xiaomanjun.sleepdownschedule.model.AppState,
    scheduleName: String,
    expectedScheduleId: Int = state.config.id,
): ImportOverwriteTarget {
    val matching = expectedScheduleId == state.config.id
    val courses = if (matching) state.courses else emptyList()
    val regularCount = courses.count { it.itemType == com.xiaomanjun.sleepdownschedule.model.CourseItemType.COURSE }
    val examCount = courses.count { it.itemType == com.xiaomanjun.sleepdownschedule.model.CourseItemType.EXAM }
    val todoCount = courses.count { it.itemType == com.xiaomanjun.sleepdownschedule.model.CourseItemType.TODO }
    val version = if (matching) {
        com.xiaomanjun.sleepdownschedule.domain.schedule.importOverwriteVersion(
            state.config, state.periods, state.courses, state.timetableCatalog
        )
    } else null
    return ImportOverwriteTarget(
        scheduleId = expectedScheduleId,
        scheduleName = scheduleName,
        existingCourseCount = regularCount,
        existingPeriodCount = if (matching) state.periods.size else 0,
        hasCustomTimetable = matching && state.config.activeTimetableComboId != null,
        currentScheduleId = state.config.id,
        existingExamCount = examCount,
        existingTodoCount = todoCount,
        capturedVersion = version,
        currentVersion = version,
    )
}

@Composable
private fun ImportOverwriteSummary(
    target: ImportOverwriteTarget,
    incomingCourseCount: Int,
    incomingPeriodCount: Int,
    textColor: ComposeColor,
    backdrop: Backdrop?,
    replaceNonCourseItems: Boolean,
    onReplaceNonCourseItemsChange: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            target.targetChanged -> {
                Text(
                    stringResource(R.string.import_overwrite_target_changed, target.scheduleName),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            target.contentChanged -> {
                Text(
                    stringResource(R.string.import_overwrite_content_changed, target.scheduleName),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            else -> {
                Text(
                    stringResource(
                        R.string.import_overwrite_target,
                        target.scheduleName,
                        target.existingCourseCount,
                        target.existingPeriodCount,
                        incomingCourseCount,
                        incomingPeriodCount,
                    ),
                    color = textColor,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    stringResource(
                        if (target.hasCustomTimetable) R.string.import_overwrite_replace_combo_notice
                        else R.string.import_overwrite_replace_notice
                    ),
                    color = textColor.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (target.nonCourseCount > 0) {
                    Text(
                        stringResource(
                            R.string.import_overwrite_non_course_summary,
                            target.existingExamCount,
                            target.existingTodoCount,
                        ),
                        color = textColor.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow(
                        title = stringResource(
                            R.string.import_overwrite_replace_non_course,
                            target.existingExamCount,
                            target.existingTodoCount,
                        ),
                        subtitle = stringResource(R.string.import_overwrite_replace_non_course_summary),
                        checked = replaceNonCourseItems,
                        backdrop = backdrop,
                        onCheckedChange = onReplaceNonCourseItemsChange,
                    )
                }
            }
        }
    }
}

@Composable
fun ConfirmScheduleScreen(
    draft: ImportDraft,
    warning: String? = null,
    submitting: Boolean = false,
    errorMessage: String? = null,
    backdrop: Backdrop? = null,
    overwriteTarget: ImportOverwriteTarget? = null,
    willAutoUploadScript: Boolean = false,
    onCancel: () -> Unit,
    onDraftChanged: ((ImportDraft, AiEduImportProgress) -> Unit)? = null,
    sourceProgress: AiEduImportProgress? = null,
    listHeader: (@Composable () -> Unit)? = null,
    onConfirmOverwrite: ((Boolean) -> Unit)? = null,
    onConfirm: (Boolean) -> Unit
) {
    val compatibility = remember(draft) { runCatching { draft.withCompatiblePeriodGrid() } }
    val previewDraft = remember(draft) {
        val normalized = com.xiaomanjun.sleepdownschedule.domain.schedule.normalizeImportMajorityBaseline(
            compatibility.getOrDefault(draft),
            requireZeroBaselineFollowers = true,
        )
        normalized.let { compatible -> compatible.copy(
            periods = compatible.periods,
            courses = compatible.courses.map {
                it.copy(
                    periods = it.periods.distinct().sorted(),
                    weeks = it.weeks.distinct().sorted()
                )
            }
        ) }
    }
    if (previewDraft.source == ImportDraftSource.AI_EDU) {
        AiImportChatPreview(
            draft = previewDraft,
            warning = warning,
            submitting = submitting,
            errorMessage = errorMessage ?: compatibility.exceptionOrNull()?.message,
            backdrop = backdrop,
            onCancel = onCancel,
            onDraftChanged = onDraftChanged,
            progress = sourceProgress,
            onConfirm = onConfirm,
            onConfirmOverwrite = onConfirmOverwrite,
            overwriteTarget = overwriteTarget,
            willAutoUploadScript = willAutoUploadScript,
            listHeader = listHeader
        )
        return
    }
    val context = LocalContext.current
    var replaceNonCourseItems by remember(overwriteTarget?.scheduleId, draft) { mutableStateOf(false) }
    val previewCourses = remember(previewDraft) { previewDraft.resolvedCoursesForPreview() }
    val navigationInset = if (listHeader != null) regularImportNavigationInset() else 0.dp
    SleepDownLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp,
            top = if (listHeader == null) 16.dp else 0.dp, bottom = 16.dp + navigationInset),
        overscrollEffect = if (listHeader != null) rememberCouiOverscrollEffect() else rememberOverscrollEffect(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (listHeader != null) item(key = "import_form") { listHeader() }
        item { Text(stringResource(R.string.import_confirm_count, previewDraft.courses.size)) }
        itemsIndexed(previewDraft.notices) { _, notice -> Text(notice, style = MaterialTheme.typography.bodyMedium) }
        (errorMessage ?: compatibility.exceptionOrNull()?.message)?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        if (submitting) item { Text(stringResource(R.string.import_saving_schedule)) }
        warning?.let { text ->
            item { Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
        importConflictNotice(previewDraft, context.resources)?.let { text ->
            item { Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
        item { Text(importDraftConfigurationSummary(previewDraft, context.resources)) }
        if (previewDraft.courses.isEmpty()) {
            item { Text(stringResource(R.string.import_no_courses_parsed), color = MaterialTheme.colorScheme.error) }
        } else {
            itemsIndexed(
                previewCourses,
                key = { index, course ->
                    "preview_${index}_${course.name}_${course.weekday}_${course.periods.joinToString("_")}_${course.weeks.take(3).joinToString("_")}"
                }
            ) { _, course ->
                ImportPreviewCourseCard(course, previewDraft.periods, previewDraft.config)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                overwriteTarget?.let { target ->
                    ImportOverwriteSummary(
                        target = target,
                        incomingCourseCount = previewDraft.courses.size,
                        incomingPeriodCount = previewDraft.periods.size,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        backdrop = backdrop,
                        replaceNonCourseItems = replaceNonCourseItems,
                        onReplaceNonCourseItemsChange = { replaceNonCourseItems = it },
                    )
                }
                Text(stringResource(R.string.import_choose_mode), style = MaterialTheme.typography.bodyMedium)
                LiquidAlertActions(
                    actions = listOf(
                        LiquidAlertAction(stringResource(R.string.import_create_new), LiquidAlertActionStyle.Primary, enabled = !submitting) { onConfirm(true) },
                        LiquidAlertAction(
                            stringResource(R.string.import_overwrite_current),
                            LiquidAlertActionStyle.Destructive,
                            enabled = !submitting && overwriteTarget?.stale != true
                        ) {
                            if (onConfirmOverwrite != null) onConfirmOverwrite(replaceNonCourseItems)
                            else onConfirm(false)
                        },
                        LiquidAlertAction(stringResource(R.string.action_cancel), LiquidAlertActionStyle.Cancel, enabled = !submitting, onClick = onCancel)
                    ),
                    backdrop = backdrop,
                    config = previewDraft.config
                )
            }
        }
    }
}

internal fun AiImportHistoryBackgroundCapture.cropToAiHistorySource(bounds: Rect): Bitmap? =
    runCatching {
        val left = (bounds.left - rootLeftInWindow).roundToInt()
        val top = (bounds.top - rootTopInWindow).roundToInt()
        val cropWidth = bounds.width.roundToInt()
        val cropHeight = bounds.height.roundToInt()
        // Do not clamp an invalid window/root conversion to an edge pixel. A partial source is
        // worse than no transition because it makes the button disappear before a malformed
        // black shell takes over.
        if (left < 0 || top < 0 || cropWidth <= 0 || cropHeight <= 0 ||
            left + cropWidth > bitmap.width || top + cropHeight > bitmap.height
        ) {
            return@runCatching null
        }
        Bitmap.createBitmap(bitmap, left, top, cropWidth, cropHeight)
    }.getOrNull()

@Composable
private fun AiImportChatPreview(
    draft: ImportDraft,
    warning: String?,
    submitting: Boolean,
    errorMessage: String?,
    backdrop: Backdrop?,
    onCancel: () -> Unit,
    onDraftChanged: ((ImportDraft, AiEduImportProgress) -> Unit)?,
    onConfirm: (Boolean) -> Unit,
    onConfirmOverwrite: ((Boolean) -> Unit)? = null,
    progress: AiEduImportProgress?,
    overwriteTarget: ImportOverwriteTarget? = null,
    willAutoUploadScript: Boolean = false,
    listHeader: (@Composable () -> Unit)?
) {
    val context = LocalContext.current
    val textColor = glassForegroundColor(settingsVisualConfig(draft.config))
    var replaceNonCourseItems by remember(overwriteTarget?.scheduleId, draft) { mutableStateOf(false) }
    var traceExpanded by remember { mutableStateOf(false) }
    var revisionText by remember(draft) { mutableStateOf("") }
    var revising by remember { mutableStateOf(false) }
    var ownedRevisionTaskId by remember { mutableStateOf<String?>(null) }
    var revisionError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(ownedRevisionTaskId) {
        val taskId = ownedRevisionTaskId ?: return@LaunchedEffect
        val result = AiEduImportProgressSession.sessionState.first {
            it.taskId != taskId || it.progress?.finished == true
        }
        val completed = result.progress?.takeIf { it.taskId == taskId }
        val revised = result.previewDraft
        revisionError = when {
            completed == null -> context.getString(R.string.import_revision_replaced)
            completed.error != null -> completed.error
            revised == null -> context.getString(R.string.import_revision_empty)
            else -> {
                revisionText = ""
                onDraftChanged?.invoke(revised, completed)
                null
            }
        }
        revising = false
        ownedRevisionTaskId = null
    }
    val previewCourses = remember(draft) { draft.resolvedCoursesForPreview() }
    Column(Modifier.fillMaxSize()) {
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
        if (submitting) Text(stringResource(R.string.import_saving_schedule), modifier = Modifier.padding(16.dp))
        SleepDownLazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp,
                top = if (listHeader == null) 14.dp else 0.dp, bottom = 14.dp),
            overscrollEffect = if (listHeader != null) rememberCouiOverscrollEffect() else rememberOverscrollEffect(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (listHeader != null) item(key = "import_form") { listHeader() }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedRectangle(10.dp))
                            .background(ComposeColor(0xFF0A84FF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "AI",
                            color = ComposeColor.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            stringResource(R.string.import_ai_recognized, draft.courses.size),
                            color = textColor,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        warning?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        draft.notices.forEach { Text(it, color = textColor, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            progress?.let { importProgress ->
                val statuses = aiEduAgentRunStatuses(importProgress)
                if (statuses.isNotEmpty()) {
                    item {
                        AgentRunTrace(
                            statuses = statuses,
                            expanded = traceExpanded,
                            foreground = textColor,
                            active = false,
                            onToggle = { traceExpanded = !traceExpanded }
                        )
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.import_preview_header, importDraftConfigurationSummary(draft, context.resources)),
                    color = textColor.copy(alpha = 0.62f),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (draft.courses.isEmpty()) {
                item { Text(stringResource(R.string.import_no_courses_parsed), color = MaterialTheme.colorScheme.error) }
            } else {
                itemsIndexed(
                    previewCourses,
                    key = { index, course ->
                        "ai_preview_${index}_${course.name}_${course.weekday}_${course.periods.joinToString("_")}"
                    }
                ) { _, course ->
                    ImportPreviewCourseCard(course, draft.periods, draft.config)
                }
            }
            revisionError?.let { message ->
                item {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onDraftChanged != null) {
                AiEduRevisionComposer(
                    value = revisionText,
                    enabled = !revising,
                    textColor = textColor,
                    config = draft.config,
                    backdrop = backdrop,
                    onValueChange = { revisionText = it.take(500) },
                    onSend = {
                        val instruction = revisionText.trim()
                        if (instruction.isNotEmpty() && !revising) {
                            revising = true
                            revisionError = null
                            runCatching {
                                val settings = AiImportSettingsStore.load(context)
                                val baseProgress = progress ?: AiEduImportProgress(routeLabel = context.getString(R.string.import_manual_title))
                                AiImportTaskManager.startRevision(
                                    context = context,
                                    baseDraft = draft,
                                    instruction = instruction,
                                    baseProgress = baseProgress,
                                    settings = settings,
                                    historicalEntryId = null
                                )
                            }.onSuccess { taskId ->
                                ownedRevisionTaskId = taskId
                            }.onFailure { error ->
                                revising = false
                                ownedRevisionTaskId = null
                                revisionError = error.message ?: context.getString(R.string.ui_save_failed_retry)
                            }
                        }
                    }
                )
            }
            if (willAutoUploadScript) {
                Text(
                    stringResource(R.string.import_script_hint_auto_upload),
                    color = textColor.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            overwriteTarget?.let { target ->
                ImportOverwriteSummary(
                    target = target,
                    incomingCourseCount = draft.courses.size,
                    incomingPeriodCount = draft.periods.size,
                    textColor = textColor,
                    backdrop = backdrop,
                    replaceNonCourseItems = replaceNonCourseItems,
                    onReplaceNonCourseItemsChange = { replaceNonCourseItems = it },
                )
            }
            LiquidAlertActions(
                actions = listOf(
                    LiquidAlertAction(stringResource(R.string.import_create_new), LiquidAlertActionStyle.Primary, enabled = !submitting && !revising) { onConfirm(true) },
                    LiquidAlertAction(
                        stringResource(R.string.import_overwrite_current),
                        LiquidAlertActionStyle.Destructive,
                        enabled = !submitting && !revising && overwriteTarget?.stale != true
                    ) {
                        if (onConfirmOverwrite != null) onConfirmOverwrite(replaceNonCourseItems)
                        else onConfirm(false)
                    },
                    LiquidAlertAction(stringResource(R.string.import_return_to_check), LiquidAlertActionStyle.Cancel, enabled = !submitting, onClick = onCancel)
                ),
                backdrop = backdrop,
                config = draft.config
            )
        }
    }
}

@Composable
internal fun EduScriptSaveDialog(
    initialName: String,
    config: ScheduleConfigEntity,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    ControlNameDialog(
        title = stringResource(R.string.import_script_save_title),
        initialName = initialName,
        dark = appUsesDarkTheme(config),
        maxLength = AiEduScriptUploader.MaxSchoolLength,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        placeholder = stringResource(R.string.import_script_school_placeholder),
        message = stringResource(R.string.import_script_save_message),
        confirmLabel = stringResource(R.string.import_script_save_confirm),
        requireNonBlank = true,
        autoFocus = initialName.isBlank()
    )
}

@Composable
internal fun OwnApiEduScriptSaveDialog(
    schoolName: String,
    config: ScheduleConfigEntity,
    onSaveLocally: () -> Unit,
    onSaveAndUpload: () -> Unit,
    onDismiss: () -> Unit
) {
    val label = schoolName.trim()
    val summary = if (label.isNotBlank()) {
        stringResource(R.string.import_script_own_api_summary_named, label)
    } else {
        stringResource(R.string.import_script_own_api_summary)
    }
    LiquidAlertDialog(
        title = stringResource(R.string.import_script_own_api_title),
        message = "$summary\n\n${stringResource(R.string.import_script_own_api_privacy)}",
        actions = listOf(
            LiquidAlertAction(stringResource(R.string.import_script_save_and_share), LiquidAlertActionStyle.Primary, onClick = onSaveAndUpload),
            LiquidAlertAction(stringResource(R.string.import_script_save_local_only), LiquidAlertActionStyle.Secondary, onClick = onSaveLocally),
            LiquidAlertAction(stringResource(R.string.import_script_save_skip), LiquidAlertActionStyle.Cancel, onClick = onDismiss)
        ),
        config = config,
        onDismissRequest = onDismiss
    )
}

@Composable
private fun AiEduRevisionComposer(
    value: String,
    enabled: Boolean,
    textColor: ComposeColor,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit
) {
    val shape = RoundedRectangle(28.dp)
    val content: @Composable BoxScope.() -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                singleLine = false,
                maxLines = 4,
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isBlank()) {
                            Text(
                                if (enabled) stringResource(R.string.import_revision_placeholder) else stringResource(R.string.import_revision_working),
                                color = textColor.copy(alpha = 0.46f)
                            )
                        }
                        inner()
                    }
                }
            )
            DialogLiquidButton(
                backdrop = backdrop,
                label = if (enabled) stringResource(R.string.import_send) else stringResource(R.string.import_processing),
                role = DialogButtonRole.Confirm,
                roundIcon = false,
                modifier = Modifier.height(44.dp),
                onClick = onSend
            )
        }
    }
    if (backdrop != null) {
        val dark = appUsesDarkTheme(config)
        LiquidPanel(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = shape,
            darkOverride = dark,
            content = content
        )
    } else {
        Box(
            modifier = Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            content = content
        )
    }
}
