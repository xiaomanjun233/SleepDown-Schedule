package com.xiaomanjun.sleepdownschedule.feature.settings

import android.os.Build
import android.content.res.Resources
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.itos.coui.scroll.couiVerticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownTimeSectionDivider
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalCouiLiquidMaterial
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsEditorSheetToolbar
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsMinutePickerContent
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsPickerValueRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTextFieldRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTimePickerContent
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.domain.schedule.*
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.model.*
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CouiPickerFormPadding
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogButtonRole
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogLiquidButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.centeredDialogSceneProducer
import com.xiaomanjun.sleepdownschedule.ui.designsystem.rememberCenteredDialogSceneBackdrop

private val TimelineCourseColor = Color(0xFF0A84FF)
private val TimelineBreakColor = Color(0xFFB078D8)
private val TimelineInsertEasing = CubicBezierEasing(0.2f, 0f, 0.2f, 1f)
private val TimelineRemoveEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
private val TimelineMinuteHeight = 4.dp
private val TimelineDragMinuteStep = 8.dp
internal fun PeriodDayPart.timelineLabelRes() = when (this) {
    PeriodDayPart.MORNING -> com.xiaomanjun.sleepdownschedule.R.string.daypart_morning
    PeriodDayPart.NOON -> com.xiaomanjun.sleepdownschedule.R.string.daypart_noon
    PeriodDayPart.AFTERNOON -> com.xiaomanjun.sleepdownschedule.R.string.daypart_afternoon
    PeriodDayPart.EVENING -> com.xiaomanjun.sleepdownschedule.R.string.daypart_evening
}

private data class TimelineBlock(
    val period: Int,
    val part: PeriodDayPart,
    val start: Int,
    val end: Int,
    val isBreak: Boolean = false,
    val beforeFirst: Boolean = false
) {
    val key get() = when {
        beforeFirst -> "leading-$part"
        else -> "${if (isBreak) "break" else "lesson"}-$period"
    }
    val minutes get() = end - start
    val color get() = if (isBreak) TimelineBreakColor else TimelineCourseColor
}

private fun TimelineBlock.displayTitle(resources: Resources): String = when {
    beforeFirst -> resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_before_class_gap)
    isBreak -> resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_class_break)
    else -> resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_period_number, period)
}

/** Stored bells are authoritative for both the summary and the editor's entry points. */
internal fun periodSchemeTimelineTimes(config: ScheduleConfigEntity, active: PeriodSchemeDraft): List<PeriodSchemeTimeEntity> =
    if (active.times.isNotEmpty()) active.times.sortedBy { it.periodIndex }
    else resolveSchemeTimes(config, active).sortedBy { it.periodIndex }

private fun timelineBlocks(config: ScheduleConfigEntity, active: PeriodSchemeDraft,
    includeLeading: Boolean = false): List<TimelineBlock> {
    val times = periodSchemeTimelineTimes(config, active)
    return buildList {
        times.forEachIndexed { position, time ->
            val part = PeriodDayPart.entries.firstOrNull { time.periodIndex in config.periodRange(it) } ?: return@forEachIndexed
            val start = parseMinuteOfDay(time.startTime) ?: return@forEachIndexed
            val end = parseMinuteOfDay(time.endTime) ?: return@forEachIndexed
            if (includeLeading && time.periodIndex == config.periodRange(part).first) {
                val anchor = timelinePartAnchorMinute(config, active, part)
                if (start > anchor) add(TimelineBlock(time.periodIndex, part, anchor, start, true, beforeFirst = true))
            }
            add(TimelineBlock(time.periodIndex, part, start, end))
            val next = times.getOrNull(position + 1)
            if (next != null && next.periodIndex in config.periodRange(part)) {
                // Keep a zero-minute break in the timeline so two back-to-back lessons stay editable.
                val nextStart = parseMinuteOfDay(next.startTime)
                if (nextStart != null && nextStart >= end) add(TimelineBlock(time.periodIndex, part, end, nextStart, true))
            }
        }
    }
}

private fun TimelineBlock.stableKey(lessonKeys: List<Int>): String = when {
    beforeFirst -> key
    else -> "${if (isBreak) "break" else "lesson"}-${lessonKeys[period - 1]}"
}

private fun TimelineBlock.displayHeight(fontScale: Float): Dp =
    (TimelineMinuteHeight * minutes).coerceAtLeast(72.dp * fontScale.coerceAtLeast(1f))

private fun resizeTimelineEntry(session: PeriodTimelineSession, block: TimelineBlock, minutes: Int): PeriodTimelineSession {
    return if (block.beforeFirst) resizeTimelineLeadingBreak(
        session, block.part, minutes
    ) else resizeTimelineBlock(session, block.period, block.isBreak, minutes)
}

