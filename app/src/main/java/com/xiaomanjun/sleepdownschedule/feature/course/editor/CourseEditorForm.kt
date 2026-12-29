package com.xiaomanjun.sleepdownschedule.feature.course.editor

import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.core.locale.daysLabel
import com.xiaomanjun.sleepdownschedule.core.locale.weeksLabel
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseEndTime
import com.xiaomanjun.sleepdownschedule.ui.time.rememberCurrentMinute
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.xiaomanjun.sleepdownschedule.ui.interaction.SleepDownLazyColumn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ControlSegments
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogButtonRole
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogLiquidButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SegmentControlRequest
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalControlDialogSurface
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialForeground
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassCombinedBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.appPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardAllowsCustomOverrides
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardBaseColor
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasCustomTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekStartDate
import java.time.temporal.ChronoUnit

private val TodoReminderLeadOptions: List<Int?> = listOf(null, 0, 5, 10, 15, 20, 30, 45, 60, 90, 120)

@Composable
internal fun CourseEditorFormPage(
    course: CourseEntity?,
    title: String,
    groupedCourses: List<CourseEntity>,
    contextMessage: String?,
    draft: CourseEditorDraft,
    onDraftChange: (CourseEditorDraft) -> Unit,
    periodValues: List<Int>,
    periods: List<PeriodEntity>,
    totalWeeks: Int,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    error: String?,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
    onOpenPicker: (CourseEditorPickerRequest) -> Unit,
    onOpenColorPicker: () -> Unit,
    pageCount: Int,
    allowTypeSwitch: Boolean = false,
    rowEntrance: (Int) -> Float = { _ -> 1f },
) {
    val strings = LocalContext.current.resources
    val selectedBells = periods
    val selectedValues = selectedBells.map { it.periodIndex }
    // This form lives on the wallpaper-sampling CourseGlassCard. Its complete foreground domain
    // must follow the glass contrast decision; appPanelForegroundColor follows the app theme and
    // produced black row labels on a dark sampled card while values/icons stayed light.
    val materialForeground = LocalNativeMaterialForeground.current
    val editorContentColor = if (materialForeground != ComposeColor.Unspecified) {
        materialForeground
    } else if (LocalControlDialogSurface.current) {
        appPanelForegroundColor(config)
    } else if (backdrop != null) {
        LocalAdaptiveGlass.current.contentColor
    } else {
        glassForegroundColor(config)
    }
    val courseAccentColor = courseCardBaseColor(config, course?.copy(customColorArgb = draft.customColorArgb))
    val latestDraft by rememberUpdatedState(draft)
    @Composable
    fun textCard(
        field: CourseField,
        value: String,
        labelOverride: Int? = null,
        emptyErrorOverride: Int? = null,
        update: CourseEditorDraft.(String) -> CourseEditorDraft,
    ) {
        CourseTextCard(
            field = field,
            value = value,
            onOpenPicker = onOpenPicker,
            labelOverride = labelOverride,
            emptyErrorOverride = emptyErrorOverride,
        ) { onDraftChange(latestDraft.update(it)) }
    }
    val formBodyBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "course-editor-form-body"
    )
    val headerBackdrop = backdrop?.let {
        rememberGlassCombinedBackdrop(it, formBodyBackdrop)
    } ?: formBodyBackdrop
    // Only the scrolling fields produce this layer. The fixed header consumes it as a
    // later sibling, composited over the actual dialog shell, never the home timetable.
    // Row timing/easing is owned by the overlay; apply it once as an upward popup.
    // Other callers default to 1f and remain stationary.
    val rowEntranceDensity = LocalDensity.current
    fun Modifier.courseEditorFormRowEntrance(index: Int): Modifier = graphicsLayer {
        val p = rowEntrance(index).coerceIn(0f, 1f)
        alpha = p
        scaleX = 0.86f + 0.14f * p
        scaleY = 0.86f + 0.14f * p
        translationY = (1f - p) * with(rowEntranceDensity) { 32.dp.toPx() }
    }
    CompositionLocalProvider(
        LocalContentColor provides editorContentColor,
        LocalCourseEditorAccent provides courseAccentColor
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
    SleepDownLazyColumn(
        // The page owns its draft. Only the active field dialog mounts an editor.
        modifier = Modifier
            .fillMaxSize()
            .glassBackdropProducer(formBodyBackdrop),
        contentPadding = PaddingValues(
                // The title/actions live above the scrolling form. Reserve their full glass band so
                // the first field never slides under a moving header.
                top = 76.dp,
                bottom = when {
                    pageCount > 1 -> 52.dp
                    course == null -> 32.dp
                    else -> 16.dp
                }
            ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (contextMessage != null) {
            item(key = "context", contentType = "context") {
                Text(
                    text = contextMessage,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).courseEditorFormRowEntrance(0),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.82f)
                )
            }
        }
        if (course != null && pageCount > 1) {
            item(key = "summary", contentType = "summary") {
                Text(
                        listOfNotNull(
                            course.teacher,
                            course.location,
                            strings.daysLabel(groupedCourses.map(CourseEntity::weekday)),
                            if (course.hasCustomTime()) courseTimeLabel(course, periods)
                            else course.periods.takeIf { it.isNotEmpty() }?.let { strings.getString(R.string.course_range, it.min(), it.max()) }
                        ).joinToString(" · "),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).courseEditorFormRowEntrance(1),
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalContentColor.current.copy(alpha = 0.68f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
            }
        }
        if (allowTypeSwitch) {
            item(key = "item-type", contentType = "segment") {
                val editorDark = editorContentColor.luminance() > 0.5f
                val types = listOf(CourseItemType.COURSE, CourseItemType.EXAM, CourseItemType.TODO)
                ControlSegments(
                    SegmentControlRequest(
                        labels = listOf(
                            stringResource(R.string.course_add_tab_course),
                            stringResource(R.string.course_add_tab_exam),
                            stringResource(R.string.course_add_tab_todo),
                        ),
                        selected = types.indexOf(draft.itemType).coerceAtLeast(0),
                        onSelected = { idx ->
                            val targetType = types[idx]
                            if (draft.itemType != targetType) {
                                onDraftChange(latestDraft.copy(itemType = targetType))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .courseEditorFormRowEntrance(1),
                        dark = editorDark,
                        height = 38.dp,
                        backdrop = backdrop,
                    )
                )
            }
        }
        item(key = "information", contentType = "section") {
            val isTodo = draft.itemType == CourseItemType.TODO
            val isExam = draft.itemType == CourseItemType.EXAM
            val nameLabelOverride = when {
                isTodo -> R.string.course_todo_title
                isExam -> R.string.course_exam_title
                else -> null
            }
            val nameEmptyErrorOverride = when {
                isTodo -> R.string.course_todo_empty
                isExam -> R.string.course_exam_empty
                else -> null
            }
            val colorLabelOverride = when {
                isTodo -> R.string.course_todo_color
                isExam -> R.string.course_exam_color
                else -> null
            }
            val colorCard: (@Composable () -> Unit)? = if (courseCardAllowsCustomOverrides(config)) {
                {
                    val preview = draft.customColorArgb?.let { ComposeColor(it.toInt()) }
                        ?: courseCardBaseColor(config, course?.copy(customColorArgb = null))
                    CourseEditorCard(
                        field = CourseField.ColorPicker,
                        value = strings.getString(if (draft.customColorArgb == null)
                            R.string.course_automatic else R.string.course_custom),
                        swatch = preview,
                        labelOverride = colorLabelOverride,
                        onClick = onOpenColorPicker,
                    )
                }
            } else null
            val infoTitleRes = when {
                isExam -> R.string.course_exam_info
                isTodo -> R.string.course_todo_info
                else -> R.string.course_management_info
            }
            val locationLabelOverride = if (isExam) R.string.course_exam_location else null
            CourseEditorSection(
                infoTitleRes, config, backdrop,
                modifier = Modifier.courseEditorFormRowEntrance(2),
            ) {
                if (isTodo || isExam) {
                    CourseCardRow(
                        first = {
                            textCard(
                                CourseField.Name,
                                draft.name,
                                labelOverride = nameLabelOverride,
                                emptyErrorOverride = nameEmptyErrorOverride,
                            ) { copy(name = it) }
                        },
                        second = { textCard(CourseField.Location, draft.location, labelOverride = locationLabelOverride) { copy(location = it) } },
                    )
                    CourseCardRow(
                        dividerAbove = true,
                        first = { textCard(CourseField.Note, draft.note) { copy(note = it) } },
                        second = colorCard,
                    )
                } else {
                    CourseCardRow(
                        first = { textCard(CourseField.Name, draft.name) { copy(name = it) } },
                        second = { textCard(CourseField.Teacher, draft.teacher) { copy(teacher = it) } },
                    )
                    CourseCardRow(
                        dividerAbove = true,
                        first = { textCard(CourseField.Location, draft.location) { copy(location = it) } },
                        second = { textCard(CourseField.Credit, draft.credit) { copy(credit = it) } },
                    )
                    CourseCardRow(
                        dividerAbove = true,
                        first = { textCard(CourseField.Note, draft.note) { copy(note = it) } },
                        second = colorCard,
                    )
                }
            }
        }
        item(key = "schedule", contentType = "section") {
            val isExam = draft.itemType == CourseItemType.EXAM
            val isTodo = draft.itemType == CourseItemType.TODO
            val scheduleTitleRes = when {
                isExam -> R.string.course_exam_time
                isTodo -> R.string.course_todo_time
                else -> R.string.ui_class_time
            }
            val examDate = if (isExam && draft.weeks.size == 1 && draft.weekdays.size == 1) {
                val week = draft.weeks.first()
                val day = draft.weekdays.first()
                runCatching { scheduleWeekStartDate(config, week).plusDays((day - 1).toLong()) }.getOrNull()
            } else null
            val examStatusValue = examDate?.let { targetDate ->
                val now by rememberCurrentMinute()
                val days = ChronoUnit.DAYS.between(now.toLocalDate(), targetDate).toInt()
                val end = remember(draft, course, periods, periodValues) {
                    draft.toCourses(listOfNotNull(course), selectedValues.ifEmpty { periodValues }, false)
                        .firstOrNull()?.let { courseEndTime(it, periods) }
                }
                when {
                    days < 0 || (days == 0 && end != null && now.toLocalTime() >= end) ->
                        strings.getString(R.string.course_exam_status_past)
                    days == 0 -> strings.getString(R.string.course_exam_status_today)
                    days == 1 -> strings.getString(R.string.course_exam_status_tomorrow)
                    else -> strings.getString(R.string.course_exam_status_in_days, days)
                }
            }
            val weekdayDisplay = if (examDate != null) {
                "$examDate · ${strings.weekdayName(draft.weekdays.first())}"
            } else {
                draft.weekdays.sorted()
                    .joinToString(strings.getString(R.string.list_separator)) { strings.weekdayName(it) }
                    .ifEmpty { strings.getString(R.string.course_choose_weekday) }
            }
            CourseEditorSection(
                scheduleTitleRes, config, backdrop,
                modifier = Modifier.courseEditorFormRowEntrance(3),
                message = course?.timingReviewReason ?: course?.arrangementProjection?.reviewReason,
            ) {
                CourseCardRow(first = {
                    DialogMultiGridSelector(
                        field = CourseField.Weekday,
                        values = (1..7).toList(),
                        selected = draft.weekdays,
                        displayValue = weekdayDisplay,
                        preferredColumns = 7,
                        onSelected = { onDraftChange(draft.copy(weekdays = it)) },
                        onOpenPicker = onOpenPicker,
                        labelOverride = if (isExam) R.string.course_exam_date else null,
                    ) { strings.weekdayName(it) }
                }, second = {
                    DialogPeriodSelector(
                        values = selectedValues.ifEmpty { periodValues },
                        periods = selectedBells,
                        start = draft.periodStart,
                        end = draft.periodEnd,
                        customStartTime = draft.customStartTime,
                        customEndTime = draft.customEndTime,
                        customPeriodTimes = draft.customPeriodTimes,
                        selectedPeriodIndices = if (draft.customLessonTimesEdited) {
                            parseCoursePeriodTimes(draft.customPeriodTimes).map { it.index }
                        } else course?.periods?.takeIf {
                            !draft.periodRangeEdited &&
                            it.minOrNull() == draft.periodStart && it.maxOrNull() == draft.periodEnd
                        } ?: periodValues.filter { it in draft.periodStart..draft.periodEnd },
                        onRangeSelected = { start, end ->
                            onDraftChange(
                                draft.copy(
                                    periodStart = start,
                                    periodEnd = end,
                                    customStartTime = null,
                                    customEndTime = null,
                                    customPeriodTimes = null,
                                    customLessonTimesEdited = false,
                                    independentPeriodSchemeId = null,
                                    periodRangeEdited = true,
                                    timingSelectionEdited = true
                                )
                            )
                        },
                        onCustomTimeSelected = { startTime, endTime ->
                            onDraftChange(
                                draft.copy(
                                    customStartTime = startTime,
                                    customEndTime = endTime,
                                    customPeriodTimes = null,
                                    customLessonTimesEdited = false,
                                    independentPeriodSchemeId = null,
                                    timingSelectionEdited = true
                                )
                            )
                        },
                        onLessonTimesSelected = { times ->
                            onDraftChange(draft.copy(
                                periodStart = times.first().index,
                                periodEnd = times.last().index,
                                customStartTime = times.first().start.toString(),
                                customEndTime = times.last().end.toString(),
                                customPeriodTimes = encodeCoursePeriodTimes(times),
                                customLessonTimesEdited = true,
                                independentPeriodSchemeId = null,
                                timingSelectionEdited = true
                            ))
                        },
                        onOpenPicker = onOpenPicker,
                        labelOverride = when {
                            isExam -> R.string.course_exam_clock
                            isTodo -> R.string.course_todo_clock
                            else -> null
                        },
                    ) { strings.getString(R.string.course_period, it) }
                })
                CourseCardRow(dividerAbove = true, first = {
                    DialogMultiGridSelector(
                        field = CourseField.Weeks,
                        values = ((1..totalWeeks).toList() + draft.weeks).distinct().sorted(),
                        selected = draft.weeks,
                        displayValue = strings.weeksLabel(draft.weeks.toList()),
                        preferredColumns = 5,
                        onSelected = {
                            val mode = inferCourseWeekSelectionMode(it)
                            onDraftChange(draft.copy(weeks = it, parity = mode.toWeekParity()))
                        },
                        onOpenPicker = onOpenPicker,
                        labelOverride = if (isExam) R.string.course_exam_weeks else null,
                    ) { it.toString() }
                }, second = if (isExam) {
                    examStatusValue?.let { status ->
                        {
                            CourseEditorCard(
                                field = CourseField.Parity,
                                value = status,
                                enabled = false,
                                labelOverride = R.string.course_exam_status,
                                onClick = {},
                            )
                        }
                    }
                } else {
                    {
                        DialogSingleWheelSelector(
                            field = CourseField.Parity,
                            values = CourseWeekSelectionMode.entries,
                            selected = inferCourseWeekSelectionMode(draft.weeks),
                            onSelected = { mode ->
                                val weeks = weeksForCourseWeekSelectionMode(mode, draft.weeks, totalWeeks)
                                onDraftChange(draft.copy(weeks = weeks, parity = mode.toWeekParity()))
                            },
                            onOpenPicker = onOpenPicker,
                        ) { strings.getString(courseWeekSelectionModeLabel(it)) }
                    }
                })
                if (isTodo) {
                    val leadOptions = remember(draft.reminderLeadMinutes) {
                        (TodoReminderLeadOptions + draft.reminderLeadMinutes).distinct()
                    }
                    CourseCardRow(
                        dividerAbove = true,
                        first = {
                            CourseEditorSwitchCard(
                                field = CourseField.Reminder,
                                checked = draft.reminderEnabled,
                                subtitle = strings.getString(
                                    if (draft.reminderEnabled) R.string.course_todo_reminder_on_summary
                                    else R.string.course_todo_reminder_off_summary
                                ),
                                backdrop = backdrop,
                                onCheckedChange = { enabled ->
                                    onDraftChange(latestDraft.copy(reminderEnabled = enabled))
                                },
                            )
                        },
                    )
                    CourseCardRow(
                        dividerAbove = true,
                        first = {
                            DialogSingleWheelSelector(
                                field = CourseField.ReminderLead,
                                values = leadOptions,
                                selected = draft.reminderLeadMinutes,
                                enabled = draft.reminderEnabled,
                                onSelected = { minutes ->
                                    onDraftChange(latestDraft.copy(reminderLeadMinutes = minutes))
                                },
                                onOpenPicker = onOpenPicker,
                            ) { minutes ->
                                when {
                                    minutes == null -> strings.getString(
                                        R.string.course_todo_reminder_follow_default,
                                        config.notificationLeadMinutes,
                                    )
                                    minutes == 0 -> strings.getString(R.string.course_todo_reminder_on_time)
                                    minutes % 60 == 0 -> strings.getString(
                                        R.string.course_todo_reminder_before_hours,
                                        minutes / 60,
                                    )
                                    else -> strings.getString(
                                        R.string.course_todo_reminder_before_minutes,
                                        minutes,
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
        if (draft.weeks.any { it > totalWeeks }) {
            item(key = "weeks-outside-term", contentType = "context") {
                Text(
                    text = strings.getString(R.string.course_outside_term, totalWeeks,
                            strings.weeksLabel(draft.weeks.filter { it > totalWeeks })),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.82f)
                )
            }
        }
        if (onDelete != null) {
            val deleteLabelRes = when (draft.itemType) {
                CourseItemType.TODO -> R.string.course_delete_todo
                CourseItemType.EXAM -> R.string.course_delete_exam
                CourseItemType.COURSE -> R.string.course_delete
            }
            item(key = "delete", contentType = "action") {
                Box(Modifier.padding(horizontal = 16.dp).courseEditorFormRowEntrance(4)) {
                    DialogLiquidButton(
                        backdrop = backdrop,
                        label = strings.getString(deleteLabelRes),
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth(),
                        role = DialogButtonRole.Cancel,
                        destructiveFilled = true,
                        blurRadius = 8.dp
                    )
                }
            }
        }
        error?.let { message ->
            item(key = "error", contentType = "error") {
                Text(message, modifier = Modifier.padding(horizontal = 16.dp).courseEditorFormRowEntrance(5), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    CourseEditorFixedHeader(
        title = title,
        backdrop = backdrop,
        gradientBackdrop = headerBackdrop,
        config = config,
        onCancel = onCancel,
        onSave = onSave,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .zIndex(8f),
        contentModifier = Modifier.courseEditorFormRowEntrance(0)
    )
    }
    }
}
