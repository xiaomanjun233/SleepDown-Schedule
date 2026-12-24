package com.xiaomanjun.sleepdownschedule.feature.agent

import android.app.Application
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.CardForeground
import com.xiaomanjun.sleepdownschedule.defaultConfig
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import com.xiaomanjun.sleepdownschedule.glass.ui.TopAssistantMotion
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
            val motion = remember {
                DayAgentDialogPresentationState(
                    scope, false, false, TopAssistantMotion(), TopAssistantMotion(), DayAgentBackgroundMotionState()
                )
            }
            animate = { closing ->
                motion.closing = closing
                scope.launch { motion.expansion.animateTo(if (closing) 0f else 1f, tween(520)) }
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
                    val source = DayAgentDialogSourceAppearance(
                        Rect(0f, 0f, size.width.toFloat(), size.height.toFloat()),
                        28.dp, visual, Color.Black, accent, tokens, foreground
                    )
                    DayAgentDialogMaterial(
                        null, config, Modifier.matchParentSize().graphicsLayer { alpha = if (hidden) 1f else 0f }, source.cornerRadius,
                        { motion.dayShellShape(density, radius, target) }, tokens, motion.expansion.asState()
                    ) { DayAgentMorphCard(source, motion, radius, target) }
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
        // Like the real popup, mount the shell at zero opacity before switching owners.
        nextFrame()
        checkPixels("Overlay laid out", before)
        compose.runOnIdle { hidden = true }
        nextFrame()
        checkPixels("First popup frame", before)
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
