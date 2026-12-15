package com.xiaomanjun.sleepdownschedule.feature.agent

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-320dpi")
class HomeAssistantPullTest {
    @get:Rule val compose = createComposeRule()

    @Test fun crossingTwiceVibratesOnceAndReleasingBelowThresholdDoesNotOpen() {
        val feedback = mutableListOf<HapticFeedbackType>()
        val haptics = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                feedback += hapticFeedbackType
            }
        }
        lateinit var assistant: HomeAssistantState
        compose.setContent {
            val scope = rememberCoroutineScope()
            assistant = remember { HomeAssistantState(scope) }
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                Box(Modifier.fillMaxSize().weekAssistantPull(assistant, enabled = true))
            }
        }
        compose.onRoot().performTouchInput {
            down(Offset(100f, 100f))
            moveTo(Offset(100f, 670f))
            moveTo(Offset(100f, 170f))
            moveTo(Offset(100f, 670f))
            moveTo(Offset(100f, 170f))
            up()
        }
        compose.runOnIdle {
            assertEquals(listOf(HapticFeedbackType.LongPress), feedback)
            assertFalse(assistant.visible)
            assertFalse(assistant.dragging)
        }
        compose.onRoot().performTouchInput {
            down(Offset(100f, 100f))
            moveTo(Offset(100f, 670f))
            up()
        }
        compose.runOnIdle {
            assertEquals(2, feedback.size)
            assertEquals(HomeAssistantStage.Conversation, assistant.stage)
        }
    }
}
