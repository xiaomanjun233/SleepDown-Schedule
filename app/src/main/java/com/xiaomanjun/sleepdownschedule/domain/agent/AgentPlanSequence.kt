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

    fun submit(start: Int, committedSoFar: Int, prefixMessages: List<String>, complete: (AgentPlanExecutionResult) -> Unit) {
        var end = start
        while (end < actions.size) {
            val type = actions[end].type
            if (!type.isCourseWrite && !type.isSettingWrite) break
            end++
        }
        if (end == start) end++
        val batch = AgentPlan(actions.subList(start, end))
        executeBatch(batch) { result ->
            // Single-batch plans return the exact transaction result and undo handle untouched.
            if (start == 0 && end == actions.size) {
                complete(result)
                return@executeBatch
            }
            val batchSucceeded = result.success && result.verified
            val newlyCommitted = if (batchSucceeded) batch.actions.size
            else result.committedActionCount.coerceIn(0, batch.actions.size)
            val totalCommitted = committedSoFar + newlyCommitted
            val combinedMessage = (prefixMessages + result.message).joinToString("\n")
            if (!batchSucceeded) {
                complete(
                    result.copy(
                        message = combinedMessage,
                        undo = if (committedSoFar == 0) result.undo else null,
                        committedActionCount = totalCommitted,
                    )
                )
            } else if (end == actions.size) {
                complete(
                    result.copy(
                        message = combinedMessage,
                        undo = if (committedSoFar == 0) result.undo else null,
                        committedActionCount = totalCommitted,
                    )
                )
            } else {
                submit(end, totalCommitted, prefixMessages + result.message, complete)
            }
        }
    }

    submit(0, 0, emptyList(), onResult)
}
