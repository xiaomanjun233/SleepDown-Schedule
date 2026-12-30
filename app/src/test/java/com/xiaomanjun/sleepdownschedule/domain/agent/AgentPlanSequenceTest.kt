package com.xiaomanjun.sleepdownschedule.domain.agent

import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType.ACTIVATE_SCHEDULE
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType.ADD
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType.DELETE
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType.OPEN_IMPORT
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType.OPEN_SETTINGS
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType.SET_ADJUSTMENTS
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType.SET_PERIOD_SETTINGS
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType.SET_SETTING
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType.UPDATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPlanSequenceTest {
    private fun plan(vararg types: AgentValidatedActionType) =
        AgentPlan(types.map { AgentValidatedAction(it, summary = it.name) })

    private fun success(message: String) =
        AgentPlanExecutionResult(true, null, true, message, undo = {})

    @Test
    fun mixedWritesWaitForVerificationBeforeSwitchingSchedulesAndWritingAgain() {
        val submitted = mutableListOf<AgentPlan>()
        val callbacks = mutableListOf<(AgentPlanExecutionResult) -> Unit>()
        val results = mutableListOf<AgentPlanExecutionResult>()
        plan(ADD, SET_SETTING, UPDATE, ACTIVATE_SCHEDULE, SET_ADJUSTMENTS, DELETE)
            .executeInOrder({ results += it }) { batch, done ->
                submitted += batch
                callbacks += done
            }

        assertEquals(listOf(plan(ADD, SET_SETTING, UPDATE)), submitted)
        callbacks[0](success("已修改"))
        assertEquals(2, submitted.size)
        assertEquals(plan(ACTIVATE_SCHEDULE), submitted[1])
        callbacks[1](success("已切换"))
        assertEquals(3, submitted.size)
        assertEquals(plan(SET_ADJUSTMENTS, DELETE), submitted[2])
        assertTrue(results.isEmpty())
        callbacks[2](success("完成"))

        val result = results.single()
        assertTrue(result.success && result.verified)
        assertEquals("已修改\n已切换\n完成", result.message)
        assertNull(result.undo)
    }

    @Test
    fun failureOrMissingVerificationStopsBeforeOpeningImport() {
        for (stopped in listOf(
            AgentPlanExecutionResult(false, null, true, "失败"),
            AgentPlanExecutionResult(true, null, false, "未验证")
        )) {
            val submitted = mutableListOf<AgentPlan>()
            val results = mutableListOf<AgentPlanExecutionResult>()
            plan(ADD, OPEN_SETTINGS, OPEN_IMPORT).executeInOrder({ results += it }) { batch, done ->
                submitted += batch
                done(if (batch == plan(ADD)) success("已添加") else stopped)
            }
            assertEquals(listOf(plan(ADD), plan(OPEN_SETTINGS)), submitted)
            assertEquals(
                stopped.copy(message = "已添加\n" + stopped.message, committedActionCount = 1),
                results.single(),
            )
        }
    }

    @Test
    fun aSingleTransactionKeepsItsUndo() {
        val writes = plan(SET_PERIOD_SETTINGS, ADD)
        val result = success("完成")
        val results = mutableListOf<AgentPlanExecutionResult>()
        writes.executeInOrder({ results += it }) { batch, done ->
            assertEquals(writes, batch)
            done(result)
        }
        assertSame(result, results.single())
    }

    @Test
    fun emptyPlanDoesNotDispatch() {
        val results = mutableListOf<AgentPlanExecutionResult>()
        plan().executeInOrder({ results += it }) { _, _ -> error("Unexpected batch") }
        val result = results.single()
        assertFalse(result.success)
        assertFalse(result.verified)
        assertEquals("没有可执行操作", result.message)
    }
}