/** Opening the timeline materializes automatic rules, which a rename must not overwrite. */
internal fun preservePeriodSchemeMetadataForRename(
    original: PeriodTimelineSession,
    edited: PeriodTimelineSession
): PeriodTimelineSession {
    val withoutRename = edited.updateActive(edited.active.copy(scheme = edited.active.scheme.copy(
        name = original.active.scheme.name)))
    return if (!withoutRename.hasChangesFrom(original)) {
        original.updateActive(original.active.copy(scheme = original.active.scheme.copy(
            name = edited.active.scheme.name)))
    } else edited
}

@Composable
internal fun PeriodSchemeEditor(
    config: ScheduleConfigEntity,
    request: PeriodTimelineSession,
    onSaveSession: suspend (PeriodTimelineSession) -> Unit,
    onEditorFinished: () -> Unit,
    exitCommitRequest: Int,
    hasAdditionalChanges: Boolean,
    saveMessage: String?,
    canChangeStructure: Boolean,
    metadataContent: @Composable (Backdrop, Boolean) -> Unit,
    onDeleteRoutine: (suspend () -> Unit)? = null,
) {
    val initialSession = remember(request) {
        request.updateActive(request.active.materializeForTimeline(request.config))
    }
    var session by remember(request) { mutableStateOf(initialSession) }
    var showExitConfirmation by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var deletingBlock by remember { mutableStateOf<TimelineBlock?>(null) }
    var pickingBlock by remember { mutableStateOf<TimelineBlock?>(null) }
    var pickingPart by remember { mutableStateOf<PeriodDayPart?>(null) }
    var sheetVisible by remember { mutableStateOf(true) }
    var editorReady by remember { mutableStateOf(false) }
    var dragBase by remember { mutableStateOf<PeriodTimelineSession?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }
    var additionError by remember { mutableStateOf<String?>(null) }
    var closing by remember { mutableStateOf(false) }
    var lessonKeys by remember(request) { mutableStateOf((1..request.config.totalPeriodCount()).toList()) }
    var nextLessonKey by remember(request) { mutableIntStateOf(request.config.totalPeriodCount() + 1) }
    var changingKeys by remember { mutableStateOf(emptySet<String>()) }
    var changingStructure by remember { mutableStateOf(false) }
    val cardMotion = remember { Animatable(1f) }
    val breakExpansion = remember { Animatable(1f) }
    var previousBreakHeights by remember { mutableStateOf(emptyMap<String, Dp>()) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val resources = LocalContext.current.resources
    val pageColor = settingsPageBackground(config)

    fun addPeriod(
        part: PeriodDayPart,
        restoring: Boolean = false,
        operation: (PeriodTimelineSession) -> PeriodTimelineSession?
    ) {
        if (changingStructure || !canChangeStructure) return
        val current = session
        val value = operation(current)
        if (value == null) {
            if (current.config.totalPeriodCount() >= 40) {
                additionError = resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_period_add_limit)
                return
            }
            // Diagnose the same atomic operation without duplicating the domain's time rules.
            val blocked = current.draft.schemes.firstOrNull { scheme ->
                operation(current.copy(draft = current.draft.copy(
                    schemes = listOf(scheme), activeSchemeId = scheme.scheme.id
                ))) == null
            }
            val action = resources.getString(if (restoring) com.xiaomanjun.sleepdownschedule.R.string.ui_restore_action else com.xiaomanjun.sleepdownschedule.R.string.ui_add_action)
            additionError = if (blocked != null) {
                val name = blocked.scheme.name.ifBlank { resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_unnamed_period) }
                val invalid = validateResolvedPeriodTimes(resolveSchemeTimes(current.config, blocked))
                if (invalid != null) resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_period_invalid_time, name, invalid)
                else resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_period_no_space, name,
                    resources.getString(part.timelineLabelRes()), action)
            } else resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_period_change_failed, action)
            return
        }
        val after = (value.draft.topologyOperations.last() as PeriodTopologyOperation.AddAfter).periodIndex
        val oldKeys = timelineBlocks(current.config, current.active, true).map { it.stableKey(lessonKeys) }.toSet()
        val updatedKeys = lessonKeys.toMutableList().apply { add(after, nextLessonKey++) }
        changingStructure = true
        scope.launch {
            cardMotion.snapTo(0f)
            changingKeys = timelineBlocks(value.config, value.active, true)
                .map { it.stableKey(updatedKeys) }.toSet() - oldKeys
            lessonKeys = updatedKeys
            session = value
            localError = null
            withFrameNanos { }
            cardMotion.animateTo(1f, tween(200, easing = TimelineInsertEasing))
            changingKeys = emptySet()
            changingStructure = false
        }
    }
    fun leave(commit: Boolean) {
        if (closing || changingStructure || !editorReady) return
        val current = session
        val hasChanges = current.hasChangesFrom(initialSession) || hasAdditionalChanges
        if (commit && hasChanges) {
            val error = current.draft.schemes.firstNotNullOfOrNull {
                validateResolvedPeriodTimes(resolveSchemeTimes(current.config, it))
            }
            if (error != null) {
                localError = error
                return
            }
        }
        closing = true
        scope.launch {
            if (commit && hasChanges) {
                try {
                    onSaveSession(preservePeriodSchemeMetadataForRename(request, current))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    localError = failure.message ?: resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_period_save_failed)
                    closing = false
                    return@launch
                }
            }
            sheetVisible = false
        }
    }

    fun requestExit() {
        if (closing || changingStructure || !editorReady) return
        if (session.hasChangesFrom(initialSession) || hasAdditionalChanges) showExitConfirmation = true
        else leave(commit = false)
    }

    var handledExitRequest by remember { mutableIntStateOf(exitCommitRequest) }
    LaunchedEffect(exitCommitRequest) {
        if (exitCommitRequest != handledExitRequest) {
            handledExitRequest = exitCommitRequest
            requestExit()
        }
    }

    session.let { edit ->
        val dark = appUsesDarkTheme(config)
        val windowBackdrop = rememberCouiWindowBackdrop()
        val sheetMaterial = if (Build.VERSION.SDK_INT >= 33 && windowBackdrop != null &&
            LocalCouiMaterialEnabled.current && !LocalCouiLiquidMaterial.current
        ) CouiSheetDefaults.material(dark) else null
        val sheetVisibleState = remember { mutableStateOf(sheetVisible) }
        SideEffect { if (sheetVisibleState.value != sheetVisible) sheetVisibleState.value = sheetVisible }
        BottomSheet(
            visible = sheetVisibleState,
            onDismissRequest = ::requestExit,
            onDismissFinished = onEditorFinished,
            onShowFinished = { editorReady = true },
            dismissDescription = resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_close_period_editor),
            dark = dark,
            draggable = false,
            dismissOnClickOutside = false,
            showDragHandle = false,
            scrollableContent = false,
            contentDrawsBehindNavigationBar = true,
            colors = CouiSheetDefaults.colors(dark).copy(surface = pageColor),
            material = sheetMaterial,
            backdrop = windowBackdrop,
            themeTint = Color.Transparent,
            isolateContent = false,
        ) {
            val navigationInset = with(density) {
                (WindowInsets.navigationBars.getBottom(this) - WindowInsets.ime.getBottom(this)).coerceAtLeast(0).toDp()
            }
            val sheetScene = rememberCenteredDialogSceneBackdrop("period-editor-dialog-scene")
            val liquidButtons = Build.VERSION.SDK_INT >= 31 && LocalCouiLiquidMaterial.current
            val sheetBackgroundBackdrop = rememberGlassLayerBackdrop(
                GlassBackdropDomain.Background,
                "period-editor-background",
            )
            val buttonBackdrop = sheetBackgroundBackdrop.takeIf { liquidButtons }
            val editorBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "period-editor-content") {
                drawRect(pageColor)
                drawContent()
            }
            Box(Modifier.fillMaxSize().centeredDialogSceneProducer(sheetScene)) {
                if (liquidButtons) {
                    // Add-period buttons sit inside the scrolled Column (which records editorBackdrop),
                    // so they sample this sibling background layer instead to avoid a self-sampling cycle.
                    Box(
                        Modifier
                            .matchParentSize()
                            .glassBackdropProducer(sheetBackgroundBackdrop)
                            .background(pageColor),
                    )
                }
                val blocks = remember(edit) { timelineBlocks(edit.config, edit.active, includeLeading = true) }
                val editScroll = rememberScrollState()
                var viewportHeight by remember { mutableIntStateOf(0) }
                var retainedScroll by remember { mutableIntStateOf(0) }
                val interactive = editorReady && !closing && !changingStructure
                LaunchedEffect(editScroll) {
                    snapshotFlow { editScroll.isScrollInProgress to editScroll.value }.collect { (scrolling, offset) ->
                        if (scrolling && dragBase == null) retainedScroll = offset
                    }
                }
                fun resize(block: TimelineBlock, minutes: Int): Int {
                    val current = session
                    val updated = resizeTimelineEntry(dragBase ?: current, block, minutes)
                    session = updated
                    return timelineBlocks(updated.config, updated.active, includeLeading = true)
                        .firstOrNull { it.key == block.key }?.minutes ?: if (block.isBreak) 0 else block.minutes
                }
                Column(Modifier.fillMaxSize().glassBackdropProducer(editorBackdrop)
                    .onSizeChanged { viewportHeight = it.height }
                    .couiVerticalScroll(editScroll, enabled = interactive && dragBase == null)
                    // Keep the current offset valid even when a card near the bottom becomes shorter.
                    .heightIn(min = with(density) { (retainedScroll + viewportHeight).toDp() })
                    .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 16.dp + navigationInset),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_drag_duration_hint), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SettingsTextFieldRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_period_name), edit.active.scheme.name, { name ->
                        session = edit.updateActive(edit.active.copy(scheme = edit.active.scheme.copy(name = name.take(60))))
                    }, enabled = interactive)
                    CompositionLocalProvider(LocalSettingsPopupBackdrop provides sheetScene) {
                        metadataContent(sheetScene, interactive)
                    }
                    PeriodDayPart.entries.forEach { part ->
                        val partBlocks = blocks.filter { it.part == part }
                        val vacancies = edit.vacancies.filter { it.part == part }
                        if (partBlocks.isNotEmpty() || vacancies.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                TimelinePartDivider(part, timelinePartAnchorMinute(edit.config, edit.active, part),
                                    enabled = interactive && edit.config.periodCount(part) > 0) { pickingPart = part }
                                    Column(Modifier.fillMaxWidth().semantics {
                                        contentDescription = resources.getString(part.timelineLabelRes()) + ", " +
                                            resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_minutes, partBlocks.filterNot { it.isBreak }.sumOf { it.minutes }) + ", " +
                                            resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_class_break) + " " +
                                            resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_minutes, partBlocks.filter { it.isBreak }.sumOf { it.minutes })
                                    },
                                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        fun insertionPosition(block: TimelineBlock): Int = when {
                                            block.beforeFirst -> 0
                                            else -> block.period - edit.config.periodRange(part).first + 1
                                        }
                                        fun hasAddAfter(block: TimelineBlock): Boolean = block.isBreak &&
                                            vacancies.any { it.after == insertionPosition(block) }
                                        partBlocks.forEachIndexed { blockIndex, block ->
                                            val stableKey = block.stableKey(lessonKeys)
                                            key(stableKey) {
                                                if (block.isBreak && block.minutes == 0) {
                                                    Box(Modifier.fillMaxWidth().padding(end = 38.dp)
                                                        .heightIn(min = 48.dp)
                                                        .clickable(enabled = interactive, onClickLabel = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_add_break)) { pickingBlock = block },
                                                        contentAlignment = Alignment.Center) {
                                                        Text(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_add_break), color = TimelineBreakColor, style = MaterialTheme.typography.labelLarge)
                                                    }
                                                } else {
                                                Box(Modifier.fillMaxWidth()) {
                                                Box(Modifier.fillMaxWidth().padding(end = 38.dp)) {
                                                TimelineEditCard(block, dark = dark,
                                                    resizeStartHeight = if (block.isBreak && breakExpansion.value < 1f)
                                                        previousBreakHeights[stableKey] ?: 0.dp else null,
                                                    resizeProgress = { breakExpansion.value },
                                                    sizeProgress = { if (stableKey in changingKeys) cardMotion.value else 1f },
                                                    enabled = interactive,
                                                    onPick = { pickingBlock = block },
                                                    onDelete = if (block.isBreak || canChangeStructure) {
                                                        { deletingBlock = block }
                                                    } else null,
                                                    onResizeStarted = {
                                                        retainedScroll = editScroll.value
                                                        dragBase = session
                                                    },
                                                    onResizeFinished = { dragBase = null },
                                                    onResize = { resize(block, it) })
                                                }
                                                TimelineRatioRailSegment(block.color,
                                                    first = blockIndex == 0 || hasAddAfter(partBlocks[blockIndex - 1]) || partBlocks[blockIndex - 1].minutes == 0,
                                                    last = blockIndex == partBlocks.lastIndex || hasAddAfter(block) || partBlocks[blockIndex + 1].minutes == 0,
                                                    modifier = Modifier.matchParentSize().graphicsLayer {
                                                        alpha = if (stableKey in changingKeys) cardMotion.value else 1f
                                                    })
                                                }
                                                }
                                                if (block.isBreak) {
                                                    val after = insertionPosition(block)
                                                    vacancies.filter { it.after == after }.forEach { vacancy ->
                                                        TimelineAddPeriodButton(buttonBackdrop, interactive, Modifier.padding(top = 10.dp, end = 38.dp)) {
                                                            addPeriod(part, restoring = true) { insertTimelinePeriod(it, vacancy.id) }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        val visibleInsertionPoints = partBlocks.filter { it.isBreak }.map(::insertionPosition).toSet()
                                        vacancies.filter { it.after !in visibleInsertionPoints }.forEach { vacancy ->
                                            TimelineAddPeriodButton(buttonBackdrop, interactive, Modifier.padding(end = 38.dp)) {
                                                addPeriod(part, restoring = true) { insertTimelinePeriod(it, vacancy.id) }
                                            }
                                        }
                                        if (canChangeStructure && vacancies.none { it.after == edit.config.periodCount(part) }) {
                                            TimelineAddPeriodButton(buttonBackdrop, interactive,
                                                Modifier.padding(end = 38.dp)) {
                                                addPeriod(part) { appendTimelinePeriod(it, part) }
                                            }
                                        }
                                    }
                            }
                        } else if (canChangeStructure) {
                            // Vacancies are editor-local; an empty saved section still needs an entry point.
                            TimelineAddPeriodButton(buttonBackdrop, interactive,
                                Modifier.padding(end = 38.dp),
                                label = resources.getString(part.timelineLabelRes()) + " · " + resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_add_period)) {
                                addPeriod(part) { appendTimelinePeriod(it, part) }
                            }
                        }
                    }
                    if (onDeleteRoutine != null) {
                        TextButton(
                            onClick = { showDeleteConfirmation = true },
                            enabled = interactive,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_delete_period), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                ProgressiveBackdropBlur(editorBackdrop, Modifier.align(Alignment.TopCenter),
                    tintColor = pageColor, height = 72.dp, blurRadius = 12.dp,
                    fallbackTintStops = listOf(0f to pageColor.copy(alpha = 0.42f),
                        0.68f to pageColor.copy(alpha = 0.18f), 1f to Color.Transparent))
                SettingsEditorSheetToolbar(
                    title = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_edit_period),
                    dark = dark,
                    backdrop = editorBackdrop,
                    enabled = interactive,
                    onCancel = ::requestExit,
                    actionLabel = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_done),
                    onAction = ::requestExit,
                )
            }
            CompositionLocalProvider(LocalCenteredDialogSceneBackdrop provides sheetScene) {
                additionError?.let { message ->
                    LiquidAlertDialog(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_cannot_add_period), message,
                        listOf(LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_got_it), LiquidAlertActionStyle.Primary, onClick = { additionError = null })), config, { additionError = null })
                }
                localError?.let { message ->
                    LiquidAlertDialog(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_cannot_adjust_period), message,
                        listOf(LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_got_it), LiquidAlertActionStyle.Primary) { localError = null }), config, { localError = null })
                }
                if (showExitConfirmation) LiquidAlertDialog(
                    stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_save_period_changes),
                    saveMessage ?: if (session.draft.topologyOperations.isEmpty()) stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_save_period_question)
                    else stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_topology_save_warning),
                    listOf(
                        LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_save), LiquidAlertActionStyle.Primary) { showExitConfirmation = false; leave(true) },
                        LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_dont_save), LiquidAlertActionStyle.Destructive) { showExitConfirmation = false; leave(false) },
                        LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_continue_editing), LiquidAlertActionStyle.Cancel) { showExitConfirmation = false }
                    ), config, { showExitConfirmation = false })
                if (showDeleteConfirmation && onDeleteRoutine != null) {
                    LiquidAlertDialog(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_delete_period), stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_delete_period_question, initialSession.active.scheme.name),
                        listOf(
                            LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_cancel), LiquidAlertActionStyle.Cancel) { showDeleteConfirmation = false },
                            LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_delete), LiquidAlertActionStyle.Destructive) {
                                showDeleteConfirmation = false
                                closing = true
                                scope.launch {
                                    try {
                                        onDeleteRoutine()
                                        sheetVisible = false
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (failure: Exception) {
                                        localError = failure.message ?: resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_delete_failed_retry)
                                        closing = false
                                    }
                                }
                            }
                        ), config, { showDeleteConfirmation = false })
                }
                deletingBlock?.let { block ->
                    LiquidAlertDialog(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_remove_period, block.displayTitle(resources)), if (block.isBreak) stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_remove_break_message, block.minutes)
                        else stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_remove_lesson_message),
                        listOf(LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_cancel), LiquidAlertActionStyle.Cancel, onClick = { deletingBlock = null }),
                            LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_delete), LiquidAlertActionStyle.Destructive, onClick = {
                                session.let { edit ->
                                    val result = if (block.isBreak) resizeTimelineEntry(edit, block, 0) else deleteTimelinePeriod(edit, block.period)
                                    if (result == null) localError = resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_keep_one_period) else if (!changingStructure) {
                                        changingStructure = true
                                        val before = timelineBlocks(edit.config, edit.active, includeLeading = true)
                                        val precedingBreak = before.getOrNull(before.indexOfFirst { it.key == block.key } - 1)
                                            ?.takeIf { !block.isBreak && it.isBreak && it.part == block.part && block.period == edit.config.periodRange(block.part).last }
                                        changingKeys = listOfNotNull(block, precedingBreak).map { it.stableKey(lessonKeys) }.toSet()
                                        scope.launch {
                                            cardMotion.animateTo(0f, tween(160, easing = TimelineRemoveEasing))
                                            previousBreakHeights = before.filter { it.isBreak }.associate {
                                                it.stableKey(lessonKeys) to it.displayHeight(density.fontScale)
                                            }
                                            val updatedKeys = if (block.isBreak) lessonKeys else lessonKeys.filterIndexed { index, _ -> index != block.period - 1 }
                                            val expandingBreak = timelineBlocks(result.config, result.active, includeLeading = true)
                                                .filter { it.isBreak }.any {
                                                    it.displayHeight(density.fontScale) != (previousBreakHeights[it.stableKey(updatedKeys)] ?: 0.dp)
                                                }
                                            if (expandingBreak) breakExpansion.snapTo(0f)
                                            lessonKeys = updatedKeys
                                            session = result
                                            changingKeys = emptySet()
                                            cardMotion.snapTo(1f)
                                            if (expandingBreak) {
                                                withFrameNanos { }
                                                breakExpansion.animateTo(1f, tween(220, easing = TimelineInsertEasing))
                                            }
                                            previousBreakHeights = emptyMap()
                                            changingStructure = false
                                        }
                                    }
                                }
                                deletingBlock = null
                            })), config, { deletingBlock = null })
                }
                pickingBlock?.let { block ->
                    TimelineBlockPicker(block, session, sheetScene, config,
                        onDismiss = { pickingBlock = null }, onChange = { session = it; pickingBlock = null })
                }
                pickingPart?.let { part ->
                    TimelinePartStartPicker(part, session, sheetScene, config,
                        onDismiss = { pickingPart = null }, onChange = { session = it; pickingPart = null })
                }
            }
        }
    }
}

