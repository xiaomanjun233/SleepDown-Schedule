package com.xiaomanjun.sleepdownschedule.feature.agent
import com.xiaomanjun.sleepdownschedule.domain.schedule.parityLabel

import android.content.res.Resources
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.locale.parityLabel as localizedParityLabel
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ChangePreviewBadge
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ChangePreviewCard
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ChangePreviewField
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ChangePreviewTone
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanPreview
import com.xiaomanjun.sleepdownschedule.domain.agent.agentPeriodFragment
import com.xiaomanjun.sleepdownschedule.domain.agent.scopedEditedCourse
import com.xiaomanjun.sleepdownschedule.domain.agent.sourcePeriodSet
import com.xiaomanjun.sleepdownschedule.domain.agent.sourceWeekSet
import com.xiaomanjun.sleepdownschedule.model.agent.AgentActionScope
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType

internal enum class AgentChangeKind(val label: String) {
    MOVE("移动"), DELETE("删除"), RENAME("重命名"), ADD("新增"), EDIT("修改"), OPEN("打开"), SWITCH("切换");

    fun localizedLabel(resources: Resources): String = when (this) {
        MOVE -> resources.getString(R.string.assistant_change_move)
        DELETE -> resources.getString(R.string.assistant_change_delete)
        RENAME -> resources.getString(R.string.assistant_change_rename)
        ADD -> resources.getString(R.string.assistant_change_add)
        EDIT -> resources.getString(R.string.assistant_change_edit)
        OPEN -> resources.getString(R.string.assistant_change_open)
        SWITCH -> resources.getString(R.string.assistant_change_switch)
    }
}

internal fun agentChangeKinds(action: AgentValidatedAction): List<AgentChangeKind> = when (action.type) {
    AgentValidatedActionType.ADD, AgentValidatedActionType.CREATE_SCHEDULE -> listOf(AgentChangeKind.ADD)
    AgentValidatedActionType.DELETE, AgentValidatedActionType.DELETE_SCHEDULE -> listOf(AgentChangeKind.DELETE)
    AgentValidatedActionType.OPEN_SETTINGS, AgentValidatedActionType.OPEN_IMPORT -> listOf(AgentChangeKind.OPEN)
    AgentValidatedActionType.ACTIVATE_SCHEDULE -> listOf(AgentChangeKind.SWITCH)
    AgentValidatedActionType.UPDATE, AgentValidatedActionType.REPLACE -> buildList {
        val before = action.original?.let { original ->
            if (action.sourcePeriods.isEmpty()) original else original.agentPeriodFragment(action.sourcePeriods)
        }
        val after = action.edited
        if (before != null && after != null) {
            if (before.name != after.name) add(AgentChangeKind.RENAME)
            if (before.weekday != after.weekday || action.sourcePeriodSet() != after.periods.toSet() ||
                action.sourceWeekSet() != after.weeks.toSet() || before.customStartTime != after.customStartTime ||
                before.customEndTime != after.customEndTime) add(AgentChangeKind.MOVE)
            if (before.teacher != after.teacher || before.location != after.location || before.note != after.note ||
                before.customColorArgb != after.customColorArgb || before.weekParity != after.weekParity) add(AgentChangeKind.EDIT)
        }
        if (isEmpty()) add(AgentChangeKind.EDIT)
    }
    AgentValidatedActionType.SET_SETTING -> listOf(if (action.settingKey == "SCHEDULE_NAME") AgentChangeKind.RENAME else AgentChangeKind.EDIT)
    else -> listOf(AgentChangeKind.EDIT)
}

internal data class AgentChangeRow(val label: String, val before: String?, val after: String)

private fun List<String>.joinLocalized(resources: Resources?): String {
    if (isEmpty()) return ""
    if (resources == null) return joinToString("、")
    return reduce { acc, item -> resources.getString(R.string.assistant_list_join, acc, item) }
}

private fun List<String>.joinSemicolonLocalized(resources: Resources?): String {
    if (isEmpty()) return ""
    if (resources == null) return joinToString("；")
    return reduce { acc, item -> resources.getString(R.string.assistant_semicolon_join, acc, item) }
}

