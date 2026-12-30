package com.xiaomanjun.sleepdownschedule.feature.agent

import android.app.Application
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.ui.interaction.CardForeground
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.transition.legacy.sharedViewGeometry
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h820dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DayAgentCardHandoffTest {
    @get:Rule val compose = createComposeRule()

    @Test fun afterAnExamTheWholeHeadlineGoesIdleAndTheEveningPreviewStaysBelow() {
        val date = LocalDate.of(2026, 12, 29)
        val course = CourseEntity(1, "Math", null, null, 2, listOf(1), listOf(1),
            WeekParity.ALL, null, itemType = CourseItemType.EXAM)
        val exam = AgentCourseSlot(course, date, LocalTime.of(9, 0), LocalTime.of(11, 7))
        var now by mutableStateOf(date.atTime(11, 6))
        var today by mutableStateOf(listOf(exam))
        lateinit var visual: DayAgentCardVisual
        var height = 0
        compose.setContent {
            val facts = DayAgentFacts(date, now, today, listOf(exam.copy(date = date.plusDays(1))),
                today, null, "fixture")
            val presentation = rememberDayAgentPresentation(facts, false, true, false, false, true, false)
            SideEffect { visual = presentation.visual }
            DayAgentCardVisualContent(presentation.visual, Color.White, presentation.accent,
                Modifier.width(310.dp).onSizeChanged { height = it.height })
        }
        val activeHeight = compose.runOnIdle {
            assertEquals("Math", visual.courseName)
            assertEquals(60L, visual.countdownSeconds)
            assertTrue(height > 0)
            height
        }
        val activeWeatherTop = compose.onNodeWithText(visual.weatherText).getUnclippedBoundsInRoot().top
        compose.runOnIdle { now = date.atTime(11, 7) }
        val headline = compose.runOnIdle {
            assertEquals("after exam", activeHeight, height)
            assertNull(visual.courseName)
            assertTrue(visual.countdownText.isBlank())
            assertTrue(visual.courseCountText.isBlank())
            assertTrue(visual.activityLabel.isNotBlank())
            visual.activityLabel
        }
        assertEquals("weather stays bottom-aligned after exam", activeWeatherTop,
            compose.onNodeWithText(visual.weatherText).getUnclippedBoundsInRoot().top)
        compose.runOnIdle { today = emptyList() }
        compose.runOnIdle {
            assertEquals(headline, visual.activityLabel)
            assertEquals("empty day", activeHeight, height)
        }
        assertEquals("weather stays bottom-aligned on empty day", activeWeatherTop,
            compose.onNodeWithText(visual.weatherText).getUnclippedBoundsInRoot().top)
        compose.runOnIdle { now = date.atTime(22, 0) }
        compose.runOnIdle {
            assertNull(visual.courseName)
            assertTrue(visual.countdownText.isBlank())
            assertTrue(visual.courseCountText.contains("09:00") && visual.courseCountText.contains("Math"))
            assertEquals("tomorrow preview", activeHeight, height)
        }
        assertEquals("weather stays bottom-aligned for tomorrow preview", activeWeatherTop,
            compose.onNodeWithText(visual.weatherText).getUnclippedBoundsInRoot().top)
    }

    @Test fun elapsedCountdownReturnsWithTheSamePixelsAsTheRestoredCard() {
        val first = DayAgentCardVisual(
            "距下课", "Introduction to Computer Science", "08:59", "Room 305", "08:00 - 08:45",
            "3 courses today", "Clear 25°C", "点击卡片对话", false, false, false, 539L, 0.52f, "lesson"
        )
        var visual by mutableStateOf(first)
        var recording by mutableStateOf(false)
        var hidden by mutableStateOf(false)
        val foreground = CardForeground()
        val accent = Color(0xFF1565C0)
        val config = defaultConfig()
        val tokens = GlassTokens.dialog()
        val shape = RoundedRectangle(28.dp)
        lateinit var animate: (Boolean) -> Unit
        compose.setContent {
            val scope = rememberCoroutineScope()
            val progress = remember { Animatable(0f) }
            animate = { closing ->
                scope.launch { progress.animateTo(if (closing) 0f else 1f, tween(520)) }
            }
            val density = LocalDensity.current
            val radius = with(density) { 28.dp.toPx() }
            val target = with(density) { 32.dp.toPx() }
            Box(Modifier.width(348.dp).background(Color.White).testTag("card")) {
                GlassSurface(
                    backdrop = null, config = config, shape = shape, tokens = tokens,
                    modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = if (hidden) 0f else 1f },
                    nativeMaterial = true, nativeDockMaterial = true, nativeMaterialVisible = !hidden
                ) {
                    Box {
                        Box(Modifier.matchParentSize().dayAgentCardSurface(visual, accent, shape, false))
                        DayAgentCardVisualContent(
                            visual, Color.Black, accent, Modifier.fillMaxWidth(),
                            animated = !recording, foregroundLayer = foreground.takeIf { recording }
                        )
                    }
                }
                val size = foreground.layer?.size
                if (recording && size != null) {
                    val bounds = Rect(0f, 0f, size.width.toFloat(), size.height.toFloat())
                    val source = DayAgentCardSource(bounds, 28.dp, visual, accent, tokens, foreground, {}, {}, {})
                    DayAgentMovingCard(source, config, null, frame = {
                        sharedViewGeometry(bounds, bounds, radius, target, progress.value, progress.value)
                    }, opacity = { if (hidden) 1f - progress.value else 0f })
                }
            }
        }
        val node = compose.onNodeWithTag("card")
        fun capture() = node.captureToImage().toPixelMap()
        val before = capture()
        compose.mainClock.autoAdvance = false
        fun nextFrame() = compose.mainClock.advanceTimeByFrame()
        fun checkPixels(label: String, expected: androidx.compose.ui.graphics.PixelMap) {
            val frame = capture()
            assertEquals(expected.width, frame.width)
            assertEquals(expected.height, frame.height)
            val changed = (0 until expected.height).sumOf { y ->
                (0 until expected.width).count { x -> expected[x, y] != frame[x, y] }
            }
            assertEquals(label, 0, changed)
        }
        compose.runOnIdle { recording = true }
        nextFrame()
        checkPixels("Preparing source", before)
        nextFrame()
        checkPixels("Moving layer laid out", before)
        compose.runOnIdle { assertNotNull(foreground.layer) }
        compose.runOnIdle { hidden = true }
        nextFrame()
        checkPixels("First moving card frame", before)
        compose.runOnIdle { animate(false) }
        compose.mainClock.advanceTimeBy(640)
        compose.runOnIdle {
            visual = first.copy(countdownText = "08:51", countdownSeconds = 531L)
            animate(true)
        }
        compose.mainClock.advanceTimeBy(560)
        val returning = capture()
        assertTrue("Countdown must change while hidden", (0 until before.height / 3).any { y ->
            (before.width * 3 / 4 until before.width).any { x -> before[x, y] != returning[x, y] }
        })
        compose.runOnIdle {
            hidden = false
            recording = false
        }
        nextFrame()
        checkPixels("First restored card frame", returning)
        nextFrame()
        checkPixels("Card after layer release", returning)
        compose.runOnIdle { assertNull(foreground.layer) }
    }
}