@Composable
private fun TimelineEditCard(
    block: TimelineBlock, dark: Boolean, enabled: Boolean, sizeProgress: () -> Float,
    resizeStartHeight: Dp?, resizeProgress: () -> Float,
    onPick: () -> Unit, onDelete: (() -> Unit)?, onResizeStarted: () -> Unit, onResizeFinished: () -> Unit,
    onResize: (Int) -> Int
) {
    val view = LocalView.current
    val resources = LocalContext.current.resources
    val title = block.displayTitle(resources)
    val density = LocalDensity.current
    val stepPx = with(density) { TimelineDragMinuteStep.toPx() }
    val latestResize by rememberUpdatedState(onResize)
    val latestMinutes by rememberUpdatedState(block.minutes)
    val latestStart by rememberUpdatedState(onResizeStarted)
    val latestFinish by rememberUpdatedState(onResizeFinished)
    var dragging by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (dragging) latestFinish() } }
    val surface = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 1f)
    val fill = lerp(surface, block.color, if (dragging) 0.34f else 0.24f)
    val durationColor = if (dark) lerp(block.color, Color.White, 0.32f)
        else lerp(block.color, Color.Black, 0.24f)
    val targetHeight = block.displayHeight(density.fontScale)
    val height = resizeStartHeight?.let { it + (targetHeight - it) * resizeProgress() } ?: targetHeight
    BoxWithConstraints(Modifier.fillMaxWidth().height(height).graphicsLayer {
        alpha = sizeProgress()
        scaleX = sizeProgress()
        scaleY = scaleX
    }) {
        val cardWidth = maxWidth
        Box(Modifier.fillMaxSize().clip(RoundedRectangle(24.dp))
            .background(fill)
            .clickable(enabled = enabled, onClickLabel = resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_select_period_time, title), onClick = onPick)) {
            Row(Modifier.fillMaxSize().padding(start = 22.dp, end = 24.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(title, fontWeight = if (block.isBreak) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = if (block.isBreak) 16.sp else 18.sp)
                    Text("${timelineMinuteText(block.start)} – ${timelineMinuteText(block.end)}", fontSize = if (block.isBreak) 12.sp else 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_minutes, block.minutes), color = durationColor,
                    fontSize = if (cardWidth < 300.dp) 24.sp else 28.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        if (onDelete != null) Box(
            Modifier.align(Alignment.TopStart).offset(x = (-5).dp, y = (-5).dp).size(48.dp)
                .semantics { contentDescription = resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_remove_period, title) }
                .clickable(enabled = enabled, interactionSource = null, indication = null, onClick = onDelete)
        ) {
            Box(Modifier.size(22.dp).clip(Capsule()).background(Color(0xFFE94955)), contentAlignment = Alignment.Center) {
                Box(Modifier.width(10.dp).height(2.dp).clip(Capsule()).background(Color.White))
            }
        }
        val cornerShape = remember(cardWidth, height) { CardResizeCornerShape(DpSize(cardWidth, height), 24.dp, 34.dp) }
        Box(Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(48.dp)
            .semantics {
                contentDescription = resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_adjust_period_duration, title)
                stateDescription = resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_minutes, block.minutes)
                customActions = listOf(
                    CustomAccessibilityAction(resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_increase_minute)) { latestResize(latestMinutes + 1); true },
                    CustomAccessibilityAction(resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_decrease_minute)) { latestResize(latestMinutes - 1); true }
                )
            }
            .pointerInput(enabled, block.key, stepPx) {
                if (!enabled) return@pointerInput
                var distance = 0f
                var initial = 0
                var lastRequested = 0
                var lastApplied = 0
                detectVerticalDragGestures(
                    onDragStart = { distance = 0f; initial = latestMinutes; lastRequested = initial; lastApplied = initial; dragging = true; latestStart() },
                    onDragEnd = { dragging = false; latestFinish() }, onDragCancel = { dragging = false; latestFinish() }
                ) { change, amount ->
                    change.consume()
                    distance += amount
                    val requested = initial + (distance / stepPx).roundToInt()
                    if (requested != lastRequested) {
                        lastRequested = requested
                        val applied = latestResize(requested)
                        if (applied != lastApplied) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            lastApplied = applied
                        }
                    }
                }
            }, contentAlignment = Alignment.BottomEnd) {
            Box(Modifier.size(34.dp).background(lerp(block.color, fill, if (dragging) 0f else 0.25f), cornerShape))
        }
    }
}