internal fun agentScopeDescription(action: AgentValidatedAction, resources: Resources? = null): String {
    if (resources != null) {
        val weeks = when (action.scope) {
            AgentActionScope.CURRENT_WEEK -> resources.getString(R.string.assistant_scope_only_week, action.targetWeek)
            AgentActionScope.SELECTED_WEEKS -> resources.getString(
                R.string.assistant_scope_selected_weeks,
                action.sourceWeeks.map(Int::toString).joinLocalized(resources)
            )
            AgentActionScope.ALL_WEEKS -> resources.getString(R.string.assistant_scope_all_weeks)
        }
        val tail = if (action.sourcePeriods.isNotEmpty()) {
            resources.getString(
                R.string.assistant_scope_selected_periods,
                action.sourcePeriods.map(Int::toString).joinLocalized(resources)
            )
        } else {
            resources.getString(R.string.assistant_scope_whole_course)
        }
        return resources.getString(R.string.assistant_scope_combined, weeks, tail)
    }
    val weeks = when (action.scope) {
        AgentActionScope.CURRENT_WEEK -> "仅第${action.targetWeek}周"
        AgentActionScope.SELECTED_WEEKS -> "仅第${action.sourceWeeks.joinToString("、")}周"
        AgentActionScope.ALL_WEEKS -> "全部开课周次"
    }
    return weeks + if (action.sourcePeriods.isNotEmpty()) " · 仅第${action.sourcePeriods.joinToString("、")}节" else " · 整条课程安排"
}

