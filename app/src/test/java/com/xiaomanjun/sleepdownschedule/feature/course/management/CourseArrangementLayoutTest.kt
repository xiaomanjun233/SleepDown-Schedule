package com.xiaomanjun.sleepdownschedule.feature.course.management

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseCardColorMode
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.app.ui.ProvideVisualMaterials
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods
import com.xiaomanjun.sleepdownschedule.feature.settings.writeSettingsVisualArtifact
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-420dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CourseArrangementLayoutTest {
    @get:Rule val compose = createComposeRule()

    private val first = CourseEntity(id = 1, name = "高等数学", weekday = 1, periods = listOf(1, 2),
        weeks = (1..16).toList(), weekParity = WeekParity.ALL, location = "教学楼 A203",
        teacher = "李老师", note = "带上习题册")
    private val second = first.copy(id = 2, weekday = 3, periods = listOf(5), weeks = (1..8).toList(),
        location = "实验楼 B105", teacher = "陈老师", note = null)
    private var requestExit: ((() -> Unit) -> Unit)? = null
    private var saved: List<CourseEntity>? = null

    private fun show(mode: VisualEffectMode) {
        val state = AppState(courses = listOf(first, second), periods = defaultPeriods(1), loaded = true,
            config = defaultConfig().copy(courseCardColorMode = CourseCardColorMode.COLORFUL, totalWeeks = 20))
        val group = buildManagedCourseGroups(state.courses).single()
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalVisualEffects provides VisualEffectsState(
                    effectiveMode = mode, couiKitAvailable = true)) {
                    ProvideVisualMaterials(glowEnabled = mode == VisualEffectMode.Glow) {
                        CourseManagementDetailPage(group, state, onBack = {},
                            onSave = { _, replacements, done -> saved = replacements; done(true) },
                            onExitHandlerChange = { requestExit = it })
                    }
                }
            }
        }
        compose.waitForIdle()
        writeSettingsVisualArtifact("arrangements-$mode.png", compose.onRoot().captureToImage().asAndroidBitmap())
        compose.onNodeWithText("上课安排 1").assertIsDisplayed()
        compose.onNodeWithText("上课安排 2").assertIsDisplayed()
        compose.onNodeWithText("上课时间").assertDoesNotExist()
        compose.onAllNodesWithText("课程信息").assertCountEquals(1)
        fun bounds(label: String) = compose.onAllNodesWithText(label)[0].fetchSemanticsNode().boundsInRoot
        val rows = listOf("星期" to "节次", "周次" to "地点", "教师" to "备注")
        var previousBottom = 0f
        for ((left, right) in rows) {
            val a = bounds(left)
            val b = bounds(right)
            assertTrue(a.top >= previousBottom && a.right <= b.left)
            assertEquals(a.top, b.top, 1f)
            assertEquals(a.width, b.width, 1f)
            previousBottom = a.bottom
        }
    }

    private fun dialogButton(label: String) =
        compose.onNode(hasText(label) and hasAnyAncestor(isDialog()) and hasClickAction())

    private fun save() {
        compose.runOnIdle { assertNull(saved); requireNotNull(requestExit).invoke {} }
        compose.onNodeWithText("保存并退出").performClick()
        compose.waitForIdle()
    }

    @Test fun editingTheSecondArrangementDoesNotOverwriteTheFirst() {
        show(VisualEffectMode.Glow)
        compose.onNodeWithText("陈老师").performClick()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("周老师")
        dialogButton("完成").performClick()
        compose.onNodeWithText("周老师").assertIsDisplayed()
        compose.onNodeWithText("教学楼 A203").performClick()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("改动")
        dialogButton("取消").performClick()
        compose.onNodeWithText("教学楼 A203").assertIsDisplayed()
        save()
        assertEquals("李老师", saved?.first()?.teacher)
        assertEquals("教学楼 A203", saved?.first()?.location)
        assertEquals("周老师", saved?.last()?.teacher)
    }

    @Test fun weekdayReplacesTheOldDayAndWeekPresetsRemainMultiSelect() {
        show(VisualEffectMode.LiquidGlass)
        compose.onNodeWithText("周一").performClick()
        dialogButton("周五").performClick()
        dialogButton("确定").performClick()
        compose.onNodeWithText("周五").assertIsDisplayed()
        compose.onAllNodesWithText("周次")[0].performClick()
        dialogButton("单周").performClick()
        dialogButton("确定").performClick()
        save()
        assertEquals(5, saved?.first()?.weekday)
        assertEquals((1..16 step 2).toList(), saved?.first()?.weeks)
        assertEquals(second.weekday, saved?.last()?.weekday)
        assertEquals(second.weeks, saved?.last()?.weeks)
    }
}
