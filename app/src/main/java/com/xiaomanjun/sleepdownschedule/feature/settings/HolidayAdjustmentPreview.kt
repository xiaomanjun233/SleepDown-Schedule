package com.xiaomanjun.sleepdownschedule.feature.settings

import android.content.res.Resources
import android.os.Build
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.designsystem.centeredDialogSceneProducer
import com.xiaomanjun.sleepdownschedule.ui.designsystem.rememberCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalCouiLiquidMaterial
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDatePickerRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsEditorSheetToolbar
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseScheduleDate
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import java.time.LocalDate

internal data class HolidayAdjustmentPreview(
    val year: Int,
    val reviews: List<HolidayReview>,
    val alreadyAdded: List<HolidayPlan>,
    val existingDates: Set<String>,
) {
    fun selectedDates(): Set<String> = buildSet {
        reviews.forEach { review ->
            if (review.restSelected) review.plan.restDates.forEach { add(it.toString()) }
            review.makeups.filter { it.selected }.forEach { add(it.date.toString()) }
        }
    }
}

internal data class HolidayReview(
    val plan: HolidayPlan,
    val restSelected: Boolean,
    val makeups: List<MakeupReview>,
)

internal data class MakeupReview(val date: LocalDate, val source: String, val selected: Boolean)

@Composable
internal fun HolidayAdjustmentPreviewSheet(
    visible: Boolean,
    saving: Boolean,
    preview: HolidayAdjustmentPreview,
    config: ScheduleConfigEntity,
    selectedCount: Int,
    replacementCount: Int,
    error: String?,
    coursePreview: (String) -> String,
    onRestSelection: (Int, Boolean) -> Unit,
    onMakeupSelection: (Int, Int, Boolean) -> Unit,
    onMakeupSource: (Int, Int, String) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val dark = appUsesDarkTheme(config)
    val backdrop = rememberCouiWindowBackdrop()
    val material = if (Build.VERSION.SDK_INT >= 33 && backdrop != null &&
        LocalCouiMaterialEnabled.current && !LocalCouiLiquidMaterial.current
    ) CouiSheetDefaults.material(dark) else null
    val viewport = if (LocalConfiguration.current.smallestScreenWidthDp >= 600) Modifier.fillMaxWidth()
        else Modifier.fillMaxSize()
    val sheetVisibleState = remember { mutableStateOf(visible) }
    SideEffect { if (sheetVisibleState.value != visible) sheetVisibleState.value = visible }
    BottomSheet(
        visible = sheetVisibleState,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        dismissDescription = stringResource(R.string.adjustments_preview_dismiss_desc),
        dark = dark,
        draggable = !saving,
        showDragHandle = false,
        scrollableContent = false,
        colors = CouiSheetDefaults.colors(dark).copy(surface = settingsPageBackground(config)),
        material = material,
        backdrop = backdrop,
        themeTint = Color.Transparent,
        isolateContent = false,
    ) {
        val sheetScene = rememberCenteredDialogSceneBackdrop("holiday-adjustment-preview")
        val pageColor = settingsPageBackground(config)
        val underlay = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "holiday-preview-content") {
            drawRect(pageColor)
            drawContent()
        }
        val density = LocalDensity.current
        var toolbarHeight by remember { mutableIntStateOf(0) }
        val topPadding = if (toolbarHeight > 0) with(density) { toolbarHeight.toDp() }
            else CouiSheetDefaults.toolbarTopSpacing + CouiSheetDefaults.toolbarHeight
        Box(viewport.centeredDialogSceneProducer(sheetScene)) {
            CompositionLocalProvider(
                LocalCenteredDialogSceneBackdrop provides sheetScene,
                LocalSettingsPopupBackdrop provides sheetScene,
            ) {
                SleepDownSecondaryPageList(
                    modifier = viewport.glassBackdropProducer(underlay),
                    contentTopPadding = topPadding + 4.dp,
                    contentBottomPadding = 16.dp,
                ) {
                    error?.let { message -> item("preview-error") {
                        Text(message, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    } }
                    holidayAdjustmentPreviewItems(preview, config, sheetScene, selectedCount, replacementCount,
                        visible && !saving, coursePreview,
                        onRestSelection, onMakeupSelection, onMakeupSource)
                }
            }
            Box(Modifier.fillMaxWidth().onSizeChanged { toolbarHeight = it.height }) {
                SettingsEditorSheetToolbar(
                    title = stringResource(R.string.adjustments_preview_title), dark = dark, backdrop = underlay,
                    enabled = visible && !saving, onCancel = onDismiss,
                    actionLabel = stringResource(R.string.adjustments_preview_apply), onAction = onApply, actionEnabled = selectedCount > 0,
                )
            }
        }
    }
}

