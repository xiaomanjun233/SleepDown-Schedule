package com.xiaomanjun.sleepdownschedule.feature.course.management

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSwitchPane
import com.xiaomanjun.sleepdownschedule.feature.home.LocalHomePaneVisible
import com.xiaomanjun.sleepdownschedule.feature.home.rememberHomeSwitchMotion
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w1200dp-h840dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RetainedCoursePaneTest {
    @get:Rule val compose = createComposeRule()

    @Test fun discardedDraftDoesNotReturnWhenTheRetainedPaneReopens() = verifyReopen(save = false)

    @Test fun savedRenameIsTheNewBaselineWhenTheRetainedPaneReopens() = verifyReopen(save = true)

    private fun verifyReopen(save: Boolean) {
        val course = CourseEntity(
            id = 1, name = "数学", teacher = null, location = null, weekday = 1,
            periods = listOf(1), weeks = listOf(1), weekParity = WeekParity.ALL, note = null
        )
        val state = mutableStateOf(AppState(courses = listOf(course), loaded = true))
        val visible = mutableStateOf(true)
        var requestExit: ((() -> Unit) -> Unit)? = null
        compose.setContent {
            MaterialTheme {
                val motion = rememberHomeSwitchMotion(visible.value, "course-test")
                HomeSwitchPane(motion, secondary = true, retainContent = true) {
                    LandscapeCourseManagementPane(
                        visible = LocalHomePaneVisible.current.value,
                        state = state.value,
                        onSave = { _, replacements, complete ->
                            check(save)
                            state.value = state.value.copy(courses = replacements)
                            complete(true)
                        },
                        onDelete = { error("unexpected delete") },
                        onExitHandlerChange = { requestExit = it }
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        compose.onNode(hasSetTextAction() and hasText("数学")).performTextReplacement("草稿")
        compose.runOnIdle { requireNotNull(requestExit).invoke { visible.value = false } }
        compose.runOnIdle { requireNotNull(requestExit).invoke { error("replaced the original destination") } }
        compose.onNodeWithText(if (save) "保存并退出" else "不保存").performClick()
        compose.runOnIdle {
            check(!visible.value)
            check(requestExit == null) { "hidden editor still intercepts navigation" }
        }
        compose.runOnIdle { visible.value = true }
        val expected = if (save) "草稿" else "数学"
        compose.onNode(hasSetTextAction() and hasText(expected)).assertTextEquals(expected)
        compose.runOnIdle { requireNotNull(requestExit).invoke { visible.value = false } }
        compose.runOnIdle { check(!visible.value) { "the editor asked to discard the same changes twice" } }
    }
}
