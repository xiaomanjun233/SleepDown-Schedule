package com.xiaomanjun.sleepdownschedule.feature.course.editor

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCourseEditing
import com.xiaomanjun.sleepdownschedule.ui.chrome.LocalEditingCourseId
import com.xiaomanjun.sleepdownschedule.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.home.day.CourseCard
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekCourseBlock
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekCourseCardGeometry
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekGridEditActions
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CourseCardHandoffTest {
    @get:Rule val compose = createComposeRule()

    @Test fun dayCardKeepsWrappedTextAndOutline() = checkHandoff(HomeMode.Day)
    @Test fun weekCardKeepsNarrowTextAndOutline() = checkHandoff(HomeMode.Week)

    private fun checkHandoff(mode: HomeMode) {
        val course = CourseEntity(
            id = 7, name = "Introduction to Computer Science", teacher = "Taylor",
            location = "B-201", weekday = 1, periods = listOf(1, 2),
            weeks = listOf(1), weekParity = WeekParity.ALL, note = "Bring your notes"
        )
        val state = AppState(courses = listOf(course), loaded = true)
        val gate = CompletableDeferred<Unit>()
        lateinit var editing: HomeCourseEditing
        val day = mode == HomeMode.Day
        compose.setContent {
            val scope = rememberCoroutineScope()
            editing = remember { HomeCourseEditing(scope) }
            val session = editing.registry.active
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    CompositionLocalProvider(
                        LocalCourseEditorFlightRegistry provides editing.flights,
                        LocalEditingCourseId provides session.renderedCourseId
                    ) {
                        Box(Modifier.offset(20.dp, 80.dp).width(if (day) 320.dp else 58.dp).testTag("source")) {
                            if (day) {
                                CourseCard(course, state.periods, config = state.config, displayedWeek = 1,
                                    onClick = { editing.open(course, 1, it, mode) })
                            } else {
                                WeekCourseBlock(
                                    course, state.periods, WeekCourseCardGeometry(148.dp, 0.dp, gridColumnWidth = 62.dp),
                                    null, state.config, remember { mutableFloatStateOf(0f) },
                                    editActions = WeekGridEditActions(onCourseClick = { clicked, bounds ->
                                        editing.open(clicked, 1, bounds, mode)
                                    })
                                )
                            }
                        }
                    }
                    CourseEditorContainerOverlayHost(
                        session.request, state, null, state.config, rememberHomeAdaptiveMetrics(),
                        awaitOpeningGate = { gate.await() },
                        onDismissRequest = editing::close, onSave = { _, _, _ -> },
                        onCopy = { _, _ -> }, onCreate = { _, _ -> }, onDelete = { _, _ -> },
                        motionState = session.motion,
                        onRenderedCourseIdChange = { session.renderedCourseId = it },
                        onPhaseChange = { if (it == CourseEditorOverlayPhase.Idle) editing.registry.finish(session) }
                    )
                }
            }
        }
        val node = compose.onNodeWithTag("source")
        fun capture() = node.captureToImage().toPixelMap()
        val original = capture()
        val center = node.fetchSemanticsNode().boundsInRoot.center
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { assertTrue(editing.flights.openTargetAt(center, 1, day)) }
        compose.mainClock.advanceTimeByFrame()
        capture()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        capture()
        val session = editing.registry.active
        val foreground = compose.runOnIdle {
            assertEquals(course.id, session.renderedCourseId)
            checkNotNull(session.request?.sourceForeground).also { assertNotNull(it.layer) }
        }
        fun assertFrame(label: String) {
            val frame = capture()
            assertEquals(original.width, frame.width)
            assertEquals(original.height, frame.height)
            val changed = (0 until original.height).sumOf { y ->
                (0 until original.width).count { x -> original[x, y] != frame[x, y] }
            }
            assertEquals(label, 0, changed)
        }
        assertFrame("Editor owns the unmoved source")
        compose.runOnIdle { gate.complete(Unit) }
        compose.runOnIdle {
            assertEquals(CourseEditorOverlayPhase.Open, session.motion.phase)
            editing.close()
        }
        compose.runOnIdle {
            assertEquals(CourseEditorOverlayPhase.Idle, session.motion.phase)
            assertNull(foreground.layer)
        }
        assertFrame("Source restored after dismissal")
    }
}
