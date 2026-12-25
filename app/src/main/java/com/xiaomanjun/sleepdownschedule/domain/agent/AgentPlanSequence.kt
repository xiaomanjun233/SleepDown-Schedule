package com.xiaomanjun.sleepdownschedule.domain.agent

import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType

internal val AgentValidatedActionType.isCourseWrite: Boolean
    get() = this == AgentValidatedActionType.ADD || this == AgentValidatedActionType.UPDATE ||
        this == AgentValidatedActionType.REPLACE || this == AgentValidatedActionType.DELETE

internal val AgentValidatedActionType.isSettingWrite: Boolean
    get() = this == AgentValidatedActionType.SET_SETTING || this == AgentValidatedActionType.SET_PERIOD_SETTINGS ||
        this == AgentValidatedActionType.SET_ADJUSTMENTS

/** Adjacent course and settings writes share a transaction. Navigation or a schedule change ends it. */
internal fun AgentPlan.executeInOrder(
    onResult: (AgentPlanExecutionResult) -> Unit,
    executeBatch: AgentActionHandler
) {
    if (actions.isEmpty()) {
        onResult(AgentPlanExecutionResult(false, null, false, "没有可执行操作"))
        return
    }

    fun submit(start: Int, complete: (AgentPlanExecutionResult) -> Unit) {
        var end = start
        while (end < actions.size) {
            val type = actions[end].type
            if (!type.isCourseWrite && !type.isSettingWrite) break
            end++
        }
        if (end == start) end++
        val batch = AgentPlan(actions.subList(start, end))
        if (end == actions.size) {
            executeBatch(batch, complete)
            return
        }
        executeBatch(batch) { result ->
            if (!result.success || !result.verified) {
                complete(result)
            } else {
                submit(end) { remaining ->
                    // Undo belongs to one transaction and cannot cover the preceding steps.
                    complete(remaining.copy(message = result.message + "\n" + remaining.message, undo = null))
                }
            }
        }
    }

    submit(0, onResult)
}
