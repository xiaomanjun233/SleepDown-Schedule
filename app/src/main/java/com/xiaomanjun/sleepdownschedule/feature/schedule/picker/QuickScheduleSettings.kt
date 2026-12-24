package com.xiaomanjun.sleepdownschedule.feature.schedule.picker

import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.locale.termStatusDescription
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.model.rebaseQuickScheduleDraft
import com.xiaomanjun.sleepdownschedule.model.QuickScheduleDraft
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.feature.schedule.manager.*
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.transition.LiveTransitionButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalControlDialogSurface
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalControlDialogWindow
import com.xiaomanjun.sleepdownschedule.ui.designsystem.QuickSheetLiquidAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownFloatingSheet
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsPickerValueRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTextFieldRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsValueRow
import java.time.LocalDate
import kotlin.math.max

private fun daysInMonth(year: Int, month: Int): Int =
    LocalDate.of(year, month, 1).lengthOfMonth()

@Composable
fun QuickScheduleSettingsSheets(
    draft: QuickScheduleDraft?,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    onDraftChange: (QuickScheduleDraft) -> Unit,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onSave: (QuickScheduleDraft, QuickScheduleDraft, (String?) -> Unit) -> Unit,
    suppressDetailedButton: Boolean = false,
    onDetailedSettings: (Int, () -> Rect?, android.view.Window?, android.view.View?, ((() -> Unit) -> Unit)) -> Unit,
    savedDraft: QuickScheduleDraft? = draft,
    managerScene: Backdrop? = null
) {
    // One composition lifetime per opening, including the full exit. Keeping the sheet's
    // Animatables and gesture state mounted in the home page would carry them into a reopen;
    // keying form fields on nullable draft also cleared them while that exit was still drawing.
    var openingDraft by remember { mutableStateOf(draft) }
    if (draft != null && draft.scheduleId != openingDraft?.scheduleId) openingDraft = draft
    val opening = openingDraft ?: return
    key(opening.scheduleId) {
        // Already a root popup sibling. Render the sheet here without another Scaffold/DialogLayout
        // registration: its own slide/drag controller owns the full opening and closing lifetime.
        QuickScheduleSettingsSheetSession(
            initialDraft = opening,
            draft = draft,
            savedDraft = savedDraft,
            config = config,
            backdrop = backdrop,
            managerScene = managerScene,
            onDraftChange = onDraftChange,
            onDismiss = onDismiss,
            onDismissFinished = {
                openingDraft = null
                onDismissFinished()
            },
            onSave = onSave,
            suppressDetailedButton = suppressDetailedButton,
            onDetailedSettings = onDetailedSettings
        )
    }
}

