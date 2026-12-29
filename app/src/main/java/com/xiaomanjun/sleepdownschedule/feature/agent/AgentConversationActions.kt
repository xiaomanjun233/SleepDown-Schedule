package com.xiaomanjun.sleepdownschedule.feature.agent

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.model.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentActionHandler
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType

/** Keys are persisted per message. Mixed course/settings changes execute courses first. */
internal fun agentConfirmationPlan(actions: List<AgentValidatedAction>): Pair<String, AgentPlan>? {
    if (actions.isEmpty()) return null
    val courses = mutableListOf<AgentValidatedAction>()
    val settings = mutableListOf<AgentValidatedAction>()
    for (action in actions) {
        when (action.type) {
            AgentValidatedActionType.ADD, AgentValidatedActionType.UPDATE,
            AgentValidatedActionType.REPLACE, AgentValidatedActionType.DELETE -> courses += action
            AgentValidatedActionType.SET_SETTING, AgentValidatedActionType.SET_PERIOD_SETTINGS,
            AgentValidatedActionType.SET_ADJUSTMENTS -> settings += action
            else -> {
                val key = if (actions.size == 1) "single-0" else "workflow-plan"
                return key to AgentPlan(actions)
            }
        }
    }
    return when {
        courses.isEmpty() -> "setting-plan" to AgentPlan(settings)
        settings.isEmpty() -> "course-plan" to AgentPlan(courses)
        else -> "combined-plan" to AgentPlan(courses + settings)
    }
}

internal fun AgentPlan.opensAnotherScreen() = actions.any {
    it.type == AgentValidatedActionType.OPEN_SETTINGS ||
        it.type == AgentValidatedActionType.OPEN_IMPORT ||
        it.type == AgentValidatedActionType.ACTIVATE_SCHEDULE
}

/** One schedule owns execution and undo. The dialog owns date-specific proposal snapshots. */
internal class AgentConversationActions(private val context: Context, private val scheduleId: Int) {
    var applied by mutableStateOf(DayAgentPreferences.getAppliedActions(context, scheduleId))
        private set
    var executing by mutableStateOf(emptySet<String>())
        private set
    var feedback by mutableStateOf(emptyMap<String, AgentPlanExecutionResult>())
        private set

    fun forgetFeedback(deletedIds: Set<Long>) {
        feedback = feedback.filterKeys { it.substringBefore(':').toLongOrNull() !in deletedIds }
    }

    fun execute(
        key: String,
        plan: AgentPlan,
        messages: List<AgentMessageEntity>,
        replyId: Long,
        onAction: AgentActionHandler
    ) {
        if (key in applied || key in executing) return
        executing += key
        onAction(plan.withImportAttachment(messages, replyId)) { result ->
            executing -= key
            feedback = feedback + (key to result)
            if (result.success && result.verified) {
                applied += key
                DayAgentPreferences.markActionApplied(context, scheduleId, key)
            }
        }
    }

    fun undo(key: String, revert: ((AgentPlanExecutionResult) -> Unit) -> Unit) {
        if (key !in applied || key in executing) return
        executing += key
        revert { result ->
            executing -= key
            feedback = feedback + (key to result)
            if (result.success) {
                applied -= key
                DayAgentPreferences.unmarkActionApplied(context, scheduleId, key)
            }
        }
    }

    private fun AgentPlan.withImportAttachment(messages: List<AgentMessageEntity>, replyId: Long): AgentPlan {
        if (actions.none { it.type == AgentValidatedActionType.OPEN_IMPORT }) return this
        val input = messages.lastOrNull { it.role == "user" && it.id < replyId } ?: return this
        val file = agentImportAttachmentFile(context.filesDir, input.content) ?: return this
        return AgentPlan(actions.map { action ->
            if (action.type == AgentValidatedActionType.OPEN_IMPORT) {
                action.copy(importAttachmentUri = Uri.fromFile(file).toString())
            } else action
        })
    }
}
