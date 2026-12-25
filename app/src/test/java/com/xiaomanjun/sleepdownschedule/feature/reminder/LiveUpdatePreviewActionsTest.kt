package com.xiaomanjun.sleepdownschedule.feature.reminder

import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler.LiveUpdatePreviewResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveUpdatePreviewActionsTest {
    @Test
    fun previewMessageClampsLeadMinutesAndMapsEveryResult() {
        assertEquals(
            "已启动测试实时活动（1分钟倒计时）",
            LiveUpdatePreviewActions.previewMessage(LiveUpdatePreviewResult.POSTED, 0)
        )
        assertEquals(
            "已启动测试实时活动（30分钟倒计时）",
            LiveUpdatePreviewActions.previewMessage(LiveUpdatePreviewResult.POSTED, 90)
        )
        assertTrue(
            LiveUpdatePreviewActions.previewMessage(LiveUpdatePreviewResult.NOTIFICATIONS_UNAVAILABLE, 10)
                .contains("通知权限")
        )
        assertTrue(
            LiveUpdatePreviewActions.previewMessage(LiveUpdatePreviewResult.VENDOR_HANDLES_PREVIEW, 10)
                .contains("流体云")
        )
        assertTrue(
            LiveUpdatePreviewActions.previewMessage(LiveUpdatePreviewResult.DELIVERY_FAILED, 10)
                .contains("发送失败")
        )
        assertTrue(
            LiveUpdatePreviewActions.previewMessage(LiveUpdatePreviewResult.ISLAND_PRIVILEGE_REQUIRED, 10)
                .contains("Shizuku")
        )
        assertTrue(
            LiveUpdatePreviewActions.previewMessage(LiveUpdatePreviewResult.ISLAND_FOCUS_REQUIRED, 10)
                .contains("超级岛")
        )
    }
}