@Composable
private fun TimelineAddPeriodButton(
    backdrop: Backdrop?, enabled: Boolean, modifier: Modifier = Modifier,
    label: String? = null, onClick: () -> Unit
) {
    val resolvedLabel = label ?: stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_add_period)
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        DialogLiquidButton(backdrop, resolvedLabel, { if (enabled) onClick() }, role = DialogButtonRole.Confirm)
    }
}

@Composable
private fun TimelinePartDivider(
    part: PeriodDayPart, start: Int, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit
) {
    val color = MaterialTheme.colorScheme.onSurface
    val partLabel = stringResource(part.timelineLabelRes())
    SleepDownTimeSectionDivider(color, modifier, label = {
        Text(partLabel, style = MaterialTheme.typography.titleSmall, color = color, fontWeight = FontWeight.SemiBold)
    }, time = {
        Box(Modifier.heightIn(min = 48.dp).clickable(enabled = enabled, onClickLabel = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_adjust_part_start, partLabel), onClick = onClick),
            contentAlignment = Alignment.Center) {
            Text(timelineMinuteText(start), style = MaterialTheme.typography.labelMedium, color = TimelineCourseColor)
        }
    })
}

@Composable
private fun TimelinePartStartPicker(
    part: PeriodDayPart, session: PeriodTimelineSession, backdrop: Backdrop?, visualConfig: ScheduleConfigEntity,
    onDismiss: () -> Unit, onChange: (PeriodTimelineSession) -> Unit
) {
    val resources = LocalContext.current.resources
    val bounds = timelineFlexiblePartStartBounds(session.config, session.active, part) ?: return
    val original = timelinePartAnchorMinute(session.config, session.active, part)
    var selected by remember { mutableIntStateOf(original.coerceIn(bounds)) }
    var visible by remember { mutableStateOf(true) }
    var pending by remember { mutableStateOf<PeriodTimelineSession?>(null) }
    val partLabel = stringResource(part.timelineLabelRes())
    SleepDownPickerDialog(visible, stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_part_start_title, partLabel), { visible = false }, visualConfig,
        onDismissFinished = { pending?.let(onChange) ?: onDismiss() },
        bottomActions = {
            PeriodPickerActions(backdrop, visualConfig, onCancel = { visible = false }, onConfirm = {
                    pending = moveTimelinePartWithNeighbours(session, part, selected)
                    visible = false
            })
        },
        scrollableContent = true) {
        Column(verticalArrangement = Arrangement.spacedBy(SleepDownDesignTokens.QuickSheet.PickerContentSpacing)) {
            SettingsTimePickerContent(selected, bounds) { selected = it }
            val preview = remember(session, part, selected) { moveTimelinePartWithNeighbours(session, part, selected) }
            val movedParts = PeriodDayPart.entries.filter { section ->
                session.config.periodCount(section) > 0 &&
                    timelinePartAnchorMinute(session.config, session.active, section) !=
                    timelinePartAnchorMinute(preview.config, preview.active, section)
            }
            val movementHint = when (movedParts.size) {
                0 -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_start_unchanged)
                1 -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_shift_part, partLabel)
                else -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_shift_parts,
                    movedParts.joinToString(resources.getString(com.xiaomanjun.sleepdownschedule.R.string.ui_list_separator)) { resources.getString(it.timelineLabelRes()) })
            }
            Text(movementHint, modifier = Modifier.padding(horizontal = 16.dp), fontSize = 12.sp,
                color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.66f))

        }
    }
}

