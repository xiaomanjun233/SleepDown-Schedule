package com.xiaomanjun.sleepdownschedule.feature.settings

import android.app.Application
import android.os.Build
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsPageScaffold
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodSchemeDraft
import com.xiaomanjun.sleepdownschedule.domain.schedule.SchedulePeriodSchemesDraft
import com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme
import com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodTime
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35], application = Application::class, qualifiers = "zh-rCN")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScheduleDetailPageUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun currentScheduleDetailRendersLoadedTimetableAndRemainsScrollable() = checkDetail(false)

    @Test @Config(sdk = [35], qualifiers = "zh-rCN")
    fun currentScheduleDetailSupportsCouiNativeToolbarAndControls() = checkDetail(true)

    @Test @Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-560dpi")
    fun notificationSwitchRowsUseTheOriginalRowHeightAndSingleClickOwner() {
        val config = defaultConfig().copy(darkMode = true, followSystemDarkMode = false)
        var reminders by mutableStateOf(true)
        var changes = 0
        compose.setContent {
            CompositionLocalProvider(LocalVisualEffects provides VisualEffectsState(
                effectiveMode = VisualEffectMode.Glow, couiKitAvailable = true)) {
                CouiSettingsPageScaffold(title = "通知设置", config = config, showBack = true) { _, source ->
                    ScheduleNotificationSettingsContent(
                        state = AppState(config = config), backdrop = source,
                        leadMinutes = "10", onLeadMinutesChange = {}, notificationsEnabled = reminders,
                        onNotificationsEnabledChange = { reminders = it; changes++ },
                        notificationMode = config.notificationMode, onNotificationModeChange = {},
                        liveUpdateChipTextMode = config.liveUpdateChipTextMode, onLiveUpdateChipTextModeChange = {},
                        liveUpdateActionsEnabled = true, onLiveUpdateActionsEnabledChange = {},
                        onPreviewLiveUpdate = {})
                }
            }
        }
        val density = org.robolectric.RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val quiet = compose.onNode(hasText("上课自动勿扰") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val remindersRow = compose.onNodeWithText("课程提醒")
        org.junit.Assert.assertEquals(48f * density, quiet.height, 1f)
        org.junit.Assert.assertEquals(48f * density, remindersRow.fetchSemanticsNode().boundsInRoot.height, 1f)
        val sound = compose.onNodeWithText("自动静音／震动").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(sound.height > quiet.height)
        writeSettingsVisualArtifact("notification-settings-native.png", compose.onRoot().captureToImage().asAndroidBitmap())
        remindersRow.performScrollTo().performClick()
        compose.runOnIdle { org.junit.Assert.assertFalse(reminders); org.junit.Assert.assertEquals(1, changes) }
        remindersRow.performTouchInput { click(Offset(width - 24f * density, height / 2f)) }
        compose.runOnIdle { org.junit.Assert.assertTrue(reminders); org.junit.Assert.assertEquals(2, changes) }
    }

    private fun checkDetail(native: Boolean) {
        val config = defaultConfig().copy(morningPeriodCount = 2, noonPeriodCount = 0,
            afternoonPeriodCount = 0, eveningPeriodCount = 0,
            darkMode = native, followSystemDarkMode = false)
        val periods = listOf(PeriodEntity(1, "08:00", "08:45"), PeriodEntity(2, "09:00", "09:45"))
        val state = AppState(config = config, periods = periods)
        var selections = 0
        var dateCommits = 0
        compose.setContent {
            CompositionLocalProvider(LocalVisualEffects provides VisualEffectsState(
                effectiveMode = if (native) VisualEffectMode.Glow else VisualEffectMode.LiquidGlass,
                couiKitAvailable = native)) {
            CouiSettingsPageScaffold(title = "当前课表详细设置", config = config, showBack = true) { _, pageBackdrop ->
                ScheduleSettingsContent(
                    state = state, backdrop = pageBackdrop.takeIf { Build.VERSION.SDK_INT >= 31 },
                    draftConfig = config, totalWeeks = "20", onTotalWeeksChange = {}, currentWeek = "1",
                    onWeekStartsOnSundayChange = {}, onHideEmptyWeekendsChange = {},
                    onShowNonCurrentWeekCoursesChange = {}, onTermStartDateChange = { dateCommits++ },
                    onStartNewTerm = {}, scheduleAdjustmentsJson = "", onScheduleAdjustmentsChange = {},
                    onOpenPeriodSchemes = { selections++ }, onOpenSpecialCourses = {}, error = null,
                )
            }
            }
        }
        compose.onNodeWithText("总周数").assertIsDisplayed()
        val weeksLabel = compose.onNodeWithText("总周数", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val autoLabel = compose.onNodeWithText("当前周次", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertEquals(weeksLabel.height, autoLabel.height, 1f)
        if (native) writeSettingsVisualArtifact("schedule-detail-native.png", compose.onRoot().captureToImage().asAndroidBitmap())
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("作息管理"))
        compose.onNodeWithText("作息管理").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(1, selections) }
        compose.onNodeWithText("学期开始日期").performScrollTo().performClick()
        if (native) compose.onNodeWithText("选择日期").assertDoesNotExist()
        else compose.onNodeWithText("选择日期").assertIsDisplayed()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        org.junit.Assert.assertEquals(android.view.Gravity.BOTTOM,
            dialog.window!!.attributes.gravity and android.view.Gravity.VERTICAL_GRAVITY_MASK)
        compose.onNodeWithText("确定").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(1, dateCommits) }
    }
}
