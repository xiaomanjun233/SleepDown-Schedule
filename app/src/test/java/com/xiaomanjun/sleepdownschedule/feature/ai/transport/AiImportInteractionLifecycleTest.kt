package com.xiaomanjun.sleepdownschedule.feature.ai.transport

import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AiImportInteractionLifecycleTest {
    @Test
    fun markCancelledRejectsLatePublishWithCancellationException() {
        val interaction = AiImportInteraction("导入课表")
        val delivered = CopyOnWriteArrayList<String>()
        interaction.onActivity = { delivered += it.text }

        interaction.publishActivity("开始读取")
        interaction.markCancelled()

        assertThrows(CancellationException::class.java) {
            interaction.publishActivity("取消后的迟到状态")
        }
        assertEquals(listOf("开始读取"), delivered)
    }

    @Test
    fun closeCancelsPendingDelayedActivityWithoutMarkingCancelled() = runBlocking {
        val interaction = AiImportInteraction("导入课表")
        val delivered = CopyOnWriteArrayList<String>()
        interaction.onActivity = { delivered += it.text }

        // First status emits immediately; the second is throttled and scheduled on activityScope.
        interaction.publishActivity("开始读取")
        interaction.publishActivity("正在整理")
        interaction.close()

        // Closing after normal completion must not look like user cancellation.
        interaction.checkActive()

        // Wait past the publisher throttle interval and confirm the closed scope never fires.
        delay(800)
        assertEquals(listOf("开始读取"), delivered)

        // Late publish calls after close stay silent no-ops.
        interaction.publishActivity("已完成后的迟到状态")
        delay(50)
        assertEquals(listOf("开始读取"), delivered)
    }

    @Test
    fun acceptSteeringSuspendInvokesSuspendingCallbackWithoutBlocking() = runBlocking {
        val interaction = AiImportInteraction("导入课表")
        val recorded = mutableListOf<String>()
        interaction.onAcceptedInputSuspend = { input ->
            delay(5)
            recorded += "suspend:${input.text}"
        }
        interaction.onAcceptedInput = { input ->
            recorded += "sync:${input.text}"
        }
        interaction.mailbox.submit(AgentTaskInput("改成实验楼"), AgentMailbox.Mode.STEER)

        val accepted = interaction.acceptSteeringSuspend()
        assertEquals(1, accepted.size)
        assertEquals(listOf("suspend:改成实验楼", "sync:改成实验楼"), recorded)
        interaction.close()
        assertTrue(accepted.single().text == "改成实验楼")
    }
}
