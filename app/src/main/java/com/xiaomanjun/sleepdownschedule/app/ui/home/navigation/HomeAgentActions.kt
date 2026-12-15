package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import android.content.Context
import android.net.Uri
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.app.ui.agentSettingsPage
import com.xiaomanjun.sleepdownschedule.app.ui.openHomeSettingsDetail
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentActionHandler
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.domain.agent.executeInOrder
import com.xiaomanjun.sleepdownschedule.domain.agent.isSettingWrite
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType

/** The home host supplies the destinations for a confirmed assistant plan. */
internal fun homeAgentActions(
    context: Context,
    viewModel: ScheduleViewModel,
    importRoute: HomeImportRoute,
    openScheduleAdjustments: (ScheduleConfigEntity) -> Unit,
    openPersonalization: () -> Unit
): AgentActionHandler = { plan, onResult ->
    plan.executeInOrder(onResult) { batch, done ->
        val actions = batch.actions
        val action = actions.first()
        when (action.type) {
            AgentValidatedActionType.ADD,
            AgentValidatedActionType.UPDATE,
            AgentValidatedActionType.REPLACE,
            AgentValidatedActionType.DELETE,
            AgentValidatedActionType.SET_SETTING,
            AgentValidatedActionType.SET_PERIOD_SETTINGS,
            AgentValidatedActionType.SET_ADJUSTMENTS -> {
                if (actions.any { it.type.isSettingWrite }) viewModel.executeAgentSettingPlan(actions, done)
                else viewModel.executeAgentPlan(actions, done)
            }
            AgentValidatedActionType.OPEN_SETTINGS -> viewModel.openAgentPage(done) { current ->
                if (action.settingsPage == "SCHEDULE_ADJUSTMENTS") {
                    openScheduleAdjustments(current.config)
                } else if (action.settingsPage == "PERSONALIZATION") {
                    openPersonalization()
                } else agentSettingsPage(action.settingsPage)?.let { page ->
                    context.openHomeSettingsDetail(page, current.config.id)
                }
            }
            AgentValidatedActionType.OPEN_IMPORT -> {
                val opened = importRoute.open(action.importText,
                    listOfNotNull(action.importAttachmentUri?.let(Uri::parse)))
                done(
                    AgentPlanExecutionResult(
                        success = opened,
                        preview = null,
                        verified = opened,
                        message = if (opened) "已打开导入页" else "暂时无法打开导入页"
                    )
                )
            }
            AgentValidatedActionType.CREATE_SCHEDULE ->
                viewModel.createScheduleFromAgent(action.scheduleName.orEmpty(), done)
            AgentValidatedActionType.ACTIVATE_SCHEDULE ->
                action.scheduleId?.let { viewModel.activateScheduleFromAgent(it, done) }
                    ?: done(
                        AgentPlanExecutionResult(false, null, false, "目标课表不存在，请重新读取课表列表")
                    )
            AgentValidatedActionType.DELETE_SCHEDULE ->
                action.scheduleId?.let { viewModel.deleteScheduleFromAgent(it, done) }
                    ?: done(
                        AgentPlanExecutionResult(false, null, false, "目标课表不存在，请重新读取课表列表")
                    )
        }
    }
}
