package com.xiaomanjun.sleepdownschedule.feature.schedule.picker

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
import androidx.compose.foundation.layout.only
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
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.*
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

data class QuickScheduleDraft(
    val scheduleId: Int,
    val totalWeeks: Int,
    val currentWeek: Int,
    val autoCurrentWeek: Boolean,
    val hideEmptyWeekends: Boolean,
    val termStartDate: String,
    val showNonCurrentWeekCourses: Boolean = false,
    val weekStartsOnSunday: Boolean = false
)

/** Rebase only fields still equal to the saved baseline, preserving edits in the open sheet. */
internal fun rebaseQuickScheduleDraft(local: QuickScheduleDraft, before: QuickScheduleDraft, saved: QuickScheduleDraft): QuickScheduleDraft {
    require(local.scheduleId == before.scheduleId && local.scheduleId == saved.scheduleId)
    return local.copy(
        totalWeeks = if (local.totalWeeks == before.totalWeeks) saved.totalWeeks else local.totalWeeks,
        currentWeek = if (local.currentWeek == before.currentWeek) saved.currentWeek else local.currentWeek,
        autoCurrentWeek = if (local.autoCurrentWeek == before.autoCurrentWeek) saved.autoCurrentWeek else local.autoCurrentWeek,
        hideEmptyWeekends = if (local.hideEmptyWeekends == before.hideEmptyWeekends) saved.hideEmptyWeekends else local.hideEmptyWeekends,
        termStartDate = if (local.termStartDate == before.termStartDate) saved.termStartDate else local.termStartDate,
        showNonCurrentWeekCourses = if (local.showNonCurrentWeekCourses == before.showNonCurrentWeekCourses) saved.showNonCurrentWeekCourses else local.showNonCurrentWeekCourses,
        weekStartsOnSunday = if (local.weekStartsOnSunday == before.weekStartsOnSunday) saved.weekStartsOnSunday else local.weekStartsOnSunday
    )
}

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
    onSave: (QuickScheduleDraft, () -> Unit) -> Unit,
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
    onSave: (QuickScheduleDraft, () -> Unit) -> Unit,
    suppressDetailedButton: Boolean,
    onDetailedSettings: (Int, () -> Rect?, android.view.Window?, android.view.View?, ((() -> Unit) -> Unit)) -> Unit
) {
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

    fun saveAndDismiss() {
        val raw = latestDraft() ?: return
        if (saving) return
        val total = totalWeeksText.toIntOrNull()?.coerceIn(1, 60) ?: raw.totalWeeks
        val manual = currentWeekText.toIntOrNull()?.coerceIn(1, total) ?: raw.currentWeek.coerceIn(1, total)
        val current = resolveScheduleCurrentWeek(config.copy(weekStartsOnSunday = raw.weekStartsOnSunday), total, manual, raw.termStartDate, raw.autoCurrentWeek)
        val value = raw.copy(totalWeeks = total, currentWeek = current, autoCurrentWeek = true)
        saving = true
        onSave(value) {
            saving = false
            onDismiss()
        }
    }

    SleepDownFloatingSheet(
        show = draft != null,
        title = "课表设置",
        config = config,
        materialScene = managerScene,
        startAction = {
            QuickSheetLiquidAction(
                label = "取消",
                enabled = !saving,
                backdrop = backdrop,
                config = config,
                height = 38.dp,
                onClick = ::saveAndDismiss
            )
        },
        endAction = {
            QuickSheetLiquidAction(
                label = if (saving) "保存中" else "完成",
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
                    QuickScheduleSettingsGroup(backdrop, config) {
                        SettingsTextFieldRow(
                            title = "总周数",
                            compact = true,
                            value = totalWeeksText,
                            onValueChange = { input ->
                                totalWeeksText = input.filter(Char::isDigit).take(2)
                                totalWeeksText.toIntOrNull()?.coerceIn(1, 60)?.let { total ->
                                    val latest = latestDraft() ?: return@let
                                    val nextWeek = resolveScheduleCurrentWeek(
                                        config.copy(weekStartsOnSunday = latest.weekStartsOnSunday),
                                        total,
                                        latest.currentWeek.coerceAtMost(total),
                                        latest.termStartDate,
                                        latest.autoCurrentWeek
                                    )
                                    currentWeekText = nextWeek.toString()
                                    commitDraft(latest.copy(totalWeeks = total, currentWeek = nextWeek))
                                }
                            },
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        )
                        SettingsValueRow(
                            "当前周", scheduleTermStatusDescription(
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
                            title = "周日作为周首日",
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
                            title = "隐藏空周末",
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
                            title = "显示非本周课程",
                            compact = true,
                            subtitle = "",
                            checked = value.showNonCurrentWeekCourses,
                            backdrop = backdrop,
                            onCheckedChange = { checked ->
                                latestDraft()?.let { commitDraft(it.copy(showNonCurrentWeekCourses = checked)) }
                            }
                        )
                        SettingsPickerValueRow(
                            title = "学期开始日期",
                            compact = true,
                            valueBelowTitle = true,
                            value = value.termStartDate,
                            onClick = { beginDateSelection(value.termStartDate) }
                        )
                    }
                }
                if (!suppressDetailedButton) LiveTransitionButton(Modifier.fillMaxWidth().then(if (LocalControlDialogSurface.current)
                    Modifier.padding(horizontal = com.itos.coui.dialog.CouiDialogDefaults.buttonEdgePadding) else Modifier)) { sourceView ->
                    if (backdrop != null) LiquidButton(
                        onClick = {
                            val raw = latestDraft() ?: return@LiquidButton
                            val anchor = detailButtonAnchor ?: return@LiquidButton
                            if (saving || detailLaunching) return@LiquidButton
                            val total = totalWeeksText.toIntOrNull()?.coerceIn(1, 60) ?: raw.totalWeeks
                            val current = currentWeekText.toIntOrNull()?.coerceIn(1, total)
                                ?: raw.currentWeek.coerceIn(1, total)
                            val value = raw.copy(totalWeeks = total, currentWeek = current)
                            detailLaunching = true
                            onDetailedSettings(value.scheduleId, anchor::resolve, sourceWindow, sourceView) { afterSaved ->
                                saving = true
                                onSave(value) {
                                    saving = false
                                    detailLaunching = false
                                    afterSaved()
                                }
                            }
                        },
                        backdrop = backdrop,
                        enabled = !saving && !detailLaunching,
                        preserveMaterialWhenDisabled = true,
                        nativeDarkOverride = appUsesDarkTheme(config),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coordinates ->
                                detailButtonAnchor = QuickSheetDetailAnchor(coordinates, contentView, homeView)
                            },
                        height = 52.dp,
                        blurRadius = 12.dp,
                        lensHeight = 30.dp,
                        lensAmount = 42.dp,
                        surfaceColor = if (appUsesDarkTheme(config)) {
                            Color(0xFF272C36).copy(alpha = 0.86f)
                        } else {
                            Color(0xFFF3F6FB).copy(alpha = 0.84f)
                        },
                        contentPadding = PaddingValues(horizontal = 24.dp)
                    ) {
                        Text("详细设置", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    } else Box(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .onGloballyPositioned { coordinates ->
                                detailButtonAnchor = QuickSheetDetailAnchor(coordinates, contentView, homeView)
                            }
                            .clip(Capsule())
                            .background(
                                if (appUsesDarkTheme(config)) Color(0xFF30343D)
                                else Color(0xFFE8ECF3)
                            )
                            .clickable(enabled = !saving && !detailLaunching) {
                                val raw = latestDraft() ?: return@clickable
                                val anchor = detailButtonAnchor ?: return@clickable
                                if (saving || detailLaunching) return@clickable
                                val total = totalWeeksText.toIntOrNull()?.coerceIn(1, 60) ?: raw.totalWeeks
                                val current = totalWeeksText.toIntOrNull()?.let {
                                    currentWeekText.toIntOrNull()?.coerceIn(1, total)
                                } ?: raw.currentWeek.coerceIn(1, total)
                                val updated = raw.copy(totalWeeks = total, currentWeek = current)
                                detailLaunching = true
                                onDetailedSettings(updated.scheduleId, anchor::resolve, sourceWindow, sourceView) { afterSaved ->
                                    saving = true
                                    onSave(updated) {
                                        saving = false
                                        detailLaunching = false
                                        afterSaved()
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("详细设置", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    }
                } else Spacer(Modifier.fillMaxWidth().height(52.dp))
            }
        }
    }

    SleepDownFloatingSheet(
        show = showDatePicker && draft != null,
        title = if (com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls) "" else "选择日期",
        config = config,
        actions = listOf(
            LiquidAlertAction("取消", LiquidAlertActionStyle.Cancel) { showDatePicker = false },
            LiquidAlertAction("确定", LiquidAlertActionStyle.Primary, onClick = ::confirmDateSelection)
        ),
        startAction = {
            QuickSheetLiquidAction(
                label = "取消",
                enabled = true,
                backdrop = backdrop,
                config = config,
                onClick = { showDatePicker = false }
            )
        },
        endAction = {
            QuickSheetLiquidAction(
                label = "确定",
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
                label = { "${it}年" },
                textStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.title2,
                modifier = Modifier.weight(1.25f)
            )
            com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                value = dateMonth,
                onValueChange = { dateMonth = it },
                range = 1..12,
                visibleItemCount = 3,
                label = { "${it}月" },
                textStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.title2,
                modifier = Modifier.weight(1f)
            )
            com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                value = dateDay.coerceAtMost(maxDay),
                onValueChange = { dateDay = it },
                range = 1..maxDay,
                visibleItemCount = 3,
                label = { "${it}日" },
                textStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.title2,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun QuickScheduleSettingsGroup(
    backdrop: Backdrop?,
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
    } else Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), content = content)
}