@Composable
private fun TimelineRatioRailSegment(color: Color, first: Boolean, last: Boolean, modifier: Modifier) {
    // Share the card's measured bounds. Bridge only the gap to another card; action rows carry no time.
    Canvas(modifier) {
        val radius = CornerRadius(7.dp.toPx())
        val halfGap = 6.dp.toPx()
        val outline = Path().apply {
            addRoundRect(RoundRect(
                left = size.width - 14.dp.toPx(), top = if (first) 0f else -halfGap,
                right = size.width, bottom = size.height + if (last) 0f else halfGap,
                topLeftCornerRadius = if (first) radius else CornerRadius.Zero,
                topRightCornerRadius = if (first) radius else CornerRadius.Zero,
                bottomLeftCornerRadius = if (last) radius else CornerRadius.Zero,
                bottomRightCornerRadius = if (last) radius else CornerRadius.Zero
            ))
        }
        drawPath(outline, color)
    }
}

private enum class TimelinePickerPage { DETAILS, START, DURATION }

@Composable
private fun TimelineBlockPicker(
    block: TimelineBlock, session: PeriodTimelineSession, backdrop: Backdrop?, visualConfig: ScheduleConfigEntity,
    onDismiss: () -> Unit, onChange: (PeriodTimelineSession) -> Unit
) {
    var candidate by remember { mutableStateOf(session) }
    var page by remember { mutableStateOf(if (block.isBreak) TimelinePickerPage.DURATION else TimelinePickerPage.DETAILS) }
    var selected by remember { mutableIntStateOf(block.minutes) }
    var visible by remember { mutableStateOf(true) }
    var pending by remember { mutableStateOf<PeriodTimelineSession?>(null) }
    val current = timelineBlocks(candidate.config, candidate.active, includeLeading = true)
        .firstOrNull { it.key == block.key } ?: block
    val firstLesson = !block.isBreak && block.period == candidate.config.periodRange(block.part).first
    val resources = LocalContext.current.resources
    val blockTitle = block.displayTitle(resources)
    val title = when (page) {
        TimelinePickerPage.DETAILS -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_edit_block, blockTitle)
        TimelinePickerPage.START -> stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_start_time)
        TimelinePickerPage.DURATION -> if (block.isBreak) stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_adjust_period_duration, blockTitle) else stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_duration)
    }
    SleepDownPickerDialog(visible, title,
        contentPadding = if (page == TimelinePickerPage.DETAILS) CouiPickerFormPadding else PaddingValues(0.dp),
        onDismissRequest = {
            if (page == TimelinePickerPage.DETAILS || block.isBreak) visible = false else page = TimelinePickerPage.DETAILS
        }, config = visualConfig,
        onDismissFinished = { pending?.let(onChange) ?: onDismiss() },
        scrollableContent = true,
        bottomActions = {
            val shown = page
            PeriodPickerActions(backdrop, visualConfig, onCancel = {
                    if (shown == TimelinePickerPage.DETAILS || block.isBreak) visible = false else page = TimelinePickerPage.DETAILS
                }, onConfirm = {
                    when (shown) {
                        TimelinePickerPage.DETAILS -> { pending = candidate; visible = false }
                        TimelinePickerPage.START -> {
                            candidate = shiftTimelineFirstLesson(candidate, block.part, selected)
                            page = TimelinePickerPage.DETAILS
                        }
                        TimelinePickerPage.DURATION -> {
                            candidate = resizeTimelineEntry(candidate, current, selected)
                            if (block.isBreak) { pending = candidate; visible = false } else page = TimelinePickerPage.DETAILS
                        }
                    }
                })
        },
        contentTransitionKey = page,
        contentForState = { displayed ->
            val shown = displayed as TimelinePickerPage
            Column(verticalArrangement = Arrangement.spacedBy(SleepDownDesignTokens.QuickSheet.PickerContentSpacing)) {
                when (shown) {
                    TimelinePickerPage.DETAILS -> Column {
                        SettingsPickerValueRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_start_time), timelineMinuteText(current.start), enabled = firstLesson, onClick = {
                            selected = current.start; page = TimelinePickerPage.START
                        })
                        SettingsPickerValueRow(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_duration), stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_minutes, current.minutes), onClick = {
                            selected = current.minutes; page = TimelinePickerPage.DURATION
                        })
                        Text(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_end_time_hint, timelineMinuteText(current.end)),
                            color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.66f), fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                    TimelinePickerPage.START -> {
                        val bounds = timelineFirstLessonStartBounds(candidate.config, candidate.active, block.part)
                            ?: current.start..current.start
                        SettingsTimePickerContent(selected, bounds) { selected = it }
                        Text(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_start_time_hint, timelineMinuteText(bounds.first)),
                            modifier = Modifier.padding(horizontal = 16.dp),
                            fontSize = 12.sp, color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.66f))
                    }
                    TimelinePickerPage.DURATION -> {
                        val maximumSession = resizeTimelineEntry(candidate, current, LastMinuteOfDay)
                        val maximum = timelineBlocks(maximumSession.config, maximumSession.active, includeLeading = true)
                            .firstOrNull { it.key == block.key }?.minutes ?: current.minutes
                        // 0 keeps the break absent so two lessons stay back to back.
                        val minimum = if (block.isBreak) 0 else minimumTimelineLessonMinutes(candidate.config, candidate.active, block.period)
                        SettingsMinutePickerContent(selected, { selected = it }, minimum..maxOf(minimum, maximum))
                    }
                }

            }
        }
    ) {}
}