internal fun agentChangeRows(
    action: AgentValidatedAction,
    facts: DayAgentFacts,
    resources: Resources? = null
): List<AgentChangeRow> = buildList {
    fun text(resId: Int, fallback: String): String = resources?.getString(resId) ?: fallback
    val unsetLabel = text(R.string.assistant_field_unset, "未设置")
    val clearLabel = text(R.string.assistant_field_clear, "清空")
    val before = action.original
    val after = action.edited
    fun field(label: String, old: String?, new: String?) {
        if (old != new) add(AgentChangeRow(label, old?.ifBlank { unsetLabel } ?: unsetLabel, new?.ifBlank { clearLabel } ?: clearLabel))
    }
    if (before != null || after != null) {
        val scopeText = if (before == null) {
            val weeksText = after?.weeks.orEmpty().map(Int::toString).joinLocalized(resources)
            resources?.getString(R.string.assistant_field_weeks_only, weeksText) ?: "第${weeksText}周"
        } else {
            agentScopeDescription(action, resources)
        }
        add(AgentChangeRow(text(R.string.assistant_field_scope, "生效范围"), null, scopeText))
        if (before != null) {
            val dates = (facts.today + facts.tomorrow + facts.week).filter {
                it.course.id == before.id && (it.teachingWeek ?: facts.currentWeek) in action.sourceWeekSet()
            }.map { it.date }.distinct().sorted()
            if (dates.isNotEmpty()) {
                add(AgentChangeRow(text(R.string.assistant_field_matched_dates, "已定位日期"), null, dates.map { it.toString() }.joinLocalized(resources)))
            }
        }
        val source = before?.let { if (action.sourcePeriods.isEmpty()) it else it.agentPeriodFragment(action.sourcePeriods) }
        if (action.type == AgentValidatedActionType.DELETE) {
            add(AgentChangeRow(
                text(R.string.assistant_field_course_slot, "课程安排"),
                agentCourseSlotText(source, resources),
                text(R.string.assistant_field_delete_selected, "删除所选安排")
            ))
        } else if (after != null) {
            if (before == null) {
                add(AgentChangeRow(text(R.string.assistant_field_course_slot, "课程安排"), null, agentCourseSlotText(after, resources)))
            } else {
                field(text(R.string.assistant_field_name, "名称"), before.name, after.name)
                field(text(R.string.assistant_field_day_time, "星期与时间"), agentCourseSlotText(source, resources), agentCourseSlotText(after, resources))
                val targetWeeks = action.scopedEditedCourse()?.weeks.orEmpty().toSet()
                if (action.sourceWeekSet() != targetWeeks) {
                    field(
                        text(R.string.assistant_field_weeks, "周次"),
                        action.sourceWeekSet().sorted().map(Int::toString).joinLocalized(resources),
                        targetWeeks.sorted().map(Int::toString).joinLocalized(resources)
                    )
                }
            }
            field(text(R.string.assistant_field_teacher, "教师"), before?.teacher, after.teacher)
            field(text(R.string.assistant_field_location, "地点"), before?.location, after.location)
            field(text(R.string.assistant_field_note, "备注"), before?.note, after.note)
            if (before != null && before.weekParity != after.weekParity) {
                val oldParity = resources?.localizedParityLabel(before.weekParity) ?: parityLabel(before.weekParity)
                val newParity = resources?.localizedParityLabel(after.weekParity) ?: parityLabel(after.weekParity)
                field(text(R.string.assistant_field_parity, "单双周"), oldParity, newParity)
            }
            if (before?.customColorArgb != after.customColorArgb) {
                add(AgentChangeRow(text(R.string.assistant_field_color, "课程颜色"), null, text(R.string.assistant_field_new_color, "使用新颜色")))
            }
        }
        if (before != null && (action.scope != AgentActionScope.ALL_WEEKS || action.sourcePeriods.isNotEmpty())) {
            add(AgentChangeRow(text(R.string.assistant_field_keep, "保留"), null, text(R.string.assistant_field_keep_rest, "未选中的周次和节次保持原安排")))
        }
    } else when (action.type) {
        AgentValidatedActionType.SET_SETTING -> if (action.settingKey == "TIME_SLOT_COURSES") {
            val old = facts.settingSnapshot[action.settingKey].orEmpty().let { if (it == "[]") "" else it }
            val updated = action.settingValue?.let { applySpecialCoursePatch(old, it) }
            add(AgentChangeRow(
                text(R.string.assistant_field_special_course, "特殊课程"),
                specialCourseSummary(old, resources),
                updated?.let { specialCourseSummary(it, resources) }
                    ?: text(R.string.assistant_field_special_patch_invalid, "补丁未通过校验")
            ))
        } else add(AgentChangeRow(
            AgentSettingRegistry.definitions.firstOrNull { it.key == action.settingKey }?.description
                ?: text(R.string.assistant_field_period_time, "节次时间"),
            agentReadableSetting(facts.settingSnapshot[action.settingKey], resources),
            agentReadableSetting(action.settingValue, resources)
        ))
        AgentValidatedActionType.SET_PERIOD_SETTINGS -> action.periodSettings?.let { patch ->
            patch.schemeName?.let { add(AgentChangeRow(text(R.string.assistant_field_period_scheme, "作息方案"), null, it)) }
            listOf(
                text(R.string.assistant_field_morning_count, "上午节数") to patch.morningPeriodCount,
                text(R.string.assistant_field_noon_count, "中午节数") to patch.noonPeriodCount,
                text(R.string.assistant_field_afternoon_count, "下午节数") to patch.afternoonPeriodCount,
                text(R.string.assistant_field_evening_count, "晚间节数") to patch.eveningPeriodCount,
                text(R.string.assistant_field_class_duration, "每节时长（分钟）") to patch.classDurationMinutes,
                text(R.string.assistant_field_break_duration, "课间（分钟）") to patch.breakDurationMinutes
            ).forEach { (label, value) -> value?.let { add(AgentChangeRow(label, null, it.toString())) } }
            listOf(
                text(R.string.assistant_field_morning_start, "上午开始") to patch.morningStartTime,
                text(R.string.assistant_field_noon_start, "中午开始") to patch.noonStartTime,
                text(R.string.assistant_field_afternoon_start, "下午开始") to patch.afternoonStartTime,
                text(R.string.assistant_field_evening_start, "晚间开始") to patch.eveningStartTime
            ).forEach { (label, value) -> value?.let { add(AgentChangeRow(label, null, it)) } }
            patch.periods?.forEach { period ->
                val old = facts.periodDefinitions.firstOrNull { it.periodIndex == period.periodIndex }
                val periodLabel = resources?.getString(R.string.assistant_field_period_index, period.periodIndex)
                    ?: "第${period.periodIndex}节"
                add(AgentChangeRow(periodLabel, old?.let { "${it.startTime}–${it.endTime}" }, "${period.startTime}–${period.endTime}"))
            }
            patch.specialBreaks?.let { breaks ->
                val summary = if (breaks.isEmpty()) clearLabel else breaks.entries.map { (period, minutes) ->
                    resources?.getString(R.string.assistant_field_special_break_item, period, minutes)
                        ?: "第${period}节后 ${minutes}分钟"
                }.joinSemicolonLocalized(resources)
                add(AgentChangeRow(text(R.string.assistant_field_special_breaks, "特殊课间"), null, summary))
            }
            patch.overriddenPeriods?.let { periods ->
                add(AgentChangeRow(
                    text(R.string.assistant_field_overridden_periods, "手动调整节次"),
                    null,
                    periods.map(Int::toString).joinLocalized(resources).ifEmpty { text(R.string.assistant_field_none, "无") }
                ))
            }
            patch.mode?.let { mode ->
                add(AgentChangeRow(
                    text(R.string.assistant_field_schedule_mode, "作息模式"),
                    null,
                    if (mode == "AUTO_MATCH") text(R.string.assistant_mode_auto_match, "自动匹配")
                    else text(R.string.assistant_mode_manual, "手动设置")
                ))
            }
        }
        AgentValidatedActionType.SET_ADJUSTMENTS -> add(AgentChangeRow(
            text(R.string.assistant_field_adjustments, "完整调休安排"),
            agentAdjustmentDescription(facts.scheduleAdjustments, resources),
            agentAdjustmentDescription(action.adjustments.orEmpty(), resources)
        ))
        AgentValidatedActionType.CREATE_SCHEDULE -> add(AgentChangeRow(
            text(R.string.assistant_field_schedule_name, "课表名称"), null, action.scheduleName.orEmpty()
        ))
        AgentValidatedActionType.ACTIVATE_SCHEDULE, AgentValidatedActionType.DELETE_SCHEDULE -> add(AgentChangeRow(
            text(R.string.assistant_field_target_schedule, "目标课表"), null,
            facts.schedules.firstOrNull { it.id == action.scheduleId }?.name ?: action.summary
        ))
        AgentValidatedActionType.OPEN_IMPORT -> add(AgentChangeRow(
            text(R.string.assistant_field_next_step, "下一步"),
            null,
            text(R.string.assistant_field_open_import_desc, "打开导入预览，核对课程后再保存")
        ))
        AgentValidatedActionType.OPEN_SETTINGS -> add(AgentChangeRow(
            text(R.string.assistant_field_target_page, "目标页面"), null, agentSettingsPageLabel(action.settingsPage, resources)
        ))
        else -> Unit
    }
}

