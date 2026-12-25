package com.xiaomanjun.sleepdownschedule.feature.agent

import android.app.Application
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE, application = Application::class)
class AgentConversationActionsTest {
    @Test fun ignoreRepeatedConfirmationAndPersistOnlyVerifiedActionsUntilUndo() {
        val context = RuntimeEnvironment.getApplication()
        val key = "17:setting-plan"
        val plan = AgentPlan(listOf(AgentValidatedAction(AgentValidatedActionType.SET_SETTING, summary = "设置")))
        val actions = AgentConversationActions(context, 1)
        var dispatches = 0
        lateinit var finish: (AgentPlanExecutionResult) -> Unit
        fun confirm() = actions.execute(key, plan, emptyList(), 17L) { _, callback ->
            dispatches++
            finish = callback
        }
        confirm()
        confirm()
        assertEquals(1, dispatches)
        assertTrue(key in actions.executing)
        val unverified = AgentPlanExecutionResult(true, null, false, "未验证")
        finish(unverified)
        assertFalse(key in actions.executing)
        assertFalse(key in actions.applied)
        assertFalse(key in AgentConversationActions(context, 1).applied)

        confirm()
        val verified = unverified.copy(verified = true, message = "已验证")
        finish(verified)
        confirm()
        assertEquals(2, dispatches)
        assertTrue(key in AgentConversationActions(context, 1).applied)
        assertFalse(key in AgentConversationActions(context, 2).applied)

        actions.undo(key) { it(verified.copy(success = false)) }
        assertTrue(key in actions.applied)
        actions.undo(key) { it(verified) }
        assertFalse(key in AgentConversationActions(context, 1).applied)
        actions.forgetFeedback(setOf(17L))
        assertFalse(key in actions.feedback)
    }
}
