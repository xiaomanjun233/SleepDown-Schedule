package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.os.Looper
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.app.ui.rememberInlineNoticeReady
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconStyle
import com.xiaomanjun.sleepdownschedule.data.preferences.VisualEffectsPreferences
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.reminder.LiveUpdatePreferences
import com.xiaomanjun.sleepdownschedule.feature.settings.writeSettingsVisualArtifact
import com.xiaomanjun.sleepdownschedule.model.HomeStartMode
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w360dp-h800dp-320dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VersionWelcomeUiTest {
    @get:Rule val compose = createComposeRule()

    private fun captureGuide(step: String) {
        if (System.getenv("SLEEPDOWN_VISUAL_OUTPUT_DIR").isNullOrBlank()) return
        writeSettingsVisualArtifact("guide-$step.png", compose.onRoot().captureToImage().asAndroidBitmap())
    }

    @Test fun stylePhonesKeepAnimatingAfterThePageSettles() {
        compose.mainClock.autoAdvance = false
        compose.setContent { OnboardingStyleSetupPage("选择视觉风格", false, {}) }
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
        val first = compose.onRoot().captureToImage().asAndroidBitmap()
        repeat(60) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
        val second = compose.onRoot().captureToImage().asAndroidBitmap()
        assertFalse("The shimmer must still move between frames", first.sameAs(second))
        writeSettingsVisualArtifact("guide-animated.png", second)
    }

    @Test fun inlineNoticeWaitsForUninterruptedHomeIdleAndResetsForTheNextNotice() {
        val notice = mutableStateOf<Long?>(1L)
        val idle = mutableStateOf(true)
        // Deliver changes before advancing the paused Compose clock past the notice deadline.
        fun updateHome(change: () -> Unit) {
            compose.runOnIdle { Snapshot.withMutableSnapshot(change) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val ready = rememberInlineNoticeReady(notice.value, idle.value)
            BasicText(when {
                ready -> "公告可显示"
                idle.value -> "首页等待"
                else -> "首页忙碌"
            })
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("首页等待").assertExists()
        updateHome { idle.value = false }
        compose.onNodeWithText("首页忙碌").assertExists()
        compose.mainClock.advanceTimeBy(750)
        compose.onNodeWithText("首页忙碌").assertExists()
        updateHome { idle.value = true }
        compose.onNodeWithText("首页等待").assertExists()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("首页等待").assertExists()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("公告可显示").assertExists()
        updateHome { idle.value = false }
        compose.onNodeWithText("公告可显示").assertExists()
        updateHome { notice.value = 2L }
        compose.onNodeWithText("首页忙碌").assertExists()
        updateHome { idle.value = true }
        compose.onNodeWithText("首页等待").assertExists()
    }

    @Test fun inlineReadyRevealsOnceFromTheCapsuleBounds() = verifyInlineReveal(reducedMotion = false)

    @Test fun inlineReadySkipsTheCapsuleBoundsWithReducedMotion() = verifyInlineReveal(reducedMotion = true)

    private fun verifyInlineReveal(reducedMotion: Boolean) {
        val reveals = mutableListOf<Rect?>()
        var sharedViewRequests = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            com.itos.coui.theme.CouiTheme(darkTheme = false) {
                OnboardingReadyStage(
                    opening = false,
                    reducedMotion = reducedMotion,
                    sharedBackdrop = null,
                    onReveal = { reveals.add(it) },
                    onContinue = { sharedViewRequests++ },
                )
            }
        }
        compose.mainClock.advanceTimeBy(900)
        compose.onNodeWithContentDescription("进入课表").performClick()
        compose.runOnIdle {
            val bounds = reveals.single()
            if (reducedMotion) {
                assertEquals(null, bounds)
            } else {
                val capsule = checkNotNull(bounds)
                assertTrue(capsule.width > capsule.height && capsule.height > 0f)
            }
            assertEquals(0, sharedViewRequests)
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithContentDescription("进入课表").assertDoesNotExist()
    }

    @Test fun welcomePlaysColorOs17FlowThroughCompletion() {
        var continued = false
        var homePrepared = false
        var latestGeneral: ScheduleConfigEntity? = null
        var latestNotification: ScheduleConfigEntity? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            VersionWelcomeScreen(
                opening = false,
                onLightBackground = {},
                onContinue = { continued = true },
                onPrepareHome = { homePrepared = true },
                initialConfig = com.xiaomanjun.sleepdownschedule.model.defaultConfig().copy(
                    defaultHomeMode = HomeStartMode.DAY,
                ),
                hasExistingCourses = false,
                onSaveGeneralConfig = { latestGeneral = it },
                onSaveNotificationConfig = { latestNotification = it },
            )
        }
        compose.mainClock.advanceTimeBy(100)
        val opening = compose.onRoot().captureToImage().toPixelMap()
        val centerX = opening.width / 2
        val centerY = opening.height / 2
        // Icon-led opening starts dark at the outer edge with bright core luminescence at the hero icon
        assertTrue(opening[8, centerY].red < 0.16f)
        assertTrue((centerX - 120..centerX + 120 step 4).any { x ->
            (opening.height / 5..opening.height * 3 / 5 step 6).any { y -> opening[x, y].red > 0.90f }
        })

        // Expands into the light onboarding canvas + "欢迎使用" + "你好" + static arrow button
        compose.mainClock.advanceTimeBy(2_200)
        val welcomeFrame = compose.onRoot().captureToImage().toPixelMap()
        assertTrue(welcomeFrame[centerX, 4].red > 0.78f)
        compose.onNodeWithText("欢迎使用", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("协议与声明").assertDoesNotExist()
        compose.onNodeWithText("English").assertDoesNotExist()
        compose.runOnIdle { assertFalse(homePrepared) }
        compose.onNodeWithText("跳过引导", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("你好", useUnmergedTree = true).assertIsDisplayed()

        // Language selection and policy review must not mount Home or its network effects.
        compose.onNodeWithContentDescription("开始").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertFalse(homePrepared) }
        compose.onNodeWithText("选择语言").assertIsDisplayed()
        compose.onNodeWithText("English").assertIsDisplayed()
        compose.onNodeWithText("简体中文").assertIsDisplayed()
        compose.onNodeWithText("跟随系统").assertIsDisplayed()
        compose.onNodeWithText("跳过").assertDoesNotExist()
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(500)

        fun settleSheet() {
            repeat(5) {
                compose.mainClock.advanceTimeByFrame()
                shadowOf(Looper.getMainLooper()).idle()
            }
            compose.mainClock.advanceTimeBy(800)
            repeat(4) {
                compose.mainClock.advanceTimeByFrame()
                shadowOf(Looper.getMainLooper()).idle()
            }
        }

        // Step 1: Agreement & Privacy Summary (Decline secondary button, no "查看详情" text)
        compose.onNodeWithText("协议与声明").assertIsDisplayed()
        compose.onNodeWithText("不同意").assertIsDisplayed()
        compose.onNodeWithText("跳过", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("查看详情", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("SleepDown 隐私政策").assertIsDisplayed().performClick()
        settleSheet()
        compose.onNodeWithText("隐私政策").assertIsDisplayed()
        compose.onNodeWithText("一句话看懂", substring = true, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("关闭").performClick()
        settleSheet()
        compose.onNodeWithText("同意并继续").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.runOnIdle { assertTrue(homePrepared) }

        // Step 2: Accurate SleepDown Feature Highlights Carousel ("跳过" stays in left bottom bar)
        compose.onNodeWithText("认识 SleepDown").assertIsDisplayed()
        compose.onNodeWithText("日周视图，一屏掌控", useUnmergedTree = true).assertIsDisplayed()
        captureGuide("week")
        compose.onNodeWithText("跳过").assertIsDisplayed()
        compose.onNodeWithText("下一个").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("AI 助理与多渠道导入", useUnmergedTree = true).assertIsDisplayed()
        captureGuide("ai")
        compose.onNodeWithText("跳过").assertIsDisplayed()
        compose.onNodeWithText("下一个").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("课前实况，抬眼即见", useUnmergedTree = true).assertIsDisplayed()
        captureGuide("reminder")
        compose.onNodeWithText("下一个").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("凝光质感，自由定制", useUnmergedTree = true).assertIsDisplayed()
        captureGuide("effects")
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)

        // Step 3: Visual Style Quick Setup + COUI Back button check
        compose.onNodeWithText("选择视觉风格").assertIsDisplayed()
        captureGuide("style")
        compose.onNodeWithContentDescription("液态玻璃").performClick()
        compose.mainClock.advanceTimeBy(200)
        val app = RuntimeEnvironment.getApplication()
        assertEquals(VisualEffectMode.LiquidGlass, VisualEffectsPreferences.get(app).mode.value)
        compose.onNodeWithContentDescription("凝光视效").performClick()
        compose.mainClock.advanceTimeBy(200)
        assertEquals(VisualEffectMode.Glow, VisualEffectsPreferences.get(app).mode.value)

        // Back button uses COUI button and navigates back cleanly, then forward through Preferences & Service Setup
        compose.onNodeWithContentDescription("返回上一步").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("认识 SleepDown").assertIsDisplayed()
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("选择视觉风格").assertIsDisplayed()
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)

        // Step 4: Preferences Setup (Icon Style, Default View; no preset wallpaper option)
        compose.onNodeWithText("外观与视图").assertIsDisplayed()
        captureGuide("preferences")
        compose.onNodeWithText("使用默认壁纸", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("图标风格 简约").performClick()
        compose.mainClock.advanceTimeBy(150)
        assertEquals(AppIconStyle.MINIMAL, AppIconManager.currentStyle(app))
        compose.onNodeWithContentDescription("默认视图 周视图").performClick()
        compose.mainClock.advanceTimeBy(150)
        assertEquals(HomeStartMode.WEEK, latestGeneral?.defaultHomeMode)
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)

        fun swipeDownPage() {
            compose.onRoot().performTouchInput {
                down(Offset(width * 0.5f, bottom * 0.68f))
                moveBy(Offset(0f, -320f))
                up()
            }
            compose.mainClock.advanceTimeBy(800)
        }

        // Step 5: Notification & Live Activity Setup (separated from AI habits)
        compose.onNodeWithText("通知与实时活动").assertIsDisplayed()
        captureGuide("services")
        compose.onNodeWithText("开启 AI 助理", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("通知样式").assertIsDisplayed().performClick()
        settleSheet()
        compose.onAllNodesWithText("实时活动").filterToOne(hasClickAction()).performClick()
        settleSheet()
        assertEquals(NotificationMode.LIVE_UPDATE, latestNotification?.notificationMode)

        swipeDownPage()
        compose.onNodeWithText("实时活动按钮").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(150)
        assertEquals(false, latestNotification?.liveUpdateActionsEnabled)

        compose.onNodeWithText("上课中实时活动").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(150)
        assertFalse(LiveUpdatePreferences.read(app).duringClassEnabled)

        swipeDownPage()
        compose.onNodeWithText("明日课程睡前提醒").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(150)
        assertFalse(LiveUpdatePreferences.read(app).tomorrowReminderEnabled)

        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)

        // Step 6: Dedicated AI Assistant & Usage Habits Setup (no dead "每日课程摘要" or weather switch here)
        compose.onNodeWithText("AI 助理与习惯").assertIsDisplayed()
        captureGuide("assistant")
        compose.onNodeWithText("日视图 AI 助理卡片", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("记住我的偏好与习惯").assertIsDisplayed()
        compose.onNodeWithText("每日课程摘要", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("今日卡片显示天气", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("启用在线 AI 服务").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(150)
        assertTrue(AiImportSettingsStore.isManagedFreeDeclined(app))
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)

        // Step 7: Dedicated Permissions Setup (Notifications + Coarse Location for Weather)
        compose.onNodeWithText("权限授权").assertIsDisplayed()
        captureGuide("permissions")
        compose.onNodeWithText("通知权限").assertIsDisplayed()
        compose.onNodeWithText("位置权限（今日天气）").assertIsDisplayed()
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)

        // Step 8: Import choice first (read-only channel overview), then advances to redesigned ImportContent step
        compose.onNodeWithText("导入你的第一张课表").assertIsDisplayed()
        captureGuide("import")
        compose.onNodeWithText("立即导入第一张课表").assertIsDisplayed()
        compose.onNodeWithText("暂不导入，先进入课表").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(150)
        compose.onNodeWithText("完成设置").assertIsDisplayed()
        compose.onNodeWithText("立即导入第一张课表").performClick()
        compose.mainClock.advanceTimeBy(150)
        compose.onNodeWithText("右下角「+」按钮", substring = true, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("立即导入").performClick()
        compose.mainClock.advanceTimeBy(450)

        // Step 8B: Redesigned in-onboarding ImportContent guided step
        compose.onNodeWithText("导入课表").assertIsDisplayed()
        compose.onNodeWithText("口令与文件").assertIsDisplayed()
        compose.onNodeWithText("教务系统").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(150)
        compose.onNodeWithContentDescription("搜索学校或教务工具…", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("搜索高校教务系统").assertIsDisplayed()
        compose.onNodeWithText("口令与文件").performClick()
        compose.mainClock.advanceTimeBy(150)
        compose.onNodeWithText("选择本地课表文件").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回上一步").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("导入你的第一张课表").assertIsDisplayed()
        compose.onNodeWithText("立即导入").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("导入课表").assertIsDisplayed()
        compose.onNodeWithText("跳过").performClick()
        compose.mainClock.advanceTimeBy(1_200)

        // Step 9: Completion Celebration -> enters Home
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText("SleepDown课程表", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("一切准备就绪", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("进入课表").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { assertTrue(continued) }
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-320dpi")
    fun startOpensLanguageBeforeConsentAndBackReturnsToLanguage() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            VersionWelcomeScreen(opening = false, onLightBackground = {}, onContinue = {})
        }
        compose.mainClock.advanceTimeBy(2_200)
        compose.onNodeWithText("English").assertDoesNotExist()
        compose.onNodeWithContentDescription("Start").performClick()
        compose.mainClock.advanceTimeBy(550)
        compose.onNodeWithText("Language").assertIsDisplayed()
        compose.onNodeWithText("System default").assertIsDisplayed()
        compose.onNodeWithText("English").assertIsDisplayed()
        compose.onNodeWithText("Skip").assertDoesNotExist()
        compose.onNodeWithText("Continue").performClick()
        compose.mainClock.advanceTimeBy(550)
        compose.onNodeWithText("Terms & privacy").assertIsDisplayed()
        compose.onNodeWithContentDescription("Go back").performClick()
        compose.mainClock.advanceTimeBy(550)
        compose.onNodeWithText("Language").assertIsDisplayed()
    }

    @Test fun declineAgreementAndPostAgreementSkipWorkAsExpected() {
        var declined = false
        compose.mainClock.autoAdvance = false
        compose.setContent {
            VersionWelcomeScreen(
                opening = false,
                onLightBackground = {},
                onContinue = {},
                onDecline = { declined = true },
            )
        }
        compose.mainClock.advanceTimeBy(1_850)
        compose.onNodeWithText("跳过引导", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("开始").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("不同意").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(declined) }

        compose.onNodeWithText("同意并继续").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("认识 SleepDown").assertIsDisplayed()
        compose.onNodeWithText("跳过").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText("一切准备就绪", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun existingCoursesUserSkipsImportSetupStep() {
        var continued = false
        compose.mainClock.autoAdvance = false
        compose.setContent {
            VersionWelcomeScreen(
                opening = false,
                onLightBackground = {},
                onContinue = { continued = true },
                hasExistingCourses = true,
            )
        }
        compose.mainClock.advanceTimeBy(1_850)
        compose.onNodeWithContentDescription("开始").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("同意并继续").performClick()
        compose.mainClock.advanceTimeBy(450)
        repeat(3) {
            compose.onNodeWithText("下一个").performClick()
            compose.mainClock.advanceTimeBy(450)
        }
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)
        compose.onNodeWithText("继续").performClick()
        compose.mainClock.advanceTimeBy(450)

        compose.onNodeWithText("权限授权").assertIsDisplayed()
        compose.onNodeWithText("完成设置").performClick()
        compose.mainClock.advanceTimeBy(1_200)

        compose.onNodeWithText("导入你的第一张课表", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("一切准备就绪", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("进入课表").performClick()
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { assertTrue(continued) }
    }

    @Test fun classicUpdateWelcomeModeStaysSeparatedWithOriginalCopy() {
        var continued = false
        compose.mainClock.autoAdvance = false
        compose.setContent {
            VersionWelcomeScreen(
                opening = false,
                onLightBackground = {},
                onContinue = { continued = true },
                mode = VersionWelcomeMode.ClassicUpdateWelcome,
            )
        }
        compose.mainClock.advanceTimeBy(4_000)
        compose.onNodeWithText("SleepDown课程表", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("已焕然一新", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("继续").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { assertTrue(continued) }
    }

    @Test fun headingUsesTwoCompleteLinesAtLargeSystemFontInANarrowWindow() {
        val clock = mutableFloatStateOf(WelcomeContinueMillis)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                WelcomeHeading("SleepDown课程表", "已焕然一新", { clock.floatValue }, Modifier.width(226.dp))
            }
        }
        for (line in listOf("SleepDown课程表", "已焕然一新")) {
            val node = compose.onNode(
                hasText(line) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
                useUnmergedTree = true,
            )
            node.assertIsDisplayed()
            val results = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            assertEquals(1, results.single().lineCount)
            val layout = results.single()
            assertFalse("Clipped '$line' at ${layout.layoutInput.style.fontSize}, layout $layout", layout.hasVisualOverflow)
            assertEquals(line.length, layout.getLineEnd(0))
        }
    }

    @Test fun externalFilesAndReplayCannotSkipTheAgreement() {
        val app = RuntimeEnvironment.getApplication()
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        assertTrue(VersionWelcomeEntry.shouldShow(app, Intent(Intent.ACTION_VIEW)))
        assertTrue(VersionWelcomeEntry.shouldShow(app, Intent(Intent.ACTION_SEND)))
        assertTrue(VersionWelcomeEntry.shouldShow(app, launch))
        assertTrue(VersionWelcomeEntry.shouldPrepareFirstLaunch(app, launch))
        var replayIntent: Intent? = null
        VersionWelcomeEntry.replay(object : ContextWrapper(app) {
            override fun startActivity(intent: Intent) { replayIntent = intent }
        })
        val replay = checkNotNull(replayIntent)
        assertTrue(VersionWelcomeEntry.shouldShow(app, replay))
        assertFalse(VersionWelcomeEntry.shouldPrepareFirstLaunch(app, replay))
        VersionWelcomeEntry.writeModeExtra(replay, VersionWelcomeMode.ClassicUpdateWelcome)
        assertTrue(VersionWelcomeEntry.modeForIntent(app, replay) == VersionWelcomeMode.ColorOsOnboarding)
        com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore.grantPrivacyConsent(app)
        VersionWelcomeEntry.markSeen(app)
        assertFalse(VersionWelcomeEntry.shouldShow(app, Intent(Intent.ACTION_VIEW)))
        assertTrue(VersionWelcomeEntry.modeForIntent(app, replay) == VersionWelcomeMode.ClassicUpdateWelcome)
        assertFalse(VersionWelcomeEntry.shouldShow(app, launch))
        VersionWelcomeEntry.withdrawConsentAndRestartOnboarding(app)
        assertTrue(VersionWelcomeEntry.shouldShow(app, launch))
        assertFalse(VersionWelcomeEntry.shouldPrepareFirstLaunch(app, launch))
    }

    @Test fun openingShowsGreetingThenPreparationMessagesBeforeEnablingContinue() {
        val message = androidx.compose.runtime.mutableStateOf(OnboardingOpeningMessage.Greeting)
        val blocked = androidx.compose.runtime.mutableStateOf(true)
        var advanced = false
        compose.setContent {
            OnboardingOpeningStage(
                opening = false,
                message = message.value,
                continueBlocked = blocked.value,
                reducedMotion = false,
                elapsedMillis = { 2_200f },
                sharedBackdrop = null,
                onAdvanceToSteps = { advanced = true },
            )
        }
        val next = compose.onNodeWithContentDescription("开始")
        val indicator = compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate),
        )

        compose.onNodeWithText("你好").assertIsDisplayed()
        indicator.assertDoesNotExist()
        next.assertIsNotEnabled()

        compose.runOnIdle { message.value = OnboardingOpeningMessage.Preparing }
        compose.waitForIdle()
        compose.onNodeWithText("正在优化应用").assertIsDisplayed()
        compose.onNodeWithText("你好").assertDoesNotExist()
        indicator.assertIsDisplayed()
        next.assertIsNotEnabled()

        compose.runOnIdle { message.value = OnboardingOpeningMessage.StillPreparing }
        compose.waitForIdle()
        compose.onNodeWithText("还需要一点点时间").assertIsDisplayed()
        compose.onNodeWithText("正在优化应用").assertDoesNotExist()
        indicator.assertIsDisplayed()
        next.assertIsNotEnabled()

        compose.runOnIdle {
            assertFalse(advanced)
            message.value = OnboardingOpeningMessage.Greeting
            blocked.value = false
        }
        compose.waitForIdle()
        compose.onNodeWithText("你好").assertIsDisplayed()
        compose.onNodeWithText("正在优化应用").assertDoesNotExist()
        indicator.assertDoesNotExist()
        next.assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue(advanced) }
    }
}
