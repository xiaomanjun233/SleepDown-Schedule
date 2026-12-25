package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentConfirmationPlanTest {
    private fun action(type: AgentValidatedActionType) = AgentValidatedAction(type, summary = type.name)
    private val setting = action(AgentValidatedActionType.SET_SETTING)
    private val add = action(AgentValidatedActionType.ADD)
    private val delete = action(AgentValidatedActionType.DELETE)
    private val open = action(AgentValidatedActionType.OPEN_IMPORT)

    @Test fun persistedKeysAndMixedPlanOrderRemainStable() {
        assertNull(agentConfirmationPlan(emptyList()))
        assertEquals("setting-plan", agentConfirmationPlan(listOf(setting))?.first)
        assertEquals("course-plan", agentConfirmationPlan(listOf(delete, add))?.first)
        val mixed = requireNotNull(agentConfirmationPlan(listOf(setting, delete, add)))
        assertEquals("combined-plan", mixed.first)
        assertEquals(listOf(delete, add, setting), mixed.second.actions)
    }

    @Test fun workflowKeepsInputOrderIncludingScreenChanges() {
        assertEquals("single-0", agentConfirmationPlan(listOf(open))?.first)
        val actions = listOf(setting, open, add)
        val workflow = requireNotNull(agentConfirmationPlan(actions))
        assertEquals("workflow-plan", workflow.first)
        assertEquals(actions, workflow.second.actions)
    }
}
