package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.R
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CouiPickerFormPadding
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import com.xiaomanjun.sleepdownschedule.ui.settings.LiquidOptionTabs
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDatePickerContent
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsPickerValueRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseScheduleDate
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import java.time.LocalDate

internal data class AdjustmentDraft(
    val date: String,
    val rest: Boolean,
    val source: String,
    val originalDate: String? = null,
    val label: String = "",
    val allDayPlaceholder: Boolean = false,
)

private enum class AdjustmentPickerPage { Details, TargetDate, SourceDate }

@Composable
internal fun HolidayYearDialog(
    show: Boolean,
    initialYear: Int,
    config: ScheduleConfigEntity,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onFetch: (Int) -> Unit,
) {
    var year by remember { mutableIntStateOf(initialYear) }
    val resources = LocalContext.current.resources
    SleepDownPickerDialog(
        show = show,
        title = stringResource(R.string.adjustments_fetch),
        message = stringResource(R.string.adjustments_year_dialog_message),
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        config = config,
        actions = listOf(
            LiquidAlertAction(stringResource(R.string.ui_cancel), LiquidAlertActionStyle.Cancel, onClick = onDismiss),
            LiquidAlertAction(stringResource(R.string.adjustments_fetch_action), LiquidAlertActionStyle.Primary) { onFetch(year) },
        ),
    ) {
        PeriodQuickSingleWheel(year, { year = it }, 2000..2100, { resources.getString(R.string.adjustments_year_wheel, it) })
    }
}

@Composable
internal fun AdjustmentEditorDialog(
    show: Boolean,
    saving: Boolean,
    draft: AdjustmentDraft,
    error: String?,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onDraftChange: (AdjustmentDraft) -> Unit,
    coursePreview: (String) -> String,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val targetDate = LocalDate.parse(draft.date)
    var page by remember { mutableStateOf(AdjustmentPickerPage.Details) }
    var selectedDate by remember { mutableStateOf(targetDate) }

    fun openDate(destination: AdjustmentPickerPage) {
        selectedDate = if (destination == AdjustmentPickerPage.SourceDate)
            parseScheduleDate(draft.source) ?: targetDate else targetDate
        page = destination
    }
    fun backToForm() { page = AdjustmentPickerPage.Details }

    val form = page == AdjustmentPickerPage.Details
    SleepDownPickerDialog(
        show = show,
        title = stringResource(
            when (page) {
                AdjustmentPickerPage.Details -> if (draft.originalDate == null) R.string.adjustments_add else R.string.adjustments_edit_title
                AdjustmentPickerPage.TargetDate -> R.string.adjustments_target_date
                AdjustmentPickerPage.SourceDate -> R.string.adjustments_source_date
            }
        ),
        onDismissRequest = { if (!saving) { if (form) onCancel() else backToForm() } },
        onDismissFinished = onDismissFinished,
        config = config,
        contentPadding = if (form) CouiPickerFormPadding else PaddingValues(0.dp),
        contentTransitionKey = page,
        scrollableContent = true,
        smoothContentResize = true,
        actions = listOf(
            LiquidAlertAction(stringResource(if (form) R.string.ui_cancel else R.string.ui_back), LiquidAlertActionStyle.Cancel, enabled = !saving) {
                if (form) onCancel() else backToForm()
            },
            LiquidAlertAction(stringResource(if (form) R.string.ui_confirm else R.string.adjustments_use_date), LiquidAlertActionStyle.Primary, enabled = !saving) {
                if (form) onSave() else {
                    val date = selectedDate.toString()
                    onDraftChange(if (page == AdjustmentPickerPage.TargetDate) draft.copy(date = date)
                        else draft.copy(source = date))
                    backToForm()
                }
            },
        ),
        contentForState = { visiblePage ->
            if (visiblePage == AdjustmentPickerPage.Details) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        LiquidOptionTabs(
                            selectedIndex = if (draft.rest) 0 else 1,
                            labels = listOf(
                                stringResource(R.string.adjustments_type_rest),
                                stringResource(R.string.adjustments_type_makeup)
                            ),
                            backdrop = backdrop,
                            config = config,
                            width = maxWidth,
                            followAppTheme = true,
                            onSelected = { if (!saving) onDraftChange(draft.copy(rest = it == 0)) },
                        )
                    }
                    SettingsGroup(backdrop = null, config = config, topSpacing = 0.dp) {
                        SettingsPickerValueRow(stringResource(R.string.adjustments_target_date), adjustmentDateLabel(targetDate),
                            onClick = { openDate(AdjustmentPickerPage.TargetDate) }, enabled = !saving)
                        if (draft.rest) {
                            SettingsToggleRow(
                                stringResource(R.string.adjustments_all_day_placeholder),
                                stringResource(R.string.adjustments_all_day_placeholder_summary),
                                draft.allDayPlaceholder, backdrop, enabled = !saving) {
                                onDraftChange(draft.copy(allDayPlaceholder = it))
                            }
                        } else {
                            val source = parseScheduleDate(draft.source)
                            SettingsPickerValueRow(
                                stringResource(R.string.adjustments_source_date),
                                source?.let(::adjustmentDateLabel) ?: stringResource(R.string.adjustments_please_select),
                                onClick = { openDate(AdjustmentPickerPage.SourceDate) }, enabled = !saving)
                            if (source != null) {
                                SettingsDivider()
                                SettingsInfoRow(stringResource(R.string.adjustments_makeup_preview), coursePreview(draft.source))
                            }
                        }
                    }
                    error?.let {
                        Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                SettingsDatePickerContent(
                    year = selectedDate.year,
                    month = selectedDate.monthValue,
                    day = selectedDate.dayOfMonth,
                    onYearChange = { selectedDate = selectedDate.withYear(it) },
                    onMonthChange = { selectedDate = selectedDate.withMonth(it) },
                    onDayChange = { selectedDate = selectedDate.withDayOfMonth(it.coerceAtMost(selectedDate.lengthOfMonth())) },
                )
            }
        },
        content = {},
    )
}