private fun agentAdjustmentDescription(
    adjustments: List<com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment>,
    resources: Resources? = null
): String {
    if (resources != null) {
        return adjustments.joinToString("\n") { item ->
            val base = item.sourceDate?.let { source ->
                resources.getString(R.string.assistant_adjustment_makeup, item.date, source)
            } ?: resources.getString(R.string.assistant_adjustment_day_off, item.date)
            item.label.takeIf(String::isNotBlank)?.let { label ->
                resources.getString(R.string.assistant_adjustment_with_label, base, label)
            } ?: base
        }.ifBlank { resources.getString(R.string.assistant_adjustment_empty) }
    }
    return adjustments.joinToString("\n") { "${it.date}：" + (it.sourceDate?.let { date -> "补 $date 的课" } ?: "停课") +
        it.label.takeIf(String::isNotBlank)?.let { label -> "（$label）" }.orEmpty() }.ifBlank { "无调休安排" }
}

private fun agentReadableSetting(value: String?, resources: Resources? = null): String {
    if (resources != null) {
        return when (value?.uppercase()) {
            "TRUE" -> resources.getString(R.string.assistant_setting_on)
            "FALSE" -> resources.getString(R.string.assistant_setting_off)
            "LIGHT" -> resources.getString(R.string.assistant_setting_light)
            "DARK" -> resources.getString(R.string.assistant_setting_dark)
            "DAY" -> resources.getString(R.string.assistant_setting_day_view)
            "WEEK" -> resources.getString(R.string.assistant_setting_week_view)
            "LIVE_UPDATE" -> resources.getString(R.string.assistant_setting_live_update)
            "STANDARD" -> resources.getString(R.string.assistant_setting_standard_notification)
            else -> value ?: resources.getString(R.string.assistant_field_unset)
        }
    }
    return when (value?.uppercase()) {
        "TRUE" -> "开启"; "FALSE" -> "关闭"; "LIGHT" -> "浅色"; "DARK" -> "深色"
        "DAY" -> "日视图"; "WEEK" -> "周视图"; "LIVE_UPDATE" -> "实时活动"; "STANDARD" -> "普通通知"
        else -> value ?: "未设置"
    }
}

