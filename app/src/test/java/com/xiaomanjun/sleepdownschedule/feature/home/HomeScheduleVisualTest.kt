package com.xiaomanjun.sleepdownschedule.feature.home

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.core.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.PersonalizationPreviewState
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentBackgroundMotionState
import com.xiaomanjun.sleepdownschedule.feature.home.day.DayViewMode
import com.xiaomanjun.sleepdownschedule.feature.home.day.HomeScreen
import com.xiaomanjun.sleepdownschedule.feature.home.week.WeekViewStyle
import com.xiaomanjun.sleepdownschedule.feature.settings.writeSettingsVisualArtifact
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w390dp-h844dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeScheduleVisualTest {
    @get:Rule val compose = createComposeRule()

    @Test fun normalWeekKeepsRowsAndColumns() =
        checkSchedule(HomeMode.Week, VisualEffectMode.Glow, style = WeekViewStyle.NORMAL)

    @Test fun boundlessWeekKeepsRowsAndColumns() =
        checkSchedule(HomeMode.Week, VisualEffectMode.LiquidGlass)

    @Test fun singleDayKeepsTheSelectedDay() =
        checkSchedule(HomeMode.Day, VisualEffectMode.Glow)

    @Test fun twoDaysIncludesTomorrow() =
        checkSchedule(HomeMode.Day, VisualEffectMode.LiquidGlass, day = DayViewMode.TWO_DAY)

    private fun checkSchedule(
        mode: HomeMode,
        effect: VisualEffectMode,
        day: DayViewMode = DayViewMode.STANDARD,
        style: WeekViewStyle = WeekViewStyle.BOUNDLESS
    ) {
        // A fixed future term keeps the current clock and today's assistant out of the fixture.
        val monday = LocalDate.of(2090, 3, 6).with(DayOfWeek.MONDAY)
        val clock = { LocalDate.of(2026, 12, 16).atTime(10, 42) }
        fun lesson(id: Long, name: String, weekday: Int, period: Int) = CourseEntity(
            id, name, "老师", "A10$id", weekday, listOf(period, period + 1),
            listOf(1, 2), WeekParity.ALL, null
        )
        val state = AppState(
            config = defaultConfig().copy(termStartDate = monday.toString(), followSystemDarkMode = false),
            courses = listOf(lesson(1, "代数", 1, 1), lesson(2, "文学", 1, 3), lesson(3, "物理", 2, 1)),
            loaded = true
        )
        var visibleCards = -1
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalVisualEffects provides VisualEffectsState(effectiveMode = effect),
                    LocalHomeScheduleTime provides clock
                ) {
                    Box(Modifier.fillMaxSize().background(Color(0xFFF0F3FA))) {
                        HomeScreen(
                            state = state,
                            personalizationPreviewState = remember { PersonalizationPreviewState() },
                            mode = mode,
                            dayViewMode = day,
                            weekViewStyle = style,
                            adaptiveMetrics = rememberHomeAdaptiveMetrics(),
                            weekCardHeight = 64.dp,
                            displayWeek = 1,
                            displayDate = monday,
                            backdrop = null,
                            onSwipeWeek = {},
                            onSwipeDay = {},
                            onContentUnderTopBarChange = {},
                            onRenderedCardCountChanged = { pane, count -> if (pane == mode) visibleCards = count },
                            dayAgentBackgroundMotionState = remember { DayAgentBackgroundMotionState() },
                            onCourseClick = { _, _, _ -> }
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        val week = mode == HomeMode.Week
        assertEquals(if (week || day == DayViewMode.TWO_DAY) 3 else 2, visibleCards)
        // In two-day mode the preceding pager page also composes Monday as its second day.
        val viewport = compose.onRoot().fetchSemanticsNode().boundsInRoot
        fun bounds(name: String) = compose.onAllNodesWithText(name, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.boundsInRoot }.single { !it.isEmpty && it.overlaps(viewport) }
        val first = bounds("代数")
        assertTrue(first.bottom < bounds("文学").top)
        if (week) assertTrue(first.right < bounds("物理").left)
        writeSettingsVisualArtifact("home-$mode-$effect.png", compose.onRoot().captureToImage().asAndroidBitmap())
    }
}
