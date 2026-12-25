package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Shared profile lifecycle hooks wired from the app assembly layer so Agent profile commands
 * reuse the exact same create/activate/delete + wallpaper-cleanup + refresh pipeline as the UI
 * without introducing a `feature.agent -> feature.schedule` dependency cycle.
 */
internal interface AgentScheduleProfileOps {
    suspend fun createScheduleProfile(name: String, activate: Boolean, verify: suspend (Int) -> Unit): Int
    suspend fun activateScheduleProfile(scheduleId: Int, verify: suspend () -> Unit)
    suspend fun deleteScheduleProfile(scheduleId: Int, verify: suspend () -> Unit)
}

/**
 * Agent-facing course plan and schedule profile actions with post-write readback verification.
 * Schedule profile mutations delegate through [AgentScheduleProfileOps] so wallpaper cleanup and
 * refresh choreography live in one place; creating a schedule deliberately does not switch to it
 * so subsequent facts still belong to the timetable the user was inspecting.
 */
internal class AgentScheduleActions(
    private val repository: ScheduleRepository,
    private val profileOps: AgentScheduleProfileOps,
    private val scope: CoroutineScope,
    private val requestRefresh: () -> Unit,
    private val onMessage: (String) -> Unit,
) {
    fun executeAgentPlan(
        actions: List<AgentValidatedAction>,
        onResult: (AgentPlanExecutionResult) -> Unit = {},
    ) = scope.launch {
        val result = repository.executeAgentPlan(AgentPlan(actions))
        if (result.success) requestRefresh()
        onMessage(result.message)
        onResult(result)
    }

    fun openAgentPage(
        onResult: (AgentPlanExecutionResult) -> Unit,
        open: (AppState) -> Unit,
    ) = scope.launch {
        val error = runCatching { open(repository.snapshot()) }.exceptionOrNull()
        onResult(
            AgentPlanExecutionResult(
                success = error == null,
                preview = null,
                verified = error == null,
                message = if (error == null) "页面已打开" else "打开页面失败：${error.message ?: "请重试"}",
            )
        )
    }

    fun createScheduleFromAgent(
        name: String,
        onResult: (AgentPlanExecutionResult) -> Unit,
    ) = scope.launch {
        val error = runCatching {
            profileOps.createScheduleProfile(name = name, activate = false) { createdId ->
                check(repository.snapshot().schedules.any { it.id == createdId && it.name == name.trim().take(30) }) {
                    "创建后的课表未通过回读校验"
                }
            }
        }.exceptionOrNull()
        onResult(
            AgentPlanExecutionResult(
                success = error == null,
                preview = null,
                verified = error == null,
                message = if (error == null) {
                    "已创建课表「$name」，当前仍在使用原课表；需要切换请再确认"
                } else {
                    "创建课表失败：${error.message ?: "未知错误"}"
                },
            )
        )
    }

    fun activateScheduleFromAgent(
        scheduleId: Int,
        onResult: (AgentPlanExecutionResult) -> Unit,
    ) = scope.launch {
        val error = runCatching {
            profileOps.activateScheduleProfile(scheduleId) {
                check(repository.snapshot().config.id == scheduleId) { "切换后的课表未通过回读校验" }
            }
        }.exceptionOrNull()
        onResult(
            AgentPlanExecutionResult(
                success = error == null,
                preview = null,
                verified = error == null,
                message = if (error == null) "已切换到目标课表" else "切换课表失败：${error.message ?: "目标课表不存在"}",
            )
        )
    }

    fun deleteScheduleFromAgent(
        scheduleId: Int,
        onResult: (AgentPlanExecutionResult) -> Unit,
    ) = scope.launch {
        if (repository.snapshot().schedules.size <= 1) {
            onResult(
                AgentPlanExecutionResult(
                    success = false,
                    preview = null,
                    verified = false,
                    message = "当前仅剩一个课表，无法删除；已为你保留使用中的课表",
                )
            )
            return@launch
        }
        val error = runCatching {
            profileOps.deleteScheduleProfile(scheduleId) {
                check(repository.snapshot().schedules.none { it.id == scheduleId }) { "删除后的课表未通过回读校验" }
            }
        }.exceptionOrNull()
        onResult(
            AgentPlanExecutionResult(
                success = error == null,
                preview = null,
                verified = error == null,
                message = if (error == null) "已删除课表" else "删除课表失败：${error.message ?: "未知错误"}",
            )
        )
    }
}
