package com.xiaomanjun.sleepdownschedule.feature.conversation

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.xiaomanjun.sleepdownschedule.core.ai.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentRunTraceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val running = AgentRunStatus(AgentRunStatusIcon.SEARCH, "查找课程", phase = AgentItemPhase.RUNNING)

    @Test fun repeatedCallsKeepTheirOwnRowsAndStopDoesNotClaimSuccess() {
        val done = running.copy(phase = AgentItemPhase.DONE, elapsedMillis = 1100)
        val ticker = running.copy(text = "等待模型响应", phase = AgentItemPhase.WORKING)
        val events = listOf(ticker, running, ticker, done, running, done, running)
        val trace = events.fold(emptyList<AgentRunStatus>()) { rows, item -> rows.withAgentStatus(item) }
        assertEquals(listOf(done, done, running), trace)
        val check = AgentRunStatus(AgentRunStatusIcon.THINKING, "核对操作意图")
        assertEquals(listOf(done, check), listOf(running, check).withAgentStatus(done).settledAgentTrace())
        val stopped = trace.settledAgentTrace(stopped = true)
        assertEquals(AgentItemPhase.STOPPED, stopped.last().phase)
        assertEquals("已停止 · 3 步", agentTraceLabel(stopped, false, false, true))
        assertEquals("本轮未完成 · 3 步 · 1 步未完成", agentTraceLabel(trace.settledAgentTrace(), false, true, false))
    }

    @Test fun expandingShowsPublicProgressAndMeasuredResultsThenCollapses() {
        val expanded = mutableStateOf(false)
        val items = listOf(
            running.copy(phase = AgentItemPhase.COMMENT, detail = "正在核对周次"),
            running.copy(phase = AgentItemPhase.RETRIEVED),
            running.copy(phase = AgentItemPhase.DONE, elapsedMillis = 2450)
        )
        compose.setContent {
            AgentRunTrace(items, expanded.value, Color.Black, false, { expanded.value = !expanded.value })
        }
        val header = compose.onNodeWithText("处理记录 · 2 步")
        compose.onNodeWithText("正在核对周次").assertDoesNotExist()
        header.performClick()
        compose.onNodeWithText("正在核对周次").assertIsDisplayed()
        compose.onNodeWithText("查找课程 · 已复用").assertIsDisplayed()
        compose.onNodeWithText("查找课程 · 完成 · 2 秒").assertIsDisplayed()
        header.performClick()
        compose.onNodeWithText("正在核对周次").assertDoesNotExist()
    }
}
