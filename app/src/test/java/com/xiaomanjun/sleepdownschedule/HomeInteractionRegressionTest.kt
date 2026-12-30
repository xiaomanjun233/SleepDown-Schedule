package com.xiaomanjun.sleepdownschedule
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.core.ui.material.AddMenuAction
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAddMenuMorphPanel
import com.xiaomanjun.sleepdownschedule.feature.importing.*
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.*
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.ImportDraftSource
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w360dp-h800dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeInteractionRegressionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun mountingAnotherPreviewDoesNotRewriteTheCurrentTaskHistory() {
        val app = RuntimeEnvironment.getApplication()
        fun draft(name: String) = ImportDraft(defaultConfig(), defaultPeriods(), listOf(
            CourseEntity(name = name, teacher = null, location = null, weekday = 1, periods = listOf(1),
                weeks = listOf(1), weekParity = WeekParity.ALL, note = null)
        ), ImportDraftSource.AI_EDU)
        val progress = AiEduImportProgress(taskId = "B", attachmentTitle = "synthetic", finished = true)
        AiImportHistoryStore.record(app, draft("SyntheticB"), progress)
        val before = AiImportHistoryStore.load(app).single()
        AiEduImportProgressSession.update(progress)
        val other = draft("SyntheticA")
        compose.setContent { MaterialTheme {
            ConfirmScheduleScreen(draft = other, onCancel = {}, onConfirm = {})
        } }
        compose.waitForIdle()
        val after = AiImportHistoryStore.load(app).single()
        assertEquals(before.id, after.id)
        assertEquals(before.payload, after.payload)
        assertEquals("B", after.context?.taskId)
    }

    @Test fun menuExposesEveryActionAndHitsTheTopEdgeOfItsOwnRow() {
        var tapped = -1
        val actions = listOf("课程管理", "跳转周数", "课表设置", "多课表管理", "导入课表")
            .mapIndexed { index, label -> AddMenuAction(R.drawable.ic_courses, label) { tapped = index } }
        var showMode by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            val height = if (showMode) 277 else 176
            HomeAddMenuMorphPanel(null, defaultConfig(), if (showMode) actions else actions.take(4),
                HomeMode.Day, {}, { IntSize(194, height) }, { 1f }, { 1f }, interactive = true,
                shape = RectangleShape, modifier = Modifier.size(194.dp, height.dp).testTag("menu"),
                showModeSwitch = showMode)
        } }
        compose.onAllNodes(hasClickAction() and isEnabled()).assertCountEquals(7)
        compose.onNodeWithContentDescription("日视图").assertIsSelected()
        compose.onNodeWithText("课程管理").performClick()
        compose.runOnIdle { assertEquals(0, tapped); tapped = -1; showMode = false }
        listOf(8f, 47f).forEachIndexed { index, y ->
            compose.onNodeWithTag("menu").performTouchInput { click(Offset(95f, y.dp.toPx())) }
            compose.runOnIdle { assertEquals(index, tapped) }
        }
    }

    @Test fun longNamesLeaveRoomForApplyAndSideTapPublishesOnlyTheSettledCard() {
        val picker = SchedulePickerState().apply {
            phase = CustomizeUiState.Picker
            selectedScheduleId = 1
            orderIds.addAll(listOf(1, 2))
            snapshots[1] = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            snapshots[2] = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        }
        val longName = "我的课程表".repeat(4)
        var previewIds = emptyList<Int>()
        var customized = -1
        var applied = -1
        var shared = -1
        runBlocking {
            picker.chromeProgress.snapTo(1f)
            picker.enterProgress.snapTo(1f)
            picker.pageSpacingProgress.snapTo(1f)
        }
        val all = AppState(schedules = listOf(ScheduleProfileEntity(1, longName, true), ScheduleProfileEntity(2, "B")),
            loaded = true, allPeriods = defaultPeriods(1) + defaultPeriods(2), allConfigs = listOf(defaultConfig(1), defaultConfig(2)))
        compose.setContent { MaterialTheme {
            SchedulePickerOverlay(picker, all, null, { picker.selectedScheduleId = it }, { applied = it },
                {}, {}, {}, { id, _, _ -> shared = id }, { customized = it }, { _, _ -> }, {},
                preparePreviews = { previewIds = it })
        } }
        compose.onNodeWithText("应用").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText(longName).assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(1, 2), previewIds) }
        assertTrue(compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
            .fetchSemanticsNodes().isNotEmpty())
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { click(Offset(340.dp.toPx(), 375.dp.toPx())) }
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithText("应用").assertIsNotEnabled()
        compose.onNodeWithText("课表设置").assertIsNotEnabled()
        compose.onNodeWithContentDescription("分享课表").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, picker.selectedScheduleId) }
        compose.mainClock.advanceTimeBy(900)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("B").assertIsDisplayed()
        compose.onNodeWithText("课表设置").performClick()
        compose.onNodeWithText("应用").performClick()
        compose.onNodeWithContentDescription("分享课表").performClick()
        compose.onNodeWithText("分享 JSON 文件").performClick()
        compose.runOnIdle {
            assertEquals(listOf(2, 1), previewIds)
            assertEquals(2, customized)
            assertEquals(2, applied)
            assertEquals(2, shared)
        }
    }
}
