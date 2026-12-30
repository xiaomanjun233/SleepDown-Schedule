package com.xiaomanjun.sleepdownschedule.feature.home.overlay

import android.app.Application
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.material.AddMenuAction
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMenuSurfaceRenderer
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HomeAddMenuGestureTest {
    @get:Rule val compose = createComposeRule()

    @Test fun liquidOverflowOnlyExecutesAnActionOnReleaseInsideTheMenu() {
        var opens = 0
        val actions = listOf(AddMenuAction(R.drawable.ic_courses, "课程管理") { opens++ })
        compose.setContent {
            val size = with(LocalDensity.current) { IntSize(200.dp.roundToPx(), 90.dp.roundToPx()) }
            MaterialTheme {
                CompositionLocalProvider(LocalNativeMenuSurfaceRenderer provides { _, _ ->
                    fail("Glass overflow should use its own morph surface")
                    false
                }) {
                    HomeAddMenuMorphPanel(
                        backdrop = null, config = defaultConfig(), actions = actions,
                        homeMode = HomeMode.Week, onHomeModeChange = {}, targetSizeProvider = { size },
                        surfaceAlphaProvider = { 1f }, contentAlphaProvider = { 1f },
                        interactive = true, shape = RectangleShape, modifier = Modifier.size(200.dp, 90.dp),
                        showModeSwitch = false, externalSurface = true,
                    )
                }
            }
        }
        val item = compose.onNodeWithText("课程管理")
        item.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1200)
        compose.runOnIdle { assertEquals(0, opens) }
        item.performTouchInput { cancel() }
        compose.runOnIdle { assertEquals(0, opens) }
        item.performTouchInput {
            down(center)
            moveBy(Offset(width * 2f, 0f))
            up()
        }
        compose.runOnIdle { assertEquals(0, opens) }
        item.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { assertEquals(0, opens) }
        item.performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, opens) }
    }
}
