package com.xiaomanjun.sleepdownschedule.feature.agent

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.xiaomanjun.sleepdownschedule.core.ai.*
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentBackgroundRunState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN")
class DayAgentProgressTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun instantToolAndPublicUpdateRemainVisibleThroughAnotherRound() {
        val compact = mutableStateOf(true)
        val state = mutableStateOf(DayAgentBackgroundRunState(running = true, statuses = listOf(AgentThinking)))
        compose.setContent { LazyColumn { dayAgentWork(state.value, compact.value, Color.Black) } }
        compose.onNodeWithText("正在思考").assertIsDisplayed()
        val tool = AgentRunStatus(AgentRunStatusIcon.SEARCH, "查找课程", phase = AgentItemPhase.RUNNING)
        val report = AgentRunStatus(AgentRunStatusIcon.THINKING, "中途报告", "已核对本周课程。", AgentItemPhase.COMMENT)
        compose.runOnIdle {
            val rows = state.value.statuses.withAgentStatus(tool)
                .withAgentStatus(tool.copy(phase = AgentItemPhase.DONE, elapsedMillis = 1))
                .withAgentStatus(report).withAgentStatus(AgentThinking)
            state.value = state.value.copy(statuses = rows)
        }
        compose.onNodeWithText("工具调用 · 查找课程 · 完成").assertIsDisplayed()
        compose.onNodeWithText("已核对本周课程。").assertIsDisplayed()
        compose.onNodeWithText("正在思考").assertIsDisplayed()
        compose.runOnIdle {
            compact.value = false
            state.value = state.value.copy(statuses = state.value.statuses.withAgentStatus(tool))
        }
        compose.onNodeWithText("工具调用 · 查找课程 · 进行中").assertIsDisplayed()
        compose.runOnIdle {
            state.value = state.value.copy(statuses = state.value.statuses
                .withAgentStatus(tool.copy(phase = AgentItemPhase.RETRIEVED, elapsedMillis = 0))
                .withAgentStatus(AgentGenerating))
        }
        compose.onNodeWithText("工具调用 · 查找课程 · 已复用").assertIsDisplayed()
        compose.onNodeWithText("正在生成结果").assertIsDisplayed()
        compose.onNodeWithText("正在思考").assertDoesNotExist()
    }
}