private fun agentSettingsPageLabel(page: String?, resources: Resources? = null): String {
    if (resources != null) {
        val resId = when (page) {
            "GLOW_MATERIALS" -> R.string.assistant_page_glow_materials
            "AUTO_REFRESH_SCHEDULE" -> R.string.assistant_page_auto_refresh
            "GENERAL" -> R.string.assistant_page_general
            "PERSONALIZATION" -> R.string.assistant_page_personalization
            "LIQUID_GLASS" -> R.string.assistant_page_liquid_glass
            "WIDGETS" -> R.string.assistant_page_widgets
            "AI_IMPORT" -> R.string.assistant_page_ai_import
            "DAY_AGENT" -> R.string.assistant_page_day_agent
            "SCHEDULE" -> R.string.assistant_page_schedule
            "SCHEDULE_ADJUSTMENTS" -> R.string.assistant_page_schedule_adjustments
            "NOTIFICATIONS" -> R.string.assistant_page_notifications
            "SCHEDULE_MANAGER" -> R.string.assistant_page_schedule_manager
            "BACKUP_RESTORE" -> R.string.assistant_page_backup_restore
            "ABOUT" -> R.string.assistant_page_about
            "CHANGELOG" -> R.string.assistant_page_changelog
            "DOWNLOAD" -> R.string.assistant_page_download
            "DONATE" -> R.string.assistant_page_donate
            "PRIVACY_POLICY" -> R.string.assistant_page_privacy
            else -> R.string.assistant_page_settings
        }
        return resources.getString(resId)
    }
    return agentPageLabels[page] ?: "设置"
}

@Composable
internal fun AgentPlanConfirmation(plan: AgentPlan, preview: AgentPlanPreview, facts: DayAgentFacts, foreground: Color, applied: Boolean = false) {
    val strings = LocalContext.current.resources
    val dark = foreground.luminance() > 0.5f
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            strings.getString(if (applied) R.string.assistant_plan_saved_title else R.string.assistant_plan_pending_title),
            color = foreground,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        plan.actions.forEach { action ->
            val title = action.original?.name ?: action.edited?.name ?: when (action.type) {
                AgentValidatedActionType.SET_SETTING -> AgentSettingRegistry.definitions.firstOrNull { it.key == action.settingKey }?.description
                    ?: strings.getString(R.string.assistant_field_period_time)
                AgentValidatedActionType.SET_PERIOD_SETTINGS -> strings.getString(R.string.assistant_plan_title_period_settings)
                AgentValidatedActionType.SET_ADJUSTMENTS -> strings.getString(R.string.assistant_plan_title_adjustments)
                AgentValidatedActionType.ACTIVATE_SCHEDULE, AgentValidatedActionType.DELETE_SCHEDULE ->
                    facts.schedules.firstOrNull { it.id == action.scheduleId }?.name
                        ?: strings.getString(R.string.assistant_field_target_schedule)
                AgentValidatedActionType.OPEN_IMPORT -> strings.getString(R.string.assistant_plan_title_open_import)
                else -> action.scheduleName ?: agentSettingsPageLabel(action.settingsPage, strings)
            }
            ChangePreviewCard(title, foreground, badges = {
                agentChangeKinds(action).forEach { kind ->
                    val tone = when (kind) {
                        AgentChangeKind.MOVE -> ChangePreviewTone.Move
                        AgentChangeKind.DELETE -> ChangePreviewTone.Remove
                        AgentChangeKind.RENAME -> ChangePreviewTone.Rename
                        AgentChangeKind.ADD -> ChangePreviewTone.Add
                        else -> ChangePreviewTone.Edit
                    }
                    ChangePreviewBadge(kind.localizedLabel(strings), tone, foreground)
                }
            }) {
                agentChangeRows(action, facts, strings).forEach { row ->
                    ChangePreviewField(row.label, row.before, row.after, foreground)
                }
            }
        }
        preview.newConflicts.forEach { conflict ->
            Text(
                strings.getString(
                    R.string.assistant_plan_conflict_warning,
                    conflict.first.name,
                    conflict.second.name,
                    conflict.weeks.map(Int::toString).joinLocalized(strings),
                    conflict.periods.map(Int::toString).joinLocalized(strings)
                ),
                color = if (dark) Color(0xFFFFD36B) else Color(0xFF856100),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