private fun LazyListScope.holidayAdjustmentPreviewItems(
    preview: HolidayAdjustmentPreview,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    selectedCount: Int,
    replacementCount: Int,
    enabled: Boolean,
    coursePreview: (String) -> String,
    onRestSelection: (Int, Boolean) -> Unit,
    onMakeupSelection: (Int, Int, Boolean) -> Unit,
    onMakeupSource: (Int, Int, String) -> Unit,
) {
    item("preview-summary") {
        val resources = LocalContext.current.resources
        SettingsGroup(backdrop, config) {
            val summary = buildString {
                append(resources.getString(R.string.adjustments_preview_selected_days, selectedCount))
                if (replacementCount > 0) append(resources.getString(R.string.adjustments_preview_replace_days, replacementCount))
                append('\n')
                append(resources.getString(R.string.adjustments_preview_verify_hint))
            }
            SettingsInfoRow(stringResource(R.string.adjustments_preview_year_title, preview.year), summary)
        }
    }
    preview.reviews.forEachIndexed { planIndex, review ->
        item("holiday-$planIndex") {
            val resources = LocalContext.current.resources
            GlassPreferenceSection(review.plan.name) {
                SettingsGroup(backdrop, config) {
                    val rests = review.plan.restDates
                    if (rests.isNotEmpty()) {
                        SettingsToggleRow(
                            title = stringResource(R.string.adjustments_preview_rest_days, rests.size),
                            subtitle = adjustmentDateRange(resources, rests),
                            checked = review.restSelected,
                            backdrop = backdrop,
                            enabled = enabled,
                            onCheckedChange = { onRestSelection(planIndex, it) },
                        )
                    }
                    review.makeups.forEachIndexed { makeupIndex, makeup ->
                        if (rests.isNotEmpty() || makeupIndex > 0) SettingsDivider()
                        val source = parseScheduleDate(makeup.source)
                        SettingsToggleRow(
                            title = stringResource(R.string.adjustments_preview_makeup_date, adjustmentDateLabel(makeup.date)),
                            subtitle = when {
                                source == null -> stringResource(R.string.adjustments_preview_source_pending)
                                makeup.selected -> coursePreview(makeup.source).substringBefore('\n')
                                else -> stringResource(R.string.adjustments_makeup_source_label, adjustmentDateLabel(source))
                            },
                            checked = makeup.selected,
                            backdrop = backdrop,
                            enabled = enabled,
                            onCheckedChange = { onMakeupSelection(planIndex, makeupIndex, it) },
                        )
                        if (makeup.selected) {
                            SettingsDatePickerRow(
                                title = stringResource(R.string.adjustments_source_date),
                                value = source?.let(::adjustmentDateLabel).orEmpty(),
                                onValueChange = { onMakeupSource(planIndex, makeupIndex, it) },
                                backdrop = backdrop,
                                config = config,
                                enabled = enabled,
                                initialDate = source ?: makeup.date,
                            )
                        }
                    }
                }
            }
        }
    }
    if (preview.alreadyAdded.isNotEmpty()) {
        item("already-added") {
            val resources = LocalContext.current.resources
            GlassPreferenceSection(stringResource(R.string.adjustments_preview_already_added)) {
                SettingsGroup(backdrop, config) {
                    preview.alreadyAdded.forEachIndexed { index, plan ->
                        if (index > 0) SettingsDivider()
                        val dates = (plan.restDates + plan.makeups.map { it.date }).sorted()
                        SettingsInfoRow(
                            plan.name,
                            stringResource(R.string.adjustments_preview_added_summary, adjustmentDateRange(resources, dates), dates.size)
                        )
                    }
                }
            }
        }
    }
}

private fun adjustmentDateRange(resources: Resources, dates: List<LocalDate>): String =
    if (dates.size == 1) adjustmentDateLabel(dates.single())
    else resources.getString(R.string.adjustments_date_range, adjustmentDateLabel(dates.first()), adjustmentDateLabel(dates.last()))
