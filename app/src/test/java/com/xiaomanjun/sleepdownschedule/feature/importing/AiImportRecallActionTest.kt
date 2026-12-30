package com.xiaomanjun.sleepdownschedule.feature.importing

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownSettingsTheme
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods
import com.xiaomanjun.sleepdownschedule.feature.importing.progress.AiEduImportProgressPage
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w411dp-h891dp-port", shadows = [LayoutShadowWebView::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiImportRecallActionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val config = defaultConfig()
    private val originalDraft = ImportDraft(
        config,
        defaultPeriods(),
        listOf(CourseEntity(1, "高等数学", "张老师", "A101", 1, listOf(1, 2), (1..16).toList(), WeekParity.ALL, null))
    )
    private val revisedDraft = originalDraft.copy(
        courses = listOf(originalDraft.courses.single().copy(name = "线性代数"))
    )

    @After
    fun cleanup() {
        AiEduImportProgressSession.update(null)
    }

    @Test
    fun rollbackAiImportToTurnRestoresPreviousCheckpointAndPrompt() {
        val turn0Payload = draftToPayload(originalDraft).toString()
        val turn1Payload = draftToPayload(revisedDraft).toString()
        val cp0 = AiImportCheckpoint.create("task-2", originalDraft, "第一版")
        val cp1 = AiImportCheckpoint.create("task-2", revisedDraft, "第二版")
        val progress = AiEduImportProgress(
            taskId = "task-2",
            userPrompt = "改成线性代数",
            assistantMessage = "已改成线性代数",
            conversationTurns = listOf(
                AiEduImportConversationTurn(
                    userPrompt = "帮我导入课表",
                    artifactPayload = turn0Payload,
                    assistantMessage = "已识别高等数学"
                )
            ),
            checkpoints = listOf(cp0, cp1),
            selectedCheckpointId = cp1.id,
            finished = true
        )

        val recalledRevision = rollbackAiImportToTurn(progress, targetTurnIndex = 1, config = config, allowRestartInitial = false)
        assertNotNull(recalledRevision)
        assertEquals("改成线性代数", recalledRevision!!.recalledPrompt)
        assertEquals("帮我导入课表", recalledRevision.progress.userPrompt)
        assertEquals("已识别高等数学", recalledRevision.progress.assistantMessage)
        assertTrue(recalledRevision.progress.conversationTurns.isEmpty())
        assertEquals(turn0Payload, recalledRevision.progress.checkpoints.single().payload)
        assertEquals("高等数学", recalledRevision.restoredDraft!!.courses.single().name)

        assertNull(rollbackAiImportToTurn(progress, targetTurnIndex = 0, config = config, allowRestartInitial = false))
        val recalledInitial = rollbackAiImportToTurn(progress, targetTurnIndex = 0, config = config, allowRestartInitial = true)
        assertNotNull(recalledInitial)
        assertEquals("帮我导入课表", recalledInitial!!.recalledPrompt)
        assertTrue(recalledInitial.progress.checkpoints.isEmpty())
        assertNull(recalledInitial.restoredDraft)
        assertFalse(recalledInitial.progress.requestSent)
    }

    @Test
    fun conversationUiExposesCopyAndRecallAndPrefillsInputOnRecall() {
        AiEduImportProgressSession.beginTask(
            AiEduImportProgress(
                taskId = "t1",
                userPrompt = "帮我按规则导入这份课表",
                assistantMessage = "已识别高等数学",
                finished = true
            ),
            baseDraft = originalDraft
        )
        val first = checkNotNull(AiEduImportProgressSession.progress.value)
        val archivedTurn = archiveImportTurn(first, originalDraft)
        AiEduImportProgressSession.beginTask(
            first.copy(
                taskId = "t2",
                userPrompt = "把周次改成1到8周",
                assistantMessage = "已更新为1到8周",
                conversationTurns = archivedTurn,
                finished = true
            ),
            baseDraft = revisedDraft,
            preserveCheckpointsFromTaskId = first.taskId
        )

        compose.setContent {
            MaterialTheme {
                SleepDownSettingsTheme(config) {
                    AiEduImportProgressPage(config = config, onClose = {}, showHistoryAction = false)
                }
            }
        }
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription("复制").assertCountEquals(4)
        compose.onAllNodesWithContentDescription("撤回重发").onLast().performClick()
        compose.waitForIdle()
        val input = compose.onNode(hasSetTextAction())
        input.assertTextContains("把周次改成1到8周")
        compose.onNodeWithText("已识别高等数学").assertExists()
    }
}
