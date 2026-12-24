package com.xiaomanjun.sleepdownschedule.feature.conversation

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.app.ui.ProvideVisualMaterials
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.defaultConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderProfile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderType
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.ui.AiRuntimePickerState
import com.xiaomanjun.sleepdownschedule.feature.importing.progress.AiEduConversationComposer
import com.xiaomanjun.sleepdownschedule.feature.settings.writeSettingsVisualArtifact
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassMiuixSettingsTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import top.yukonga.miuix.kmp.basic.Scaffold

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-420dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConversationComposerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun glassInputGrowsWithoutPushingToolsOffScreen() = checkInput(VisualEffectMode.LiquidGlass)

    @Test fun glowInputGrowsWithoutPushingToolsOffScreen() = checkInput(VisualEffectMode.Glow)

    private fun checkInput(mode: VisualEffectMode) {
        val config = defaultConfig()
        val settings = AiImportSettings(AiProviderProfile("composer-fixture", "测试",
            AiProviderType.OpenAIChatCompatible, "http://127.0.0.1", defaultModel = "DeepSeek V3"))
        AiImportSettingsStore.save(compose.activity, settings)
        val picker = AiRuntimePickerState(AiImportSettingsStore.loadProvider(compose.activity, settings.profile.id))
        var value by mutableStateOf("")
        var sending by mutableStateOf(false)
        var sent = ""
        val glow = mode == VisualEffectMode.Glow
        compose.setContent {
            MaterialTheme {
                GlassMiuixSettingsTheme(config) {
                    CompositionLocalProvider(LocalVisualEffects provides VisualEffectsState(
                        effectiveMode = mode, couiKitAvailable = true)) {
                        ProvideVisualMaterials(glowEnabled = glow) {
                            Scaffold(Modifier.fillMaxSize()) {
                                val backdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "composer-test")
                                Box(Modifier.fillMaxWidth().height(232.dp).testTag("sample"), contentAlignment = Alignment.Center) {
                                    Box(Modifier.matchParentSize().glassBackdropProducer(backdrop)
                                        .background(Brush.linearGradient(listOf(Color(0xFFDDEEF9), Color(0xFFD8D4F7)))))
                                    AiEduConversationComposer(
                                        value, sending, canInterrupt = true, awaitingUserInput = false,
                                        onStop = { sending = false }, config = config, backdrop = backdrop,
                                        runtimePickerState = picker, textColor = Color(0xFF16171B),
                                        attachmentVisible = false, hasSupplementalFiles = false,
                                        canSendWithoutText = false, readingAttachment = false,
                                        onAddAttachment = {}, composerFocus = remember { ComposerFocus() },
                                        onValueChange = { value = it },
                                        onSend = { sent = value; value = ""; sending = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        val field = compose.onNode(hasSetTextAction())
        val send = compose.onNodeWithContentDescription("发送")
        fun bounds() = field.fetchSemanticsNode().boundsInRoot
        send.assertIsNotEnabled()
        val initial = bounds()
        field.performClick().performTextInput("请把周三的高等数学调到周五下午，\n保留原来的教室和老师。")
        field.assertIsFocused()
        assertTrue(bounds().height > initial.height)
        val model = compose.onNodeWithText("DeepSeek V3").fetchSemanticsNode().boundsInRoot
        assertTrue(bounds().bottom <= model.top)
        assertTrue(model.right < send.fetchSemanticsNode().boundsInRoot.left)
        writeSettingsVisualArtifact("composer-$mode.png", compose.onNodeWithTag("sample").captureToImage().asAndroidBitmap())
        field.performTextReplacement("一\n二\n三\n四")
        val four = bounds().height
        field.performTextReplacement("一\n二\n三\n四\n五\n六")
        assertEquals(four, bounds().height, 1f)
        compose.onNodeWithContentDescription("清空").performClick()
        field.assertIsFocused()
        compose.runOnIdle { assertEquals("", value); value = "撤回的消息" }
        field.assertTextContains("撤回的消息")
        field.performImeAction()
        compose.runOnIdle { assertEquals("撤回的消息", sent) }
        compose.onNodeWithContentDescription("停止回复").performClick()
        compose.runOnIdle { assertFalse(sending) }
    }

    @Test fun expandingTheAssistantKeepsTheEditingSession() {
        var compact by mutableStateOf(true)
        var value by mutableStateOf("")
        compose.setContent {
            MaterialTheme {
                ConversationComposer(value, { value = it }, "问问今天的安排", remember { ComposerFocus() },
                    Color.White, null, defaultConfig(), showStop = false, actionEnabled = true,
                    onSend = {}, onAction = {}, compact = compact) {}
            }
        }
        val field = compose.onNode(hasSetTextAction())
        field.performClick().performTextInput("周三的课程")
        compose.runOnIdle { compact = false }
        field.assertIsFocused().performTextInput("有哪些")
        compose.runOnIdle { compact = true }
        field.assertIsFocused().assertTextContains("周三的课程有哪些")
    }
}
