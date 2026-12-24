package com.xiaomanjun.sleepdownschedule.feature.course.editor

import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.core.locale.daysLabel
import com.xiaomanjun.sleepdownschedule.core.locale.weeksLabel
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.SleepDownLazyColumn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogButtonRole
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogLiquidButton
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalControlDialogSurface
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialForeground
import com.xiaomanjun.sleepdownschedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassCombinedBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.appPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardAllowsCustomOverrides
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardBaseColor
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.hasCustomTime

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
    fun textCard(field: CourseField, value: String, update: CourseEditorDraft.(String) -> CourseEditorDraft) {
        CourseTextCard(field, value, onOpenPicker) { onDraftChange(latestDraft.update(it)) }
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
        item(key = "information", contentType = "section") {
            CourseEditorSection(
                R.string.course_management_info, config, backdrop,
                modifier = Modifier.courseEditorFormRowEntrance(2),
            ) {
                CourseCardRow(
                    first = { textCard(CourseField.Name, draft.name) { copy(name = it) } },
                    second = { textCard(CourseField.Teacher, draft.teacher) { copy(teacher = it) } })
                CourseCardRow(dividerAbove = true,
                    first = { textCard(CourseField.Location, draft.location) { copy(location = it) } },
                    second = { textCard(CourseField.Credit, draft.credit) { copy(credit = it) } })
                CourseCardRow(dividerAbove = true,
                    first = { textCard(CourseField.Note, draft.note) { copy(note = it) } },
                    second = if (courseCardAllowsCustomOverrides(config)) {
                        {
                            val preview = draft.customColorArgb?.let { ComposeColor(it.toInt()) }
                                ?: courseCardBaseColor(config, course?.copy(customColorArgb = null))
                            CourseEditorCard(
                                field = CourseField.ColorPicker,
                                value = strings.getString(if (draft.customColorArgb == null)
                                    R.string.course_automatic else R.string.course_custom),
                                swatch = preview,
                                onClick = onOpenColorPicker,
                            )
                        }
                    } else null)
            }
        }
        item(key = "schedule", contentType = "section") {
            CourseEditorSection(
                R.string.ui_class_time, config, backdrop,
                modifier = Modifier.courseEditorFormRowEntrance(3),
                message = course?.timingReviewReason ?: course?.arrangementProjection?.reviewReason,
            ) {
                CourseCardRow(first = {
                    DialogMultiGridSelector(
                        field = CourseField.Weekday,
                        values = (1..7).toList(),
                        selected = draft.weekdays,
                        displayValue = draft.weekdays.sorted()
                            .joinToString(strings.getString(R.string.list_separator)) { strings.weekdayName(it) }
                            .ifEmpty { strings.getString(R.string.course_choose_weekday) },
                        preferredColumns = 7,
                        onSelected = { onDraftChange(draft.copy(weekdays = it)) },
                        onOpenPicker = onOpenPicker,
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
                    ) { it.toString() }
                }, second = {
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
                })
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
            item(key = "delete", contentType = "action") {
                Box(Modifier.padding(horizontal = 16.dp).courseEditorFormRowEntrance(4)) {
                    DialogLiquidButton(
                        backdrop = backdrop,
                        label = strings.getString(R.string.course_delete),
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