@Composable
private fun QuickScheduleSettingsSheetSession(
    initialDraft: QuickScheduleDraft,
    draft: QuickScheduleDraft?,
    savedDraft: QuickScheduleDraft?,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    managerScene: Backdrop?,
    onDraftChange: (QuickScheduleDraft) -> Unit,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onSave: (QuickScheduleDraft, QuickScheduleDraft, (String?) -> Unit) -> Unit,
    suppressDetailedButton: Boolean,
    onDetailedSettings: (Int, () -> Rect?, android.view.Window?, android.view.View?, ((() -> Unit) -> Unit)) -> Unit
) {
    val strings = LocalContext.current.resources
    var retainedDraft by remember { mutableStateOf(initialDraft) }
    var saving by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var dateYear by remember { mutableIntStateOf(LocalDate.now().year) }
    var dateMonth by remember { mutableIntStateOf(LocalDate.now().monthValue) }
    var dateDay by remember { mutableIntStateOf(LocalDate.now().dayOfMonth) }
    var totalWeeksText by remember { mutableStateOf(initialDraft.totalWeeks.toString()) }
    var currentWeekText by remember { mutableStateOf(initialDraft.currentWeek.toString()) }
    var savedBaseline by remember { mutableStateOf(savedDraft ?: initialDraft) }
    LaunchedEffect(savedDraft) {
        val saved = savedDraft?.takeIf { it.scheduleId == initialDraft.scheduleId } ?: return@LaunchedEffect
        val before = retainedDraft
        val next = rebaseQuickScheduleDraft(before, savedBaseline, saved)
        if (totalWeeksText == before.totalWeeks.toString()) totalWeeksText = next.totalWeeks.toString()
        if (currentWeekText == before.currentWeek.toString()) currentWeekText = next.currentWeek.toString()
        savedBaseline = saved
        retainedDraft = next
        if (next != before) onDraftChange(next)
    }
    var detailButtonAnchor by remember { mutableStateOf<QuickSheetDetailAnchor?>(null) }
    var detailLaunching by remember { mutableStateOf(false) }
    val homeView = androidx.compose.ui.platform.LocalView.current
    val sheetDiagnostics = remember { android.util.Log.isLoggable("SleepDownSheet", android.util.Log.DEBUG) }
    val sheetDraws = remember { intArrayOf(0) }
    val density = LocalDensity.current

    fun latestDraft(): QuickScheduleDraft? = retainedDraft

    fun commitDraft(next: QuickScheduleDraft) {
        // Update the sheet-owned source of truth before notifying its parent. Otherwise another
        // control clicked before the parent's next composition can copy an older draft and undo
        // the preceding date/toggle change.
        retainedDraft = next
        onDraftChange(next)
    }

    fun beginDateSelection(value: String) {
        val date = runCatching { LocalDate.parse(value) }.getOrNull() ?: LocalDate.now()
        dateYear = date.year
        dateMonth = date.monthValue
        dateDay = date.dayOfMonth
        showDatePicker = true
    }

    fun confirmDateSelection() {
        val safeDay = dateDay.coerceAtMost(daysInMonth(dateYear, dateMonth))
        latestDraft()?.let {
            val nextDate = "%04d-%02d-%02d".format(dateYear, dateMonth, safeDay)
            val nextWeek = resolveScheduleCurrentWeek(
                config.copy(weekStartsOnSunday = it.weekStartsOnSunday),
                it.totalWeeks,
                it.currentWeek,
                nextDate,
                it.autoCurrentWeek
            )
            currentWeekText = nextWeek.toString()
            commitDraft(it.copy(termStartDate = nextDate, currentWeek = nextWeek))
        }
        showDatePicker = false
    }

    fun save(value: QuickScheduleDraft, afterSaved: () -> Unit) {
        saving = true
        onSave(savedBaseline, value) { error ->
            saving = false
            detailLaunching = false
            if (error == null) {
                savedBaseline = value
                afterSaved()
            } else {
                android.widget.Toast.makeText(homeView.context, error, android.widget.Toast.LENGTH_SHORT).show()
                if (savedDraft == null) onDismiss()
            }
        }
    }

    fun saveAndDismiss() {
        val raw = latestDraft() ?: return
        if (saving) return
        val total = totalWeeksText.toIntOrNull()?.coerceIn(1, 60) ?: raw.totalWeeks
        val manual = currentWeekText.toIntOrNull()?.coerceIn(1, total) ?: raw.currentWeek.coerceIn(1, total)
        val current = resolveScheduleCurrentWeek(config.copy(weekStartsOnSunday = raw.weekStartsOnSunday), total, manual, raw.termStartDate, raw.autoCurrentWeek)
        val value = raw.copy(totalWeeks = total, currentWeek = current, autoCurrentWeek = true)
        save(value, onDismiss)
    }

    SleepDownFloatingSheet(
        show = draft != null,
        title = strings.getString(R.string.settings_schedule),
        config = config,
        materialScene = managerScene,
        startAction = {
            QuickSheetLiquidAction(
                label = strings.getString(R.string.action_back),
                enabled = !saving,
                backdrop = backdrop,
                config = config,
                height = 38.dp,
                onClick = ::saveAndDismiss
            )
        },
        endAction = {
            QuickSheetLiquidAction(
                label = if (saving) strings.getString(R.string.home_saving) else strings.getString(R.string.action_done),
                enabled = !saving,
                backdrop = backdrop,
                config = config,
                primary = true,
                height = 38.dp,
                onClick = ::saveAndDismiss
            )
        },
        onDismissRequest = { if (!saving) saveAndDismiss() },
        onDismissFinished = onDismissFinished,
        allowDismiss = !saving,
        contentModifier = Modifier.heightIn(max = 590.dp).semantics { testTag = "quick_schedule_sheet" }
            .then(if (sheetDiagnostics) Modifier.onGloballyPositioned { coords ->
                android.util.Log.i("SleepDownSheet", "layout size=${coords.size} root=${coords.boundsInRoot()} window=${coords.positionInWindow()}")
            }.drawWithContent {
                if (sheetDraws[0]++ < 3) {
                    @Suppress("DEPRECATION")
                    val matrix = drawContext.canvas.nativeCanvas.matrix
                    android.util.Log.i("SleepDownSheet", "draw size=$size matrix=$matrix")
                }
                drawContent()
            } else Modifier)) {
        val sourceWindow = com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalControlDialogWindow.current
        val contentView = androidx.compose.ui.platform.LocalView.current
        retainedDraft.let { value ->
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    QuickScheduleSettingsGroup(config) {
                        com.xiaomanjun.sleepdownschedule.ui.settings.SettingsWeekCountPickerRow(
                            title = strings.getString(R.string.home_weeks),
                            value = totalWeeksText.toIntOrNull()?.coerceIn(1, 60) ?: value.totalWeeks.coerceIn(1, 60),
                            onValueChange = { total ->
                                totalWeeksText = total.toString()
                                val latest = latestDraft() ?: return@SettingsWeekCountPickerRow
                                val nextWeek = resolveScheduleCurrentWeek(
                                    config.copy(weekStartsOnSunday = latest.weekStartsOnSunday),
                                    total,
                                    latest.currentWeek.coerceAtMost(total),
                                    latest.termStartDate,
                                    latest.autoCurrentWeek
                                )
                                currentWeekText = nextWeek.toString()
                                commitDraft(latest.copy(totalWeeks = total, currentWeek = nextWeek))
                            },
                            config = config,
                            compact = true
                        )
                        SettingsValueRow(
                            strings.getString(R.string.home_current_week), strings.termStatusDescription(
                                config.copy(
                                    totalWeeks = value.totalWeeks,
                                    currentWeek = value.currentWeek,
                                    autoCurrentWeek = true,
                                    weekStartsOnSunday = value.weekStartsOnSunday,
                                    termStartDate = value.termStartDate.ifBlank { null }
                                ), LocalDate.now()
                            ), compact = true, valueOnRight = true
                        )
                        SettingsToggleRow(
                            title = strings.getString(R.string.home_start_sunday),
                            subtitle = "",
                            compact = true,
                            checked = value.weekStartsOnSunday,
                            backdrop = backdrop,
                            onCheckedChange = { checked ->
                                latestDraft()?.let { latest ->
                                    commitDraft(latest.copy(weekStartsOnSunday = checked))
                                }
                            }
                        )
                        SettingsToggleRow(
                            title = strings.getString(R.string.home_weekends),
                            compact = true,
                            subtitle = "",
                            checked = value.hideEmptyWeekends,
                            backdrop = backdrop,
                            onCheckedChange = { checked ->
                                latestDraft()?.let { latest ->
                                    commitDraft(latest.copy(hideEmptyWeekends = checked))
                                }
                            }
                        )
                        SettingsToggleRow(
                            title = strings.getString(R.string.home_other_weeks),
                            compact = true,
                            subtitle = "",
                            checked = value.showNonCurrentWeekCourses,
                            backdrop = backdrop,
                            onCheckedChange = { checked ->
                                latestDraft()?.let { commitDraft(it.copy(showNonCurrentWeekCourses = checked)) }
                            }
                        )
                        SettingsPickerValueRow(
                            title = strings.getString(R.string.home_start_date),
                            compact = true,
                            valueBelowTitle = true,
                            value = value.termStartDate,
                            onClick = { beginDateSelection(value.termStartDate) }
                        )
                    }
                }
                if (!suppressDetailedButton) LiveTransitionButton(
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = com.itos.coui.dialog.CouiDialogDefaults.buttonEdgePadding,
                            end = com.itos.coui.dialog.CouiDialogDefaults.buttonEdgePadding,
                            top = 2.dp
                        )
                ) { sourceView ->
                    val openDetailedSettings: () -> Unit = {
                        val raw = latestDraft()
                        val anchor = detailButtonAnchor
                        if (raw != null && anchor != null && !saving && !detailLaunching) {
                            val total = totalWeeksText.toIntOrNull()?.coerceIn(1, 60) ?: raw.totalWeeks
                            val current = currentWeekText.toIntOrNull()?.coerceIn(1, total)
                                ?: raw.currentWeek.coerceIn(1, total)
                            val value = raw.copy(totalWeeks = total, currentWeek = current)
                            detailLaunching = true
                            onDetailedSettings(value.scheduleId, anchor::resolve, sourceWindow, sourceView) { afterSaved ->
                                save(value, afterSaved)
                            }
                        }
                    }
                    val detailButtonHeight = com.itos.coui.dialog.CouiDialogDefaults.buttonHeight
                    val detailButtonLabel = @Composable {
                        Text(
                            strings.getString(R.string.home_details),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                    }
                    if (backdrop != null) LiquidButton(
                        onClick = openDetailedSettings,
                        backdrop = null,
                        enabled = !saving && !detailLaunching,
                        preserveMaterialWhenDisabled = true,
                        nativeDarkOverride = appUsesDarkTheme(config),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coordinates ->
                                detailButtonAnchor = QuickSheetDetailAnchor(coordinates, contentView, homeView)
                            },
                        height = detailButtonHeight,
                        blurRadius = LiquidChrome.blur,
                        lensHeight = LiquidChrome.lensHeight,
                        lensAmount = LiquidChrome.lensAmount,
                        surfaceColor = if (appUsesDarkTheme(config)) {
                            Color(0xFF272C36).copy(alpha = 0.92f)
                        } else {
                            Color(0xFFF3F6FB).copy(alpha = 0.90f)
                        },
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        detailButtonLabel()
                    } else Box(
                        Modifier
                            .fillMaxWidth()
                            .height(detailButtonHeight)
                            .onGloballyPositioned { coordinates ->
                                detailButtonAnchor = QuickSheetDetailAnchor(coordinates, contentView, homeView)
                            }
                            .clip(Capsule())
                            .background(
                                if (appUsesDarkTheme(config)) Color(0xFF30343D)
                                else Color(0xFFE8ECF3)
                            )
                            .clickable(enabled = !saving && !detailLaunching, onClick = openDetailedSettings),
                        contentAlignment = Alignment.Center
                    ) {
                        detailButtonLabel()
                    }
                } else Spacer(Modifier.fillMaxWidth().height(com.itos.coui.dialog.CouiDialogDefaults.buttonHeight))
            }
        }
    }

    SleepDownFloatingSheet(
        show = showDatePicker && draft != null,
        title = if (com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls) "" else strings.getString(R.string.home_choose_date),
        config = config,
        materialScene = managerScene,
        actions = listOf(
            LiquidAlertAction(strings.getString(R.string.action_cancel), LiquidAlertActionStyle.Cancel) { showDatePicker = false },
            LiquidAlertAction(strings.getString(R.string.action_ok), LiquidAlertActionStyle.Primary, onClick = ::confirmDateSelection)
        ),
        startAction = {
            QuickSheetLiquidAction(
                label = strings.getString(R.string.action_cancel),
                enabled = true,
                backdrop = backdrop,
                config = config,
                onClick = { showDatePicker = false }
            )
        },
        endAction = {
            QuickSheetLiquidAction(
                label = strings.getString(R.string.action_ok),
                enabled = true,
                backdrop = backdrop,
                config = config,
                primary = true,
                onClick = ::confirmDateSelection
            )
        },
        onDismissRequest = { showDatePicker = false },
        contentModifier = Modifier.heightIn(max = 330.dp)) {
        val maxDay = daysInMonth(dateYear, dateMonth)
        LaunchedEffect(maxDay) {
            if (dateDay > maxDay) dateDay = maxDay
        }
        if (com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls) {
            com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDatePickerContent(
                dateYear, dateMonth, dateDay, { dateYear = it }, { dateMonth = it }, { dateDay = it })
        } else Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                value = dateYear,
                onValueChange = { dateYear = it },
                range = 2000..2100,
                visibleItemCount = 3,
                label = { strings.getString(R.string.home_year, it) },
                textStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.title2,
                modifier = Modifier.weight(1.25f)
            )
            com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                value = dateMonth,
                onValueChange = { dateMonth = it },
                range = 1..12,
                visibleItemCount = 3,
                label = { strings.getString(R.string.home_month, it) },
                textStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.title2,
                modifier = Modifier.weight(1f)
            )
            com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                value = dateDay.coerceAtMost(maxDay),
                onValueChange = { dateDay = it },
                range = 1..maxDay,
                visibleItemCount = 3,
                label = { strings.getString(R.string.home_day, it) },
                textStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.title2,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun QuickScheduleSettingsGroup(
    config: ScheduleConfigEntity,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    if (com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls) {
        com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsTheme(config) {
            androidx.compose.runtime.CompositionLocalProvider(
                com.xiaomanjun.sleepdownschedule.ui.settings.LocalCouiSettingsRowShape provides com.itos.coui.shape.CouiCapsuleShape) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), content = content)
            }
        }
    } else {
        androidx.compose.runtime.CompositionLocalProvider(
            com.xiaomanjun.sleepdownschedule.ui.settings.LocalCouiSettingsRowShape provides Capsule()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), content = content)
        }
    }
}
